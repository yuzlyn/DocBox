import { clsx, type ClassValue } from "clsx";
import { useSyncExternalStore } from "react";
import { twMerge } from "tailwind-merge";

export function cn(...values: ClassValue[]) {
  return twMerge(clsx(values));
}

const motionPreference = matchMedia("(prefers-reduced-motion: reduce)");

export const layoutSpring = {
  type: "spring",
  duration: 0.38,
  bounce: 0.3,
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
