import * as DialogPrimitive from "@radix-ui/react-dialog";
import { X } from "lucide-react";
import { NavLink } from "react-router-dom";

import { useStatus } from "../../hooks/use-api";
import { cn } from "../../lib/cn";
import { prefetchRoute } from "../../lib/route-prefetch";
import { useLiveStore } from "../../stores/live";
import { navGroups } from "./nav-config";

/**
 * 窄窗口导航抽屉：覆盖全部 11 个页面。
 * 旧版顶栏图标条只列了 7 项，缓存、安全、高级、重写四个页面在窄窗口下无法到达。
 */
export function MobileNavDrawer({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const status = useStatus();
  const connected = useLiveStore((state) => state.connected);
  const running = status.data?.dns.running ?? false;

  return (
    <DialogPrimitive.Root open={open} onOpenChange={onOpenChange}>
      <DialogPrimitive.Portal>
        <DialogPrimitive.Overlay className="motion-overlay fixed inset-0 z-50 bg-[rgba(6,14,26,0.42)] backdrop-blur-[1px] md:hidden" />
        <DialogPrimitive.Content className="motion-sheet glass-float fixed inset-y-0 left-0 z-50 flex w-[264px] max-w-[82vw] flex-col border-r border-border shadow-[var(--shadow-pop)] focus:outline-none md:hidden">
          <div className="flex items-center justify-between gap-2 border-b border-border px-4 py-3.5">
            <div className="flex items-center gap-2.5">
              <img
                src="/icon.webp"
                alt=""
                className="h-8 w-8 rounded-panel ring-1 ring-border"
              />
              <div className="min-w-0">
                <DialogPrimitive.Title className="text-lg font-semibold text-text">
                  谛听
                </DialogPrimitive.Title>
                <DialogPrimitive.Description className="text-micro tracking-[0.2em] text-text-3">
                  DITING DNS
                </DialogPrimitive.Description>
              </div>
            </div>
            <DialogPrimitive.Close
              aria-label="关闭导航"
              className="motion-surface rounded-control p-1 text-text-3 hover:bg-surface-3 hover:text-text"
            >
              <X className="h-4 w-4" />
            </DialogPrimitive.Close>
          </div>

          <nav className="flex-1 space-y-4 overflow-y-auto px-3 py-3">
            {navGroups.map((group) => (
              <div key={group.label}>
                <p className="px-3 pb-1.5 text-2xs font-medium text-text-3">{group.label}</p>
                <div className="space-y-0.5">
                  {group.items.map((item) => (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      end={item.end}
                      onClick={() => onOpenChange(false)}
                      onMouseEnter={() => prefetchRoute(item.to)}
                      onFocus={() => prefetchRoute(item.to)}
                      className={({ isActive }) =>
                        cn(
                          "motion-surface flex items-center gap-2.5 rounded-control px-3 py-2 text-md",
                          isActive
                            ? "bg-accent-soft font-medium text-accent"
                            : "text-text-2 hover:bg-surface-2 hover:text-text",
                        )
                      }
                    >
                      <item.icon className="h-4 w-4 shrink-0" />
                      <span className="truncate">{item.label}</span>
                    </NavLink>
                  ))}
                </div>
              </div>
            ))}
          </nav>

          <div className="border-t border-border px-4 py-3 text-2xs text-text-3">
            <div className="flex items-center justify-between">
              <span className="flex items-center gap-1.5">
                <span
                  className={cn(
                    "h-1.5 w-1.5 rounded-full",
                    running ? "bg-good" : "bg-text-3",
                  )}
                />
                {running ? "DNS 运行中" : "DNS 未启动"}
              </span>
              <span className="num">v{status.data?.version ?? __APP_VERSION__}</span>
            </div>
            <div className="mt-1 flex items-center justify-between">
              <span>实时链路</span>
              <span className={cn(connected ? "text-good" : "text-warn")}>
                {connected ? "已连接" : "重连中"}
              </span>
            </div>
          </div>
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  );
}
