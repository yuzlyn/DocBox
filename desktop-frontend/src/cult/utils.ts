import { clsx, type ClassValue } from "clsx";
import { useSyncExternalStore } from "react";
import { twMerge } from "tailwind-merge";

export function cn(...values: ClassValue[]) {
  return twMerge(clsx(values));
}

const motionPreference = matchMedia("(prefers-reduced-motion: reduce)");

export const layoutTransition = {
  type: "tween",
  duration: 0.18,
  ease: "easeOut",
} as const;

function subscribeMotionPreference(update: () => void) {
  motionPreference.addEventListener("change", update);
  return () => motionPreference.removeEventListener("change", update);
}

export function useReducedMotion() {
  return useSyncExternalStore(
    subscribeMotionPreference,
    () => motionPreference.matches,
  );
}
