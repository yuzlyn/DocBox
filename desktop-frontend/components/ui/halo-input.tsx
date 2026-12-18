"use client";

import { forwardRef, useId, type ComponentProps, type ReactNode } from "react";
import { Input as InputPrimitive } from "@base-ui/react/input";

import { cn } from "@/src/cult/utils";

const CONTENT_RADIUS = "rounded-lg";

interface ShellProps {
  children: ReactNode;
  className?: string;
  invalid?: boolean;

  innerClassName?: string;
}

function AnimatedControlShell({
  children,
  className,
  innerClassName,
  invalid,
}: ShellProps) {
  return (
    <div
      className={cn("relative w-full max-w-full rounded-lg", className)}
      data-slot="halo-input-shell"
    >
      <div
        className={cn(
          "rounded-lg border border-border bg-background transition-colors duration-150 ease-out focus-within:border-ring",
          invalid && "border-destructive",
          innerClassName,
        )}
      >
        {children}
      </div>
    </div>
  );
}
const inputInnerClassName = cn(
  "min-h-0 w-full min-w-0 flex-1 border-0 bg-transparent px-0 py-0 text-base shadow-none outline-none md:text-sm",
  "text-foreground placeholder:text-muted-foreground",
  "transition-[color,opacity] duration-200 ease-out",
  "focus-visible:ring-0",
  "disabled:pointer-events-none disabled:cursor-not-allowed disabled:opacity-50",
  "aria-invalid:ring-0",
);

export type HaloInputProps = Omit<
  ComponentProps<typeof InputPrimitive>,
  "size"
> & {
  invalid?: boolean;
  leadingSlot?: ReactNode;
  trailingSlot?: ReactNode;
  shellClassName?: string;

  innerRowClassName?: string;
};

export const HaloInput = forwardRef<HTMLInputElement, HaloInputProps>(
  function HaloInput(
    {
      className,
      invalid,
      leadingSlot,
      trailingSlot,
      shellClassName,
      innerRowClassName,
      id: idProp,
      "aria-invalid": ariaInvalid,
      ...inputProps
    },
    ref,
  ) {
    const uid = useId();
    const id = idProp ?? uid;
    const isInvalid =
      Boolean(invalid) || ariaInvalid === true || ariaInvalid === "true";
    const invalidFlag = isInvalid || undefined;

    return (
      <AnimatedControlShell className={shellClassName} invalid={isInvalid}>
        <div
          className={cn(
            "flex min-h-11 w-full items-center gap-2 px-3 py-2",
            CONTENT_RADIUS,
            innerRowClassName,
          )}
        >
          {leadingSlot ? (
            <span className="flex shrink-0 items-center text-muted-foreground [&_svg]:size-4">
              {leadingSlot}
            </span>
          ) : null}
          <InputPrimitive
            aria-invalid={invalidFlag}
            className={cn(inputInnerClassName, className)}
            id={id}
            ref={ref}
            {...inputProps}
          />
          {trailingSlot ? (
            <span className="flex shrink-0 items-center text-muted-foreground [&_svg]:size-4">
              {trailingSlot}
            </span>
          ) : null}
        </div>
      </AnimatedControlShell>
    );
  },
);

export type HaloTextareaProps = Omit<ComponentProps<"textarea">, "size"> & {
  invalid?: boolean;
  shellClassName?: string;
  innerClassName?: string;
};

export const HaloTextarea = forwardRef<HTMLTextAreaElement, HaloTextareaProps>(
  function HaloTextarea(
    {
      className,
      invalid,
      shellClassName,
      innerClassName,
      id: idProp,
      rows = 4,
      "aria-invalid": ariaInvalid,
      ...textareaProps
    },
    ref,
  ) {
    const uid = useId();
    const id = idProp ?? uid;
    const isInvalid =
      Boolean(invalid) || ariaInvalid === true || ariaInvalid === "true";
    const invalidFlag = isInvalid || undefined;

    return (
      <AnimatedControlShell
        className={shellClassName}
        innerClassName={innerClassName}
        invalid={isInvalid}
      >
        <div className={cn("px-3 py-2", CONTENT_RADIUS)}>
          <textarea
            aria-invalid={invalidFlag}
            className={cn(
              inputInnerClassName,
              "field-sizing-content min-h-[5.5rem] resize-y",
              "focus-visible:ring-0",
              className,
            )}
            data-slot="animated-textarea"
            id={id}
            ref={ref}
            rows={rows}
            {...textareaProps}
          />
        </div>
      </AnimatedControlShell>
    );
  },
);

HaloInput.displayName = "HaloInput";
HaloTextarea.displayName = "HaloTextarea";
