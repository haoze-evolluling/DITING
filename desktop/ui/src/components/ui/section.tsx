import type { ReactNode } from "react";

import { cn } from "../../lib/cn";

interface PageSectionProps {
  id?: string;
  title?: ReactNode;
  description?: ReactNode;
  actions?: ReactNode;
  className?: string;
  children: ReactNode;
}

export function PageSection({
  id,
  title,
  description,
  actions,
  className,
  children,
}: PageSectionProps) {
  return (
    <section id={id} className={cn("scroll-mt-6", className)}>
      {title ? (
        <div className="mb-3 flex flex-wrap items-end justify-between gap-x-4 gap-y-2">
          <div className="min-w-0">
            <h2 className="text-lg font-semibold tracking-[-0.01em] text-text">{title}</h2>
            {description ? (
              <p className="mt-0.5 text-sm leading-5 text-text-3">{description}</p>
            ) : null}
          </div>
          {actions ? (
            <div className="ml-auto flex flex-wrap items-center gap-2">{actions}</div>
          ) : null}
        </div>
      ) : null}
      {children}
    </section>
  );
}

export function PageBody({ className, children }: { className?: string; children: ReactNode }) {
  return <div className={cn("space-y-page", className)}>{children}</div>;
}
