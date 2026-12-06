import type { HTMLAttributes, ReactNode } from "react";

import { cn } from "../../lib/cn";

type PanelTone = "default" | "muted" | "accent" | "warn";

const tones: Record<PanelTone, string> = {
  default: "border-border bg-surface-2",
  muted: "border-dashed border-border bg-surface-2/60",
  accent: "border-accent/25 bg-accent-soft",
  warn: "border-warn/30 bg-warn-soft",
};

interface PanelProps extends HTMLAttributes<HTMLDivElement> {
  tone?: PanelTone;
  compact?: boolean;
}

export function Panel({
  tone = "default",
  compact = false,
  className,
  children,
  ...props
}: PanelProps) {
  return (
    <div
      className={cn(
        "min-w-0 rounded-panel border",
        tones[tone],
        compact ? "px-3 py-2" : "px-3.5 py-3",
        className,
      )}
      {...props}
    >
      {children}
    </div>
  );
}

interface PanelHeaderProps {
  title: ReactNode;
  hint?: ReactNode;
  icon?: ReactNode;
  actions?: ReactNode;
}

export function PanelHeader({ title, hint, icon, actions }: PanelHeaderProps) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-2">
      <span className="flex min-w-0 items-center gap-1.5 text-xs font-medium text-text-2">
        {icon ? <span className="shrink-0 text-text-3">{icon}</span> : null}
        <span className="truncate">{title}</span>
        {hint ? <span className="truncate text-2xs font-normal text-text-3">{hint}</span> : null}
      </span>
      {actions ? <div className="flex shrink-0 items-center gap-2">{actions}</div> : null}
    </div>
  );
}

export interface MetricItem {
  label: ReactNode;
  value: ReactNode;
  tone?: "default" | "accent" | "good" | "warn" | "danger" | "violet";
}

const valueTones: Record<NonNullable<MetricItem["tone"]>, string> = {
  default: "text-text",
  accent: "text-accent",
  good: "text-good",
  warn: "text-warn",
  danger: "text-danger",
  violet: "text-violet",
};

export function MetricStrip({
  items,
  className,
}: {
  items: MetricItem[];
  className?: string;
}) {
  return (
    <div
      className={cn(
        "grid gap-2",
        items.length === 2 && "grid-cols-2",
        items.length === 3 && "grid-cols-3",
        items.length >= 4 && "grid-cols-2 sm:grid-cols-4",
        className,
      )}
    >
      {items.map((item) => (
        <div
          key={String(item.label)}
          className="min-w-0 rounded-panel border border-border bg-surface-2 px-3 py-2"
        >
          <div
            className={cn(
              "num truncate text-xl font-semibold leading-6 tracking-[-0.02em]",
              valueTones[item.tone ?? "default"],
            )}
          >
            {item.value}
          </div>
          <div className="mt-0.5 truncate text-2xs text-text-3">{item.label}</div>
        </div>
      ))}
    </div>
  );
}
