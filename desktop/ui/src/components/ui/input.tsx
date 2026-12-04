import * as React from "react";

import { cn } from "../../lib/cn";

export interface InputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  leading?: React.ReactNode;
  trailing?: React.ReactNode;
}

/** 输入框：聚焦时底色由 surface-2 提到 surface，同时边框转强调色并带一圈柔光环。 */
const inputShell =
  "motion-surface rounded-control border border-border bg-surface-2 hover:border-border-strong focus:border-accent focus:bg-surface focus:ring-3 focus:ring-ring/25 focus:outline-none";

export const Input = React.forwardRef<HTMLInputElement, InputProps>(
  ({ className, leading, trailing, ...props }, ref) => {
    if (!leading && !trailing) {
      return (
        <input
          ref={ref}
          className={cn(
            inputShell,
            "h-9 w-full min-w-0 px-3 text-md text-text placeholder:text-text-3",
            className,
          )}
          {...props}
        />
      );
    }
    return (
      <div
        className={cn(
          inputShell,
          "flex h-9 w-full min-w-0 items-center gap-2 px-3 focus-within:border-accent focus-within:bg-surface focus-within:ring-3 focus-within:ring-ring/25",
          className,
        )}
      >
        {leading ? <span className="text-text-3">{leading}</span> : null}
        <input
          ref={ref}
          className="min-w-0 flex-1 bg-transparent text-md text-text outline-none placeholder:text-text-3"
          {...props}
        />
        {trailing ? <span className="flex items-center text-text-3">{trailing}</span> : null}
      </div>
    );
  },
);
Input.displayName = "Input";
