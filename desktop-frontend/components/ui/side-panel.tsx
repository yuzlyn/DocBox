import { forwardRef, type ReactNode } from "react";
import { motion } from "motion/react";

import { layoutTransition, useReducedMotion } from "@/src/cult/utils";

type PanelContainerProps = {
  panelOpen: boolean;
  expandedWidth: number;
  collapsedWidth: number;
  children: ReactNode;
};

export const SidePanel = forwardRef<HTMLElement, PanelContainerProps>(
  ({ panelOpen, expandedWidth, collapsedWidth, children }, ref) => {
    const reduceMotion = useReducedMotion();
    const sectionVariants = {
      open: { width: expandedWidth },
      closed: { width: collapsedWidth },
    };
    return (
      <motion.aside
        ref={ref}
        initial={false}
        animate={panelOpen ? "open" : "closed"}
        variants={sectionVariants}
        transition={reduceMotion ? { duration: 0 } : layoutTransition}
      >
        {children}
      </motion.aside>
    );
  },
);

SidePanel.displayName = "SidePanel";

export default SidePanel;
