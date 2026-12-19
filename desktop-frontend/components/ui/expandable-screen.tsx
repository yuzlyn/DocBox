import { createContext, useContext, type ReactNode } from "react";
import { AnimatePresence, motion, useIsPresent } from "motion/react";
import { layoutTransition, useReducedMotion } from "@/src/cult/utils";

interface ExpandableScreenContextValue {
  expandedId?: string;
  animationDuration: number;
}

const ExpandableScreenContext =
  createContext<ExpandableScreenContextValue | null>(null);

function useExpandableScreen() {
  const context = useContext(ExpandableScreenContext);
  if (!context) {
    throw new Error(
      "useExpandableScreen must be used within an ExpandableScreen",
    );
  }
  return context;
}

interface ExpandableScreenProps {
  children: ReactNode;
  expandedId?: string;
  animationDuration?: number;
}

export function ExpandableScreen({
  children,
  expandedId,
  animationDuration = 0.2,
}: ExpandableScreenProps) {
  const reduceMotion = useReducedMotion();
  return (
    <ExpandableScreenContext.Provider
      value={{
        expandedId,
        animationDuration: reduceMotion ? 0 : animationDuration,
      }}
    >
      {children}
    </ExpandableScreenContext.Provider>
  );
}

const ease = [0.42, 0, 0.58, 1] as const;

export function ExpandableScreenTrigger({ layoutId }: { layoutId: string }) {
  const { expandedId, animationDuration } = useExpandableScreen();
  if (!animationDuration || expandedId === layoutId) return null;
  return (
    <motion.span
      aria-hidden
      layoutId={layoutId}
      layoutDependency={expandedId}
      className="pointer-events-none absolute inset-0 rounded-[10px]"
      transition={layoutTransition}
    />
  );
}

function ExpandedView({
  layoutId,
  children,
}: {
  layoutId: string;
  children: ReactNode;
}) {
  const { animationDuration } = useExpandableScreen();
  const present = useIsPresent();
  return (
    <div className="expandedView" inert={!present}>
      <motion.div
        aria-hidden
        data-slot="expandable-screen-surface"
        layoutId={animationDuration ? layoutId : undefined}
        transition={animationDuration ? layoutTransition : { duration: 0 }}
        className="absolute inset-0 bg-background"
      />
      <motion.div
        className="relative"
        initial={animationDuration ? { opacity: 0 } : false}
        animate={{
          opacity: 1,
          transition: {
            delay: animationDuration * 0.35,
            duration: animationDuration * 0.65,
            ease,
          },
        }}
        exit={{
          opacity: 0,
          transition: { duration: animationDuration * 0.55, ease },
        }}
      >
        {children}
      </motion.div>
    </div>
  );
}

export function ExpandableScreenContent({ children }: { children: ReactNode }) {
  const { expandedId } = useExpandableScreen();
  const view = expandedId && (
    <ExpandedView key={expandedId} layoutId={expandedId}>
      {children}
    </ExpandedView>
  );
  return <AnimatePresence initial={false}>{view}</AnimatePresence>;
}
