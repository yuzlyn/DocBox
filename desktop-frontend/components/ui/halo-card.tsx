import {
  forwardRef,
  type ComponentProps,
  type HTMLAttributes,
  type ReactNode,
} from "react";
import { Button as ButtonPrimitive } from "@base-ui/react/button";
import { motion } from "motion/react";

import { cn, layoutSpring, useReducedMotion } from "@/src/cult/utils";

const paddingClass = {
  none: "",
  sm: "p-4",
  md: "p-6",
  lg: "p-8",
} as const;

export interface HaloCardProps extends ComponentProps<"div"> {
  children: ReactNode;

  interactive?: boolean;
  entryIndex?: number;

  padding?: keyof typeof paddingClass;
}

const HaloCard = forwardRef<HTMLDivElement, HaloCardProps>(function HaloCard(
  {
    children,
    className,
    interactive = true,
    entryIndex,
    padding = "md",
    ...props
  },
  ref,
) {
  const reduceMotion = useReducedMotion();
  return (
    <div
      className={cn("relative w-full max-w-full", className)}
      data-slot="halo-card"
      ref={ref}
      role="group"
      {...props}
    >
      <motion.div
        initial={
          reduceMotion || entryIndex === undefined ? false : { opacity: 0 }
        }
        animate={{ opacity: 1 }}
        transition={
          reduceMotion
            ? { duration: 0 }
            : {
                duration: 0.18,
                delay: Math.min(entryIndex ?? 0, 6) * 0.03,
                ease: "easeOut",
              }
        }
        className={cn(
          "relative flex flex-col rounded-[10px] border border-border bg-background transition-colors duration-150",
          interactive && "hover:border-ring/50 focus-within:border-ring",
          padding !== "none" && paddingClass[padding],
        )}
        data-slot="halo-card-surface"
      >
        {children}
      </motion.div>
    </div>
  );
});
HaloCard.displayName = "HaloCard";

function HaloCardHeader({ className, ...props }: ComponentProps<"div">) {
  return (
    <div
      className={cn(
        "grid auto-rows-min items-start gap-x-4 gap-y-1.5",
        "has-[>[data-slot=halo-card-action]]:grid-cols-[1fr_auto]",
        "has-[>[data-slot=halo-card-description]]:grid-rows-[auto_auto]",
        className,
      )}
      data-slot="halo-card-header"
      {...props}
    />
  );
}
HaloCardHeader.displayName = "HaloCardHeader";

const HaloCardTitle = forwardRef<HTMLHeadingElement, ComponentProps<"h3">>(
  function HaloCardTitle({ className, ...props }, ref) {
    return (
      <h3
        className={cn(
          "col-start-1 row-start-1 text-balance font-semibold text-foreground text-lg leading-tight tracking-tight antialiased",
          className,
        )}
        data-slot="halo-card-title"
        ref={ref}
        {...props}
      />
    );
  },
);
HaloCardTitle.displayName = "HaloCardTitle";

const HaloCardDescription = forwardRef<
  HTMLParagraphElement,
  ComponentProps<"p">
>(function HaloCardDescription({ className, ...props }, ref) {
  return (
    <p
      className={cn(
        "col-start-1 row-start-2 text-pretty text-muted-foreground text-sm leading-relaxed",
        className,
      )}
      data-slot="halo-card-description"
      ref={ref}
      {...props}
    />
  );
});
HaloCardDescription.displayName = "HaloCardDescription";

function HaloCardAction({ className, ...props }: ComponentProps<"div">) {
  return (
    <div
      className={cn(
        "col-start-2 row-span-2 row-start-1 self-start justify-self-end",
        className,
      )}
      data-slot="halo-card-action"
      {...props}
    />
  );
}
HaloCardAction.displayName = "HaloCardAction";

function HaloCardContent({
  className,
  ...props
}: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={cn("flex min-h-0 flex-col gap-3", className)}
      data-slot="halo-card-content"
      {...props}
    />
  );
}
HaloCardContent.displayName = "HaloCardContent";

function HaloCardFooter({ className, ...props }: ComponentProps<"div">) {
  return (
    <div
      className={cn("flex flex-wrap items-center justify-end gap-2", className)}
      data-slot="halo-card-footer"
      {...props}
    />
  );
}
HaloCardFooter.displayName = "HaloCardFooter";

export interface HaloCardButtonProps extends Omit<
  ComponentProps<typeof ButtonPrimitive>,
  "children"
> {
  children: ReactNode;

  variant?: "primary" | "secondary";
  size?: "default" | "icon";
}

const HaloCardButton = forwardRef<HTMLButtonElement, HaloCardButtonProps>(
  function HaloCardButton(
    {
      children,
      className,
      variant = "primary",
      size = "default",
      type,
      ...props
    },
    ref,
  ) {
    const reduceMotion = useReducedMotion();
    return (
      <ButtonPrimitive
        render={
          <motion.button
            whileTap={
              reduceMotion || props.disabled ? undefined : { scale: 0.96 }
            }
            transition={reduceMotion ? { duration: 0 } : layoutSpring}
          />
        }
        className={cn(
          "relative min-w-0 rounded-lg transition-colors duration-150 disabled:opacity-50",
          size === "icon" && "size-11 p-0",
          className,
        )}
        data-slot="halo-card-button"
        data-variant={variant}
        ref={ref}
        type={type ?? "button"}
        {...props}
      >
        {children}
      </ButtonPrimitive>
    );
  },
);
HaloCardButton.displayName = "HaloCardButton";

const HaloCardPolished = HaloCard;

export type HaloCardPolishedProps = HaloCardProps;

export {
  HaloCard,
  HaloCardAction,
  HaloCardButton,
  HaloCardContent,
  HaloCardDescription,
  HaloCardFooter,
  HaloCardHeader,
  HaloCardPolished,
  HaloCardTitle,
};
