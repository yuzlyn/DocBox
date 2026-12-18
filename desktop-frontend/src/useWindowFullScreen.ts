import { animate, type AnimationPlaybackControls } from "motion/react";
import { useEffect, useRef } from "react";

function viewport() {
  return {
    left: screenX,
    top: screenY,
    width: innerWidth,
    height: innerHeight,
  };
}

export function useWindowFullScreen(
  changed: (enabled: boolean) => void,
  reduced: boolean,
  notify: (message: string) => void,
) {
  const entering = useRef<Promise<void> | null>(null);
  const phase = useRef<"opening" | "full" | "closing" | "restoring" | null>(
    null,
  );
  const windowed = useRef<ReturnType<typeof viewport> | null>(null);
  const animation = useRef<AnimationPlaybackControls | null>(null);

  function resetFrame() {
    animation.current?.cancel();
    animation.current = null;
    document.getElementById("root")!.style.removeProperty("transform");
  }

  function moveFrame(expand: boolean) {
    const previous = windowed.current;
    if (!previous || reduced) return;
    const frame = document.getElementById("root")!;
    const offset = `translate(${previous.left - screenX}px, ${previous.top - screenY}px)`;
    const scale = `scale(${previous.width / innerWidth}, ${previous.height / innerHeight})`;
    const small = `${offset} ${scale}`;
    const large = "translate(0px, 0px) scale(1, 1)";
    animation.current?.stop();
    const start = frame.style.transform || (expand ? small : large);
    frame.style.transform = start;
    animation.current = animate(
      frame,
      { transform: [start, expand ? large : small] },
      {
        duration: expand ? 0.3 : 0.18,
        ease: expand ? [0.2, 0.8, 0.2, 1] : [0.4, 0, 0.8, 1],
        onComplete: () => {
          if (expand) resetFrame();
          else {
            phase.current = "restoring";
            window.desktop?.setFullScreen(false);
          }
        },
      },
    );
  }

  useEffect(() => {
    if (!window.desktop) {
      const sync = () => changed(!!document.fullscreenElement);
      sync();
      document.addEventListener("fullscreenchange", sync);
      return () => document.removeEventListener("fullscreenchange", sync);
    }
    if (reduced && phase.current === "closing") {
      phase.current = "restoring";
      window.desktop.setFullScreen(false);
    }
    function sync(enabled: boolean) {
      if (!enabled) {
        resetFrame();
        windowed.current = null;
        phase.current = null;
      } else {
        if (phase.current === "closing" || phase.current === "restoring")
          return;
        if (phase.current === "opening") moveFrame(true);
        phase.current = "full";
      }
      changed(enabled);
    }
    function resize() {
      if (phase.current === "opening") sync(true);
      else if (phase.current === "restoring") sync(false);
    }
    window.addEventListener("resize", resize);
    const unsubscribe = window.desktop.onFullScreenChanged(sync);
    return () => {
      window.removeEventListener("resize", resize);
      unsubscribe();
      resetFrame();
    };
  }, [changed, reduced]);

  async function toggle() {
    if (!window.desktop) {
      try {
        if (entering.current || document.fullscreenElement) {
          await entering.current;
          if (document.fullscreenElement) await document.exitFullscreen();
        } else {
          entering.current = document.documentElement.requestFullscreen({
            navigationUI: "hide",
          });
          await entering.current;
        }
      } catch (error) {
        notify(error instanceof Error ? error.message : String(error));
      } finally {
        entering.current = null;
        changed(!!document.fullscreenElement);
      }
      return;
    }
    if (phase.current === "full" || phase.current === "opening") {
      if (reduced || !windowed.current || phase.current === "opening") {
        phase.current = "restoring";
        window.desktop.setFullScreen(false);
      } else {
        phase.current = "closing";
        moveFrame(false);
      }
    } else if (!phase.current) {
      windowed.current = viewport();
      phase.current = "opening";
      window.desktop.setFullScreen(true);
    }
  }
  function active() {
    return !!(phase.current || entering.current || document.fullscreenElement);
  }
  return { active, toggle };
}
