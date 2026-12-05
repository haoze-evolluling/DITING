import { useEffect, useMemo, useRef, useState } from "react";
import * as DialogPrimitive from "@radix-ui/react-dialog";
import { CornerDownLeft, Search } from "lucide-react";
import { useLocation, useNavigate } from "react-router-dom";

import { cn } from "../../lib/cn";
import { prefetchRoute } from "../../lib/route-prefetch";
import { navGroups, type NavEntry } from "./nav-config";

interface PaletteItem {
  key: string;
  label: string;
  group: string;
  icon: NavEntry["icon"];
  to: string;
  end: boolean;
  keywords: string[];
}

const items: PaletteItem[] = navGroups.flatMap((group) =>
  group.items.map((entry) => ({
    key: entry.to,
    label: entry.label,
    group: group.label,
    icon: entry.icon,
    to: entry.to,
    end: entry.end ?? false,
    keywords: [entry.short ?? "", ...(entry.keywords ?? [])],
  })),
);

function matches(entry: PaletteItem, keyword: string): boolean {
  if (!keyword) return true;
  const haystack = [entry.label, ...entry.keywords].join(" ").toLowerCase();
  return keyword.split(/\s+/).every((part) => haystack.includes(part));
}

/**
 * 命令面板：Ctrl / Cmd + K 打开，按名称或关键词跳转到任意页面。
 * 11 个页面分散在 4 个导航分组里，窄窗口下也没有完整导航，这里提供统一入口。
 */
export function CommandPalette({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const navigate = useNavigate();
  const location = useLocation();
  const [keyword, setKeyword] = useState("");
  const [active, setActive] = useState(0);
  const listRef = useRef<HTMLDivElement | null>(null);

  const filtered = useMemo(
    () => items.filter((entry) => matches(entry, keyword.trim().toLowerCase())),
    [keyword],
  );

  useEffect(() => {
    if (!open) {
      setKeyword("");
      setActive(0);
    }
  }, [open]);

  useEffect(() => {
    setActive(0);
  }, [keyword]);

  // 预取当前候选，命中后跳转不再等待 chunk。
  useEffect(() => {
    if (!open) return;
    for (const entry of filtered.slice(0, 4)) prefetchRoute(entry.to);
  }, [open, filtered]);

  const go = (to: string) => {
    onOpenChange(false);
    if (to !== location.pathname) navigate(to);
  };

  const onKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.key === "ArrowDown") {
      event.preventDefault();
      setActive((current) => (filtered.length ? (current + 1) % filtered.length : 0));
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      setActive((current) =>
        filtered.length ? (current - 1 + filtered.length) % filtered.length : 0,
      );
    } else if (event.key === "Enter") {
      event.preventDefault();
      const entry = filtered[active];
      if (entry) go(entry.to);
    }
  };

  // 让高亮项保持在可视区内。
  useEffect(() => {
    const node = listRef.current?.querySelector<HTMLElement>(
      `[data-index="${active}"]`,
    );
    node?.scrollIntoView({ block: "nearest" });
  }, [active]);

  return (
    <DialogPrimitive.Root open={open} onOpenChange={onOpenChange}>
      <DialogPrimitive.Portal>
        <DialogPrimitive.Overlay className="motion-overlay fixed inset-0 z-50 bg-[rgba(6,14,26,0.42)] backdrop-blur-[2px]" />
        <DialogPrimitive.Content className="motion-dialog glass-float fixed left-1/2 top-[14vh] z-50 w-[min(520px,calc(100vw-32px))] -translate-x-1/2 overflow-hidden rounded-card border border-border shadow-[var(--shadow-pop)] focus:outline-none">
          <DialogPrimitive.Title className="sr-only">搜索页面</DialogPrimitive.Title>
          <DialogPrimitive.Description className="sr-only">
            输入页面名称或关键词，回车跳转。
          </DialogPrimitive.Description>

          <div className="flex items-center gap-2.5 border-b border-border px-4">
            <Search className="h-4 w-4 shrink-0 text-text-3" />
            <input
              autoFocus
              value={keyword}
              onChange={(event) => setKeyword(event.target.value)}
              onKeyDown={onKeyDown}
              placeholder="跳转到页面，例如「缓存」「证书」「家长」"
              aria-label="搜索页面"
              className="h-11 min-w-0 flex-1 bg-transparent text-md text-text outline-none placeholder:text-text-3"
            />
            <kbd className="shrink-0 rounded-chip border border-border bg-surface-2 px-1.5 py-0.5 text-micro font-medium text-text-3">
              Esc
            </kbd>
          </div>

          <div ref={listRef} className="max-h-[320px] overflow-y-auto p-1.5">
            {filtered.length === 0 ? (
              <p className="px-3 py-8 text-center text-sm text-text-3">
                没有匹配的页面
              </p>
            ) : (
              filtered.map((entry, index) => {
                const Icon = entry.icon;
                const current = entry.end
                  ? location.pathname === entry.to
                  : location.pathname.startsWith(entry.to);
                return (
                  <button
                    key={entry.to}
                    type="button"
                    data-index={index}
                    onMouseEnter={() => setActive(index)}
                    onClick={() => go(entry.to)}
                    className={cn(
                      "motion-surface flex w-full items-center gap-2.5 rounded-control px-2.5 py-2 text-left text-base",
                      index === active ? "bg-surface-3 text-text" : "text-text-2",
                    )}
                  >
                    <Icon
                      className={cn(
                        "h-4 w-4 shrink-0",
                        current ? "text-accent" : "text-text-3",
                      )}
                    />
                    <span className="min-w-0 flex-1 truncate">{entry.label}</span>
                    {current ? (
                      <span className="shrink-0 text-2xs text-accent">当前</span>
                    ) : null}
                    <span className="shrink-0 text-2xs text-text-3">{entry.group}</span>
                  </button>
                );
              })
            )}
          </div>

          <div className="card-band flex items-center justify-between border-t border-border px-4 py-2 text-2xs text-text-3">
            <span className="flex items-center gap-3">
              <span className="flex items-center gap-1">
                <kbd className="rounded-chip border border-border bg-surface px-1 py-0.5 text-micro">
                  ↑↓
                </kbd>
                选择
              </span>
              <span className="flex items-center gap-1">
                <CornerDownLeft className="h-3 w-3" />
                跳转
              </span>
            </span>
            <span>共 {items.length} 个页面</span>
          </div>
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  );
}
