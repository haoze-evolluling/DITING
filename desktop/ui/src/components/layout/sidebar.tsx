import { NavLink } from "react-router-dom";
import { m } from "motion/react";
import {
  Database,
  Gauge,
  Globe2,
  LockKeyhole,
  Network,
  ScrollText,
  Settings2,
  ShieldBan,
  ShieldCheck,
  SlidersHorizontal,
  Waypoints,
} from "lucide-react";

import { useStatus } from "../../hooks/use-api";
import { MOTION_SPRING_SNAPPY, useMotion } from "../../hooks/use-motion";
import { cn } from "../../lib/cn";
import { resolverModeLabel } from "../../lib/labels";
import { prefetchRoute } from "../../lib/route-prefetch";
import { useLiveStore } from "../../stores/live";

const navGroups = [
  {
    label: "运行",
    items: [
      { to: "/", label: "概览", icon: Gauge, end: true },
      { to: "/logs", label: "查询日志", icon: ScrollText, end: false },
      { to: "/cache", label: "解析缓存", icon: Database, end: false },
    ],
  },
  {
    label: "防护",
    items: [
      { to: "/filter", label: "规则与拦截", icon: ShieldBan, end: false },
      { to: "/safety", label: "安全搜索与浏览", icon: ShieldCheck, end: false },
      { to: "/advanced", label: "DNS 高级与隐私", icon: SlidersHorizontal, end: false },
    ],
  },
  {
    label: "网络",
    items: [
      { to: "/upstream", label: "上游解析", icon: Globe2, end: false },
      { to: "/rewrite", label: "重写与区文件", icon: Waypoints, end: false },
      { to: "/lan", label: "局域网与客户端", icon: Network, end: false },
      { to: "/encrypted", label: "加密 DNS", icon: LockKeyhole, end: false },
    ],
  },
  {
    label: "管理",
    items: [{ to: "/settings", label: "设置", icon: Settings2, end: false }],
  },
];

function NavItem({
  to,
  label,
  icon: Icon,
  end,
  allowLayout,
}: {
  to: string;
  label: string;
  icon: typeof Gauge;
  end: boolean;
  allowLayout: boolean;
}) {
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

export function Sidebar() {
  const status = useStatus();
  const connected = useLiveStore((state) => state.connected);
  const metrics = useLiveStore((state) => state.metrics);
  const { allowLayout } = useMotion();
  const dns = status.data?.dns;
  const running = dns?.running ?? false;
  const qps = metrics?.qps ?? status.data?.metrics.qps ?? 0;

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
        <div className="rounded-panel border border-border bg-surface-2 px-3 py-2.5">
          <div className="flex items-center justify-between text-xs">
            <span className="flex items-center gap-1.5 text-text-2">
              <span
                className={cn(
                  "h-1.5 w-1.5 rounded-full",
                  connected ? "bg-good" : "bg-warn",
                )}
              />
              {connected ? "实时连接" : "正在重连"}
            </span>
            <span className="text-micro tracking-[0.12em] text-text-3">WS</span>
          </div>
          <div className="mt-1.5 flex items-center justify-between text-xs text-text-3">
            <span>{running ? "DNS 运行中" : "DNS 未启动"}</span>
            <span className="num">{qps.toFixed(1)} QPS</span>
          </div>
        </div>
      </div>

      <div className="flex items-center justify-between border-t border-border px-card-x py-3 text-2xs text-text-3">
        <span className="num">v{status.data?.version ?? __APP_VERSION__}</span>
        <span>{resolverModeLabel(dns?.mode)}</span>
      </div>
    </aside>
  );
}
