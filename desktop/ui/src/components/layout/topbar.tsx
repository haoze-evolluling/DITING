import { useState } from "react";
import * as DropdownMenu from "@radix-ui/react-dropdown-menu";
import {
  Check,
  LogOut,
  Menu,
  Monitor,
  Moon,
  Search,
  Sparkles,
  Sun,
  UserRound,
} from "lucide-react";
import { useLocation } from "react-router-dom";

import { useLogout } from "../../hooks/use-logout";
import { MOTION_LEVEL_OPTIONS, useMotion } from "../../hooks/use-motion";
import { cn } from "../../lib/cn";
import { useAuthStore } from "../../stores/auth";
import { useUIStore, type ThemeMode } from "../../stores/ui";
import { findNavEntry } from "./nav-config";
import { MobileNavDrawer } from "./mobile-nav-drawer";

const themeOptions: { value: ThemeMode; label: string; icon: typeof Sun }[] = [
  { value: "system", label: "跟随系统", icon: Monitor },
  { value: "light", label: "浅色", icon: Sun },
  { value: "dark", label: "深色", icon: Moon },
];

const menuClass =
  "motion-popover glass-float z-[70] min-w-[208px] rounded-panel border border-border p-1 shadow-[var(--shadow-pop)]";
const itemClass =
  "motion-surface flex cursor-pointer select-none items-center gap-2 rounded-control px-2.5 py-1.5 text-base text-text outline-none data-[highlighted]:bg-surface-3";

export function Topbar({ onOpenPalette }: { onOpenPalette: () => void }) {
  const location = useLocation();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const theme = useUIStore((state) => state.theme);
  const setTheme = useUIStore((state) => state.setTheme);
  const { effective: motion, isSystemDefault, setMotion } = useMotion();
  const username = useAuthStore((state) => state.username);
  const logout = useLogout();

  const current = findNavEntry(location.pathname);
  const ThemeIcon =
    themeOptions.find((option) => option.value === theme)?.icon ?? Monitor;

  return (
    <>
      <header className="glass-bar flex h-14 shrink-0 items-center justify-between gap-3 border-b border-border px-4 lg:px-6">
        <div className="flex min-w-0 items-center gap-2.5">
          <button
            type="button"
            aria-label="打开导航菜单"
            onClick={() => setDrawerOpen(true)}
            className="motion-btn flex h-8 w-8 shrink-0 items-center justify-center rounded-control text-text-2 hover:bg-surface-3 hover:text-text md:hidden"
          >
            <Menu className="h-4 w-4" />
          </button>
          <img src="/icon.webp" alt="" className="h-6 w-6 rounded-control md:hidden" />
          {/* 顶栏只承载「当前在哪」：运行状态指标已集中在侧栏底部状态卡 */}
          <span className="hidden min-w-0 items-center gap-2 text-base font-medium text-text md:flex">
            {current ? <current.icon className="h-4 w-4 shrink-0 text-text-3" /> : null}
            <span className="truncate">{current?.label ?? "谛听"}</span>
          </span>
        </div>

        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={onOpenPalette}
            aria-label="打开命令面板"
            className="motion-btn flex h-8 items-center gap-2 rounded-control px-2 text-text-3 hover:bg-surface-3 hover:text-text"
          >
            <Search className="h-4 w-4" />
            <span className="hidden text-sm sm:inline">搜索页面</span>
            <kbd className="hidden rounded-chip border border-border bg-surface-2 px-1.5 py-0.5 text-micro font-medium text-text-3 sm:inline">
              Ctrl K
            </kbd>
          </button>

          <DropdownMenu.Root>
            <DropdownMenu.Trigger asChild>
              <button
                type="button"
                aria-label="外观与动画设置"
                className="motion-btn flex h-8 w-8 items-center justify-center rounded-control text-text-2 hover:bg-surface-3 hover:text-text"
              >
                <ThemeIcon className="h-4 w-4" />
              </button>
            </DropdownMenu.Trigger>
            <DropdownMenu.Portal>
              <DropdownMenu.Content align="end" sideOffset={6} className={menuClass}>
                <DropdownMenu.Label className="px-2.5 py-1 text-2xs text-text-3">
                  外观主题
                </DropdownMenu.Label>
                {themeOptions.map((option) => (
                  <DropdownMenu.Item
                    key={option.value}
                    onSelect={() => setTheme(option.value)}
                    className={itemClass}
                  >
                    <option.icon className="h-3.5 w-3.5 text-text-3" />
                    <span className="flex-1">{option.label}</span>
                    {theme === option.value ? <Check className="h-3.5 w-3.5 text-accent" /> : null}
                  </DropdownMenu.Item>
                ))}
                <DropdownMenu.Separator className="my-1 h-px bg-border" />
                <DropdownMenu.Label className="flex items-center justify-between px-2.5 py-1 text-2xs text-text-3">
                  <span className="inline-flex items-center gap-1.5">
                    <Sparkles className="h-3 w-3" />
                    动画效果
                  </span>
                  {isSystemDefault ? <span>默认</span> : null}
                </DropdownMenu.Label>
                {MOTION_LEVEL_OPTIONS.map((option) => (
                  <DropdownMenu.Item
                    key={option.value}
                    onSelect={() => setMotion(option.value)}
                    className={itemClass}
                  >
                    <span className="flex-1">{option.label}</span>
                    <span className="text-2xs text-text-3">{option.performance}</span>
                    {motion === option.value ? (
                      <Check className="h-3.5 w-3.5 shrink-0 text-accent" />
                    ) : (
                      <span className="h-3.5 w-3.5 shrink-0" />
                    )}
                  </DropdownMenu.Item>
                ))}
              </DropdownMenu.Content>
            </DropdownMenu.Portal>
          </DropdownMenu.Root>

          <span className="mx-1 h-5 w-px bg-border" />

          <DropdownMenu.Root>
            <DropdownMenu.Trigger asChild>
              <button
                type="button"
                className="motion-btn flex h-8 items-center gap-2 rounded-control pl-1 pr-2 hover:bg-surface-3"
              >
                <span className="flex h-6 w-6 items-center justify-center rounded-full bg-accent-soft text-xs font-semibold text-accent">
                  {(username ?? "A").slice(0, 1).toUpperCase()}
                </span>
                <span className="hidden text-base text-text-2 sm:inline">
                  {username ?? "admin"}
                </span>
              </button>
            </DropdownMenu.Trigger>
            <DropdownMenu.Portal>
              <DropdownMenu.Content align="end" sideOffset={6} className={menuClass}>
                <DropdownMenu.Label className="px-2.5 py-1.5">
                  <div className="flex items-center gap-1.5 text-base font-medium text-text">
                    <UserRound className="h-3.5 w-3.5 text-text-3" />
                    {username ?? "admin"}
                  </div>
                  <div className="mt-0.5 text-xs text-text-3">管理员账户</div>
                </DropdownMenu.Label>
                <DropdownMenu.Separator className="my-1 h-px bg-border" />
                <DropdownMenu.Item
                  onSelect={() => void logout()}
                  className={cn(itemClass, "text-danger data-[highlighted]:bg-danger-soft")}
                >
                  <LogOut className="h-3.5 w-3.5" />
                  退出登录
                </DropdownMenu.Item>
              </DropdownMenu.Content>
            </DropdownMenu.Portal>
          </DropdownMenu.Root>
        </div>
      </header>

      <MobileNavDrawer open={drawerOpen} onOpenChange={setDrawerOpen} />
    </>
  );
}
