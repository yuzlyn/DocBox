import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
  type ComponentProps,
  type ReactNode,
} from "react";
import {
  Select as SelectPrimitive,
  type SelectRoot,
} from "@base-ui/react/select";
import { Check, ChevronDown } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";

import { cn, layoutSpring, useReducedMotion } from "@/src/cult/utils";
import {
  Select,
  SelectGroup,
  SelectLabel,
  SelectScrollDownButton,
  SelectScrollUpButton,
  SelectSeparator,
  SelectContent as UiSelectContent,
} from "@/components/ui/base-select";

const TRAILING_ACTION_DURATION_SEC = 0.15;
const SELECTION_FLASH_MS = 560;
const LABEL_STAGGER_SEC = 0.018;
const LIST_STAGGER_STEP_SEC = 0.03;
const LIST_STAGGER_CAP = 6;
const glyphs = new Intl.Segmenter();
export interface PolishedSelectItem {
  value: string;
  label: string;
  disabled?: boolean;
}

type SelectValueChangeDetails = Parameters<
  NonNullable<SelectRoot.Props<PolishedSelectItem>["onValueChange"]>
>[1];

interface HaloSelectContextValue {
  open: boolean;
  isLoading: boolean;
  reduceMotion: boolean;
  placeholder: string;
  trailingMode: "spinner" | "check" | "chevron";
  fieldId: string;
}

const HaloSelectContext = createContext<HaloSelectContextValue | null>(null);

function useHaloSelect() {
  const ctx = useContext(HaloSelectContext);
  if (!ctx) {
    throw new Error(
      "Animated select components must be used within <HaloSelect>.",
    );
  }
  return ctx;
}

function SelectStaggeredGlyphLine({ text }: { text: string }) {
  const chars = Array.from(glyphs.segment(text));
  return (
    <motion.span
      initial="hidden"
      animate="visible"
      variants={{
        hidden: {},
        visible: {
          transition: {
            staggerChildren: Math.min(LABEL_STAGGER_SEC, 0.3 / chars.length),
          },
        },
      }}
    >
      {chars.map(({ index, segment }) => (
        <motion.span
          key={index}
          transition={{ duration: 0.16, ease: "easeOut" }}
          variants={{ hidden: { opacity: 0 }, visible: { opacity: 1 } }}
        >
          {segment}
        </motion.span>
      ))}
    </motion.span>
  );
}

function TrailingSpinner({
  className,
  reduceMotion,
}: {
  className?: string;
  reduceMotion: boolean;
}) {
  return (
    <span
      className={cn(
        "inline-flex origin-center text-muted-foreground",

        className,
      )}
    >
      <svg
        aria-hidden="true"
        className="h-3.5 w-3.5"
        focusable="false"
        viewBox="0 0 24 24"
      >
        <circle
          className="opacity-[0.22]"
          cx="12"
          cy="12"
          fill="none"
          r="9"
          stroke="currentColor"
          strokeWidth="2.25"
        />
        <circle
          cx="12"
          cy="12"
          fill="none"
          r="9"
          stroke="currentColor"
          strokeDasharray="14 42"
          strokeLinecap="round"
          strokeWidth="2.25"
        />
      </svg>
    </span>
  );
}

const trailingMotionTransition = (reduceMotion: boolean) => ({
  duration: reduceMotion ? 0 : TRAILING_ACTION_DURATION_SEC,
  ease: "easeOut" as const,
});

const trailingCrossfade = (reduceMotion: boolean) => ({
  exit: {
    opacity: reduceMotion ? 1 : 0,
  },
  initial: {
    opacity: reduceMotion ? 1 : 0,
  },
});

const trailingEnter = {
  opacity: 1,
};

function resolveTrailingMode(
  isLoading: boolean,
  selectionFlash: boolean,
  showSelectionFlash: boolean,
  reduceMotion: boolean,
): "spinner" | "check" | "chevron" {
  if (isLoading) {
    return "spinner";
  }
  if (selectionFlash && showSelectionFlash && !reduceMotion) {
    return "check";
  }
  return "chevron";
}

export type HaloSelectProps = Omit<
  ComponentProps<typeof Select>,
  "children" | "onValueChange"
> & {
  children: ReactNode;

  isLoading?: boolean;
  showSelectionFlash?: boolean;

  placeholder?: string;
  className?: string;
  onValueChange?: (
    value: unknown,
    eventDetails: SelectValueChangeDetails,
  ) => void;
};

export function HaloSelect({
  children,
  isLoading = false,
  showSelectionFlash = true,
  placeholder = "Select an option",
  className,
  value: valueProp,
  defaultValue,
  onValueChange,
  onOpenChange: onOpenChangeUser,
  ...selectProps
}: HaloSelectProps) {
  const reduceMotion = useReducedMotion();
  const generatedId = useId();
  const fieldId = selectProps.id ?? generatedId;
  const [open, setOpen] = useState(false);
  const [selectionFlash, setSelectionFlash] = useState<{ value: unknown }>();
  const flashTimerRef = useRef<number | null>(null);

  const isControlled = valueProp !== undefined;
  useEffect(() => {
    return () => {
      if (flashTimerRef.current) {
        window.clearTimeout(flashTimerRef.current);
      }
    };
  }, []);

  const handleValueChange = useCallback(
    (next: unknown, eventDetails: SelectValueChangeDetails) => {
      onValueChange?.(next, eventDetails);
      if (showSelectionFlash && !reduceMotion) {
        if (flashTimerRef.current) window.clearTimeout(flashTimerRef.current);
        setSelectionFlash({ value: next });
        flashTimerRef.current = window.setTimeout(
          () => setSelectionFlash(undefined),
          SELECTION_FLASH_MS,
        );
      }
    },
    [onValueChange, reduceMotion, showSelectionFlash],
  );
  const trailingMode = resolveTrailingMode(
    isLoading,
    !!selectionFlash &&
      !open &&
      (!isControlled || selectionFlash.value === valueProp),
    showSelectionFlash,
    reduceMotion,
  );

  const contextValue = useMemo(
    (): HaloSelectContextValue => ({
      open,
      isLoading,
      reduceMotion,
      placeholder,
      trailingMode,
      fieldId,
    }),
    [open, isLoading, reduceMotion, placeholder, trailingMode, fieldId],
  );

  return (
    <HaloSelectContext.Provider value={contextValue}>
      <div
        className={cn(
          "relative inline-block w-max min-w-0 max-w-full",
          className,
        )}
      >
        <Select
          {...selectProps}
          defaultValue={
            isControlled
              ? undefined
              : (defaultValue as PolishedSelectItem | undefined)
          }
          disabled={selectProps.disabled || isLoading}
          onOpenChange={(nextOpen, eventDetails) => {
            setOpen(nextOpen);
            onOpenChangeUser?.(nextOpen, eventDetails);
          }}
          onValueChange={handleValueChange}
          open={open}
          value={isControlled ? (valueProp ?? null) : undefined}
        >
          {children}
        </Select>
      </div>
    </HaloSelectContext.Provider>
  );
}

export type HaloSelectTriggerProps = SelectPrimitive.Trigger.Props;

export function HaloSelectTrigger({
  className,
  children,
  ...props
}: HaloSelectTriggerProps) {
  const { isLoading, fieldId } = useHaloSelect();
  return (
    <SelectPrimitive.Trigger
      aria-busy={isLoading || props["aria-busy"]}
      className={cn(
        "relative inline-flex min-h-11 min-w-34 max-w-[min(100%,20rem)] items-center gap-2 rounded-lg py-2 pr-2 pl-3 text-left",
        "whitespace-nowrap antialiased",
        "border border-border bg-background transition-colors duration-150 hover:border-ring/50 focus-visible:border-ring disabled:opacity-50",
        className,
      )}
      data-slot="halo-select-trigger"
      disabled={props.disabled ?? isLoading}
      id={props.id ?? fieldId}
      {...props}
      type="button"
    >
      {children}
    </SelectPrimitive.Trigger>
  );
}

export function HaloSelectValue({
  className,
  placeholder: placeholderProp,
  ...props
}: SelectPrimitive.Value.Props) {
  const { placeholder: contextPlaceholder, trailingMode } = useHaloSelect();

  return (
    <div className="relative min-w-0 flex-1 text-sm/relaxed">
      <SelectPrimitive.Value
        className={cn(
          "block min-w-0 flex-1 truncate bg-transparent text-foreground text-sm/relaxed",
          className,
        )}
        data-slot="halo-select-value"
        render={({ children, ...valueProps }) => (
          <span {...valueProps}>
            {trailingMode === "check" &&
            typeof children === "string" &&
            children.length > 0 &&
            children.length <= 64 ? (
              <SelectStaggeredGlyphLine key={children} text={children} />
            ) : (
              children
            )}
          </span>
        )}
        placeholder={placeholderProp ?? contextPlaceholder}
        {...props}
      />
    </div>
  );
}

export function HaloSelectTrailingIndicator({
  className,
}: {
  className?: string;
}) {
  const { open, trailingMode, reduceMotion } = useHaloSelect();
  const cross = trailingCrossfade(reduceMotion);
  const transition = trailingMotionTransition(reduceMotion);

  return (
    <div className={cn("relative size-8 shrink-0", className)}>
      <div className="absolute inset-0 flex items-center justify-center">
        <AnimatePresence initial={false} mode="sync">
          {trailingMode === "spinner" && (
            <motion.span
              animate={trailingEnter}
              aria-hidden
              className="absolute inset-0 flex items-center justify-center text-muted-foreground"
              exit={cross.exit}
              initial={cross.initial}
              key="trail-spin"
              transition={transition}
            >
              <TrailingSpinner reduceMotion={reduceMotion} />
            </motion.span>
          )}
          {trailingMode === "check" && (
            <motion.span
              animate={trailingEnter}
              aria-hidden
              className="absolute inset-0 flex items-center justify-center text-ring"
              exit={cross.exit}
              initial={cross.initial}
              key="trail-check"
              transition={transition}
            >
              <Check className="h-3.5 w-3.5" strokeWidth={2.5} />
            </motion.span>
          )}
          {trailingMode === "chevron" && (
            <motion.span
              animate={trailingEnter}
              aria-hidden
              className="absolute inset-0 flex items-center justify-center text-muted-foreground"
              exit={cross.exit}
              initial={cross.initial}
              key="trail-chevron"
              transition={transition}
            >
              <motion.span
                className="inline-flex"
                initial={false}
                animate={{ rotate: open && !reduceMotion ? 180 : 0 }}
                transition={reduceMotion ? { duration: 0 } : layoutSpring}
              >
                <ChevronDown className="h-3.5 w-3.5" />
              </motion.span>
            </motion.span>
          )}
        </AnimatePresence>
      </div>
    </div>
  );
}

export function HaloSelectContent({
  className,
  side = "bottom",
  sideOffset = 6,
  align = "start",
  ...props
}: ComponentProps<typeof UiSelectContent>) {
  return (
    <UiSelectContent
      {...props}
      align={align}
      alignItemWithTrigger={false}
      className={cn(
        "max-h-72 w-(--anchor-width) min-w-(--anchor-width) rounded-lg border border-border bg-background shadow-sm",
        "transition-opacity duration-150 ease-out data-starting-style:opacity-0 data-ending-style:opacity-0",
        className,
      )}
      side={side}
      sideOffset={sideOffset}
    />
  );
}

export function HaloSelectItem({
  className,
  children,
  index = 0,
  label,
  value,
  ...props
}: SelectPrimitive.Item.Props & { index?: number }) {
  const { reduceMotion } = useHaloSelect();
  const delay = Math.min(index, LIST_STAGGER_CAP) * LIST_STAGGER_STEP_SEC;
  return (
    <SelectPrimitive.Item
      className={cn(
        "relative flex min-h-9 w-full cursor-default select-none items-center gap-2 rounded-lg px-2.5 py-1.5",
        "text-foreground text-sm antialiased outline-none",
        "transition-colors duration-150 ease-out",
        "data-disabled:pointer-events-none data-disabled:opacity-50",
        "data-highlighted:bg-accent data-highlighted:text-accent-foreground",
        className,
      )}
      data-slot="halo-select-item"
      label={label}
      value={value}
      {...props}
    >
      <motion.div
        animate={{ opacity: 1 }}
        className="flex w-full min-w-0 items-center gap-2"
        initial={reduceMotion ? false : { opacity: 0 }}
        transition={
          reduceMotion
            ? { duration: 0 }
            : { delay, duration: 0.16, ease: "easeOut" }
        }
      >
        <SelectPrimitive.ItemText className="min-w-0 flex-1 truncate text-pretty">
          {children}
        </SelectPrimitive.ItemText>
        <SelectPrimitive.ItemIndicator className="flex shrink-0 text-foreground">
          <Check
            aria-hidden
            className="h-3.5 w-3.5 opacity-90"
            strokeWidth={2.5}
          />
        </SelectPrimitive.ItemIndicator>
      </motion.div>
    </SelectPrimitive.Item>
  );
}

export const HaloSelectGroup = SelectGroup;
export const HaloSelectLabel = SelectLabel;
export const HaloSelectScrollUpButton = SelectScrollUpButton;
export const HaloSelectScrollDownButton = SelectScrollDownButton;
export const HaloSelectSeparator = SelectSeparator;
