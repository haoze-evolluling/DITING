import * as DialogPrimitive from "@radix-ui/react-dialog";
import { X } from "lucide-react";
import type { ReactNode } from "react";

interface SheetProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: ReactNode;
  description?: ReactNode;
  children: ReactNode;
  footer?: ReactNode;
}

export function Sheet({ open, onOpenChange, title, description, children, footer }: SheetProps) {
  return (
    <DialogPrimitive.Root open={open} onOpenChange={onOpenChange}>
      <DialogPrimitive.Portal>
        <DialogPrimitive.Overlay className="motion-overlay fixed inset-0 z-50 bg-[rgba(6,14,26,0.4)] backdrop-blur-[1px]" />
        <DialogPrimitive.Content className="motion-sheet glass-float fixed right-0 top-0 z-50 flex h-full w-[min(480px,94vw)] flex-col border-l border-border shadow-[var(--shadow-pop)] focus:outline-none">
          <div className="flex items-start justify-between gap-4 border-b border-border px-card-x py-4">
            <div className="min-w-0">
              <DialogPrimitive.Title className="truncate text-xl font-semibold text-text">
                {title}
              </DialogPrimitive.Title>
              {description ? (
                <DialogPrimitive.Description className="mt-0.5 text-sm text-text-3">
                  {description}
                </DialogPrimitive.Description>
              ) : null}
            </div>
            <DialogPrimitive.Close
              aria-label="关闭"
              className="motion-surface rounded-control p-1 text-text-3 hover:bg-surface-3 hover:text-text"
            >
              <X className="h-4 w-4" />
            </DialogPrimitive.Close>
          </div>
          <div className="min-h-0 flex-1 overflow-y-auto px-card-x py-4">{children}</div>
          {footer ? (
            <div className="card-band border-t border-border px-card-x py-3">{footer}</div>
          ) : null}
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  );
}
