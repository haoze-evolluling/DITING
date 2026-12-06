import type { ReactNode } from "react";
import { AnimatePresence, m } from "motion/react";

import { MOTION_EASE_OUT, useMotion } from "../../hooks/use-motion";
import { cn } from "../../lib/cn";

export function Swap({
  swapKey,
  children,
  className,
  durationMs = 140,
}: {
  swapKey: string;
  children: ReactNode;
  className?: string;
  durationMs?: number;
}) {
  const { allowPageEnter } = useMotion();

  if (!allowPageEnter) {
    return <div className={className}>{children}</div>;
  }

  return (
    <AnimatePresence mode="wait" initial={false}>
      <m.div
        key={swapKey}
        initial={{ opacity: 0, y: 4 }}
        animate={{ opacity: 1, y: 0 }}
        exit={{ opacity: 0, y: -4 }}
        transition={{ duration: durationMs / 1000, ease: MOTION_EASE_OUT }}
        className={className}
      >
        {children}
      </m.div>
    </AnimatePresence>
  );
}

export function Collapse({
  show,
  children,
  className,
}: {
  show: boolean;
  children: ReactNode;
  className?: string;
}) {
  const { allowPageEnter } = useMotion();

  if (!allowPageEnter) {
    return show ? <>{children}</> : null;
  }

  return (
    <AnimatePresence initial={false}>
      {show ? (
        <m.div
          key="collapse"
          initial={{ opacity: 0, height: 0 }}
          animate={{ opacity: 1, height: "auto" }}
          exit={{ opacity: 0, height: 0 }}
          transition={{ duration: 0.16, ease: MOTION_EASE_OUT }}
          className={cn("overflow-hidden", className)}
        >
          {children}
        </m.div>
      ) : null}
    </AnimatePresence>
  );
}
