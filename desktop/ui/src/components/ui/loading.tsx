import { Loader2 } from "lucide-react";

import { cn } from "../../lib/cn";

export function LoadingState({
  label = "正在加载…",
  className,
}: {
  label?: string;
  className?: string;
}) {
  return (
    <div
      role="status"
      aria-live="polite"
      aria-label={label}
      className={cn(
        "flex min-h-[140px] flex-1 flex-col items-center justify-center gap-2 text-text-3",
        className,
      )}
    >
      <Loader2 aria-hidden className="motion-spinner h-4 w-4" />
      <span className="text-sm">{label}</span>
    </div>
  );
}

export function InlineLoading({ className }: { className?: string }) {
  return (
    <Loader2 aria-hidden className={cn("motion-spinner h-3.5 w-3.5 text-text-3", className)} />
  );
}
