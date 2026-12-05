import type { ReactNode } from "react";

import { cn } from "../../lib/cn";

interface PageSectionProps {
  /** 锚点 id：设置页等需要目录跳转的分区传入 */
  id?: string;
  title?: ReactNode;
  description?: ReactNode;
  /** 分区级操作（与页面标题栏的全局操作区分） */
  actions?: ReactNode;
  className?: string;
  children: ReactNode;
}

/**
 * 页面分区：标题 + 说明 + 区块内容。
 * 页面由「标题栏 → 若干分区」构成，分区之间用 space-y-page，
 * 分区内部卡片之间用 gap-section，形成三级间距层次。
 */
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

/** 页面正文容器：统一分区间距，替代各页面手写的 space-y-section。 */
export function PageBody({ className, children }: { className?: string; children: ReactNode }) {
  return <div className={cn("space-y-page", className)}>{children}</div>;
}
