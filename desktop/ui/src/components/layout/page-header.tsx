import type { LucideIcon } from "lucide-react";
import type { ReactNode } from "react";

import { cn } from "../../lib/cn";

export function PageHeader({
  title,
  description,
  icon: Icon,
  actions,
  className,
}: {
  title: string;
  description?: string;
  /** 页面语义图标，与侧栏导航项保持同一套图形语言 */
  icon?: LucideIcon;
  actions?: ReactNode;
  className?: string;
}) {
  return (
    <div
      className={cn(
        "mb-6 flex flex-wrap items-end justify-between gap-x-4 gap-y-3",
        className,
      )}
    >
      <div className="min-w-0">
        <h1 className="flex items-center gap-2.5 text-3xl font-semibold tracking-[-0.03em] text-text">
          {Icon ? (
            <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-panel bg-accent-soft text-accent">
              <Icon className="h-4 w-4" />
            </span>
          ) : null}
          <span className="min-w-0 truncate">{title}</span>
        </h1>
        {description ? (
          <p className="mt-1 text-base text-text-3">{description}</p>
        ) : null}
      </div>
      {actions ? (
        <div className="ml-auto flex flex-wrap items-center gap-2">{actions}</div>
      ) : null}
    </div>
  );
}
