import { type ComponentProps } from "react";
import { Switch as SwitchPrimitive } from "@base-ui/react/switch";
import { motion } from "motion/react";

import { cn, layoutTransition, useReducedMotion } from "@/src/cult/utils";

export interface HaloSwitchProps extends SwitchPrimitive.Root.Props {
  size?: "sm" | "default";
}

export function HaloSwitch({
  className,
  size = "default",
  ...rootProps
}: HaloSwitchProps) {
  const reduceMotion = useReducedMotion();
  const thumbSize =
    size === "sm" ? "size-3 min-h-3 min-w-3" : "size-3.5 min-h-3.5 min-w-3.5";
  const trackSize =
    size === "sm"
      ? "h-[18px] min-h-[18px] w-[34px] min-w-[34px]"
      : "h-[22px] min-h-[22px] w-10 min-w-[40px]";

  const hitAfterY =
    size === "sm" ? "after:-inset-y-[13px]" : "after:-inset-y-[11px]";

  return (
    <SwitchPrimitive.Root
      {...rootProps}
      className={cn(
        "relative flex shrink-0 cursor-pointer items-center rounded-lg px-[3px] transition-colors duration-150",
        "after:absolute after:-inset-x-3 after:content-[''] data-disabled:opacity-50",
        hitAfterY,
        trackSize,
        className,
      )}
      data-size={size}
      data-slot="halo-switch"
    >
      <SwitchPrimitive.Thumb
        data-slot="halo-switch-thumb"
        className="flex w-full data-checked:justify-end"
        render={(props, { checked }) => (
          <span {...props}>
            <motion.span
              className={cn("block rounded-sm bg-current", thumbSize)}
              layout={reduceMotion ? false : "position"}
              layoutDependency={checked}
              transition={reduceMotion ? { duration: 0 } : layoutTransition}
            />
          </span>
        )}
      />
    </SwitchPrimitive.Root>
  );
}
export type HaloSwitchThumbProps = ComponentProps<typeof SwitchPrimitive.Thumb>;
