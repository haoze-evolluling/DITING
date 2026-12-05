import type { HTMLAttributes, ReactNode } from "react";

import { cn } from "../../lib/cn";

export function Card({ className, ...props }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={cn(
        // overflow-clip 让贴边铺底的子元素（底部信息带、整宽表格、通栏表头）
        // 沿卡片圆角裁切，而不是把直角底色压在圆角上。clip 不创建滚动容器，
        // 不会影响内部 sticky 定位与 scrollIntoView。
        "motion-card card-glass min-w-0 overflow-clip rounded-card border",
        className,
      )}
      {...props}
    />
  );
}

interface CardHeaderProps extends Omit<HTMLAttributes<HTMLDivElement>, "title"> {
  title: ReactNode;
  description?: ReactNode;
  /** 标题前的语义图标；纯装饰性图标不再占用右侧操作区 */
  icon?: ReactNode;
  actions?: ReactNode;
}

export function CardHeader({
  title,
  description,
  icon,
  actions,
  className,
  ...props
}: CardHeaderProps) {
  return (
    <div
      className={cn(
        "flex flex-wrap items-start justify-between gap-x-4 gap-y-2 px-card-x pt-4",
        className,
      )}
      {...props}
    >
      <div className="min-w-0 flex-1">
        <h3 className="flex items-center gap-2 text-lg font-semibold tracking-[-0.01em] text-text">
          {icon ? <span className="shrink-0 text-text-3">{icon}</span> : null}
          <span className="min-w-0">{title}</span>
        </h3>
        {description ? (
          <p className="mt-0.5 text-sm leading-5 text-text-3">{description}</p>
        ) : null}
      </div>
      {actions ? (
        <div className="ml-auto flex shrink-0 flex-wrap items-center gap-2">{actions}</div>
      ) : null}
    </div>
  );
}

export function CardContent({ className, ...props }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn("min-w-0 px-card-x py-card-y", className)} {...props} />;
}

export function CardFooter({ className, ...props }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={cn(
        "card-band flex flex-wrap items-center justify-between gap-x-3 gap-y-2 border-t border-border px-card-x py-3",
        className,
      )}
      {...props}
    />
  );
}
