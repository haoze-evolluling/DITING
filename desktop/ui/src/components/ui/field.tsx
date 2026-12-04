import type { ReactNode, TextareaHTMLAttributes } from "react";

import { cn } from "../../lib/cn";

export function Field({
  label,
  hint,
  children,
  className,
}: {
  label: string;
  hint?: ReactNode;
  children: ReactNode;
  className?: string;
}) {
  return (
    <label className={cn("block", className)}>
      <span className="text-sm text-text">{label}</span>
      <div className="mt-1.5">{children}</div>
      {hint ? <span className="mt-1 block text-2xs text-text-3">{hint}</span> : null}
    </label>
  );
}

export function Textarea({
  className,
  ...props
}: TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return (
    <textarea
      className={cn(
        "motion-surface min-h-[96px] w-full min-w-0 resize-y rounded-control border border-border bg-surface-2 px-3 py-2 text-base leading-6 text-text placeholder:text-text-3 hover:border-border-strong focus:border-accent focus:bg-surface focus:ring-3 focus:ring-ring/25 focus:outline-none",
        className,
      )}
      {...props}
    />
  );
}
