import { NavLink } from "react-router-dom";
import { m } from "motion/react";
import { Activity, ShieldCheck, ShieldOff, Wifi, WifiOff } from "lucide-react";

import { useStatus } from "../../hooks/use-api";
import { MOTION_SPRING_SNAPPY, useMotion } from "../../hooks/use-motion";
import { cn } from "../../lib/cn";
import { resolverModeLabel } from "../../lib/labels";
import { prefetchRoute } from "../../lib/route-prefetch";
import { useLiveStore } from "../../stores/live";
import { navGroups, type NavEntry } from "./nav-config";

function NavItem({
  to,
  label,
  icon: Icon,
  end,
  allowLayout,
}: NavEntry & { allowLayout: boolean }) {
  return (
    <NavLink
      to={to}
      end={end}
      onMouseEnter={() => prefetchRoute(to)}
      onFocus={() => prefetchRoute(to)}
      className={({ isActive }) =>
        cn(
          "motion-surface group relative flex items-center gap-2.5 rounded-control px-3 py-2 text-md",
          isActive
            ? "font-medium text-accent"
            : "text-text-2 hover:bg-surface-2 hover:text-text",
        )
      }
    >
      {({ isActive }) => (
        <>
          {isActive ? (
            allowLayout ? (
              <>
                <m.span
                  layoutId="sidebar-nav-bg"
                  transition={MOTION_SPRING_SNAPPY}
                  aria-hidden
                  className="pointer-events-none absolute inset-0 rounded-control bg-accent-soft"
                />
                <m.span
                  layoutId="sidebar-nav-bar"
                  transition={MOTION_SPRING_SNAPPY}
                  aria-hidden
                  className="pointer-events-none absolute left-0 top-1/2 z-[1] h-4 w-0.5 -translate-y-1/2 rounded-full bg-accent"
                />
              </>
            ) : (
              <>
                <span
                  aria-hidden
                  className="pointer-events-none absolute inset-0 rounded-control bg-accent-soft"
                />
                <span
                  aria-hidden
                  className="pointer-events-none absolute left-0 top-1/2 z-[1] h-4 w-0.5 -translate-y-1/2 rounded-full bg-accent"
                />
              </>
            )
          ) : null}
          <Icon className="relative z-[1] h-4 w-4 shrink-0 transition-transform duration-150 group-hover:scale-105" />
          <span className="relative z-[1]">{label}</span>
        </>
      )}
    </NavLink>
  );
}

/**
 * 侧栏底部的运行状态卡：顶栏不再重复展示 DNS 状态 / 实时链路 / QPS，
 * 三项指标集中在这里，按「运行 → 接管 → 链路」顺序纵向排列。
 */
function RuntimeStatusCard() {
  const status = useStatus();
  const connected = useLiveStore((state) => state.connected);
  const metrics = useLiveStore((state) => state.metrics);
  const dns = status.data?.dns;
  const running = dns?.running ?? false;
  const takeover = status.data?.takeover.active ?? false;
  const qps = metrics?.qps ?? status.data?.metrics.qps ?? 0;

  return (
    <div className="rounded-panel border border-border bg-surface-2/80 px-3 py-2.5">
      <div className="flex items-center justify-between gap-2">
        <span className="flex items-center gap-1.5 text-xs font-medium text-text">
          <span
            className={cn(
              "live-dot h-1.5 w-1.5 rounded-full",
              running ? "bg-good text-good" : "bg-text-3 text-text-3",
            )}
          />
          {running ? "DNS 运行中" : "DNS 未启动"}
        </span>
        <span className="num text-xs text-text-3">{qps.toFixed(1)} QPS</span>
      </div>

      <div className="mt-2 space-y-1 text-2xs text-text-3">
        <div className="flex items-center justify-between gap-2">
          <span className="flex items-center gap-1.5">
            {takeover ? (
              <ShieldCheck className="h-3 w-3 text-good" />
            ) : (
              <ShieldOff className="h-3 w-3" />
            )}
            系统 DNS
          </span>
          <span className={cn(takeover ? "text-good" : "text-text-2")}>
            {takeover ? "已接管" : "未接管"}
          </span>
        </div>
        <div className="flex items-center justify-between gap-2">
          <span className="flex items-center gap-1.5">
            {connected ? (
              <Wifi className="h-3 w-3 text-good" />
            ) : (
              <WifiOff className="h-3 w-3 text-warn" />
            )}
            实时链路
          </span>
          <span className={cn(connected ? "text-text-2" : "text-warn")}>
            {connected ? "已连接" : "重连中"}
          </span>
        </div>
      </div>
    </div>
  );
}

export function Sidebar() {
  const status = useStatus();
  const { allowLayout } = useMotion();
  const dns = status.data?.dns;

  return (
    <aside className="glass-bar hidden h-full w-[232px] shrink-0 flex-col border-r border-border md:flex">
      <div className="flex items-center gap-2.5 px-card-x pb-4 pt-5">
        <img
          src="/icon.webp"
          alt="谛听图标"
          className="h-9 w-9 rounded-panel object-cover shadow-sm ring-1 ring-border"
        />
        <div className="min-w-0">
          <div className="text-xl font-semibold tracking-[-0.02em] text-text">谛听</div>
          <div className="text-micro font-medium tracking-[0.22em] text-text-3">DITING DNS</div>
        </div>
      </div>

      <nav className="flex-1 space-y-4 overflow-y-auto px-3 py-2">
        {navGroups.map((group) => (
          <div key={group.label}>
            <p className="px-3 pb-1.5 text-2xs font-medium text-text-3">{group.label}</p>
            <div className="space-y-0.5">
              {group.items.map((item) => (
                <NavItem key={item.to} {...item} allowLayout={allowLayout} />
              ))}
            </div>
          </div>
        ))}
      </nav>

      <div className="px-3 pb-3">
        <RuntimeStatusCard />
      </div>

      <div className="flex items-center justify-between border-t border-border px-card-x py-3 text-2xs text-text-3">
        <span className="num">v{status.data?.version ?? __APP_VERSION__}</span>
        <span className="flex items-center gap-1">
          <Activity className="h-3 w-3" />
          {resolverModeLabel(dns?.mode)}
        </span>
      </div>
    </aside>
  );
}
