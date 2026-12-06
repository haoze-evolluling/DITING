import { useEffect, useRef, useState } from "react";
import { AlertTriangle, RefreshCw } from "lucide-react";
import { AnimatePresence, m } from "motion/react";
import { useLocation, useOutlet } from "react-router-dom";

import { useAppBackground, useStatus } from "../../hooks/use-api";
import { MOTION_EASE_OUT, useMotion } from "../../hooks/use-motion";
import { describeError } from "../../lib/api";
import { cn } from "../../lib/cn";
import { cssImageUrl } from "../../lib/format";
import { PRESET_BACKGROUND_URL } from "../../lib/types";
import { Button } from "../ui/button";
import { Collapse } from "../ui/swap";
import { CommandPalette } from "./command-palette";
import { RouteProgress } from "./route-progress";
import { PageSuspense } from "./route-suspense";
import { Sidebar } from "./sidebar";
import { Topbar } from "./topbar";

function AppBackdrop() {
  const background = useAppBackground().data;
  const { isOff } = useMotion();
  const imageUrl =
    background && background.type !== "none"
      ? background.url || (background.type === "preset" ? PRESET_BACKGROUND_URL : "")
      : "";

  return (
    <>
      <div aria-hidden className="ambient-backdrop" />
      {imageUrl && !isOff ? (
        <div
          aria-hidden
          className="app-wallpaper"
          style={{
            backgroundImage: cssImageUrl(imageUrl),
            opacity: Math.min(100, Math.max(0, background?.opacity ?? 40)) / 100,
            filter: background && background.blur > 0 ? `blur(${background.blur}px)` : undefined,
          }}
        />
      ) : null}
      {imageUrl && !isOff ? <div aria-hidden className="app-wallpaper-scrim" /> : null}
    </>
  );
}

function ConnectionBanner() {
  const status = useStatus();

  return (
    <Collapse show={Boolean(status.error)}>
      <div className="flex flex-wrap items-center gap-2 border-b border-warn/25 bg-warn-soft px-5 py-2 text-sm text-warn">
        <AlertTriangle className="h-3.5 w-3.5 shrink-0" />
        <span className="min-w-0 flex-1">{describeError(status.error)}</span>
        <Button
          size="sm"
          variant="ghost"
          className="text-warn hover:bg-warn/10 hover:text-warn"
          onClick={() => void status.refetch()}
        >
          <RefreshCw className="h-3.5 w-3.5" />
          重试
        </Button>
      </div>
    </Collapse>
  );
}

function FrozenOutlet() {
  const element = useOutlet();
  const [node] = useState(element);
  return <>{node}</>;
}

export function AppShell() {
  const location = useLocation();
  const mainRef = useRef<HTMLElement | null>(null);
  const { allowPageEnter, allowStagger, isRich, pageDuration, pageExitDuration } = useMotion();
  const [paletteOpen, setPaletteOpen] = useState(false);
  const [routeState, setRouteState] = useState({
    path: location.pathname,
    stagger: allowStagger,
  });

  if (routeState.path !== location.pathname) {
    setRouteState({ path: location.pathname, stagger: allowStagger });
  }

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        setPaletteOpen((open) => !open);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  const staggerThisRoute = allowStagger && routeState.stagger;

  const scrollToTop = () => {
    mainRef.current?.scrollTo({ top: 0 });
  };

  useEffect(() => {
    if (!allowPageEnter) scrollToTop();
  }, [location.pathname, allowPageEnter]);

  return (
    <div className="relative isolate flex h-full bg-bg">
      <AppBackdrop />
      <RouteProgress />
      <Sidebar />
      <div className="flex min-w-0 flex-1 flex-col">
        <Topbar onOpenPalette={() => setPaletteOpen(true)} />
        <ConnectionBanner />
        <main ref={mainRef} className="app-canvas min-h-0 flex-1 overflow-y-auto">
          <div className="relative mx-auto w-full max-w-[1480px] px-5 py-5 lg:px-7 lg:py-6">
            {allowPageEnter ? (
              <AnimatePresence mode="wait" initial={false} onExitComplete={scrollToTop}>
                <m.div
                  key={location.pathname}
                  initial={{ opacity: 0, y: staggerThisRoute ? 0 : isRich ? 10 : 6 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{
                    opacity: 0,
                    y: isRich ? -4 : -2,
                    transition: { duration: pageExitDuration, ease: MOTION_EASE_OUT },
                  }}
                  transition={{ duration: pageDuration, ease: MOTION_EASE_OUT }}
                  className={cn(staggerThisRoute && "motion-stagger")}
                >
                  <PageSuspense>
                    <FrozenOutlet />
                  </PageSuspense>
                </m.div>
              </AnimatePresence>
            ) : (
              <div key={location.pathname}>
                <PageSuspense>
                  <FrozenOutlet />
                </PageSuspense>
              </div>
            )}
          </div>
        </main>
      </div>
      <CommandPalette open={paletteOpen} onOpenChange={setPaletteOpen} />
    </div>
  );
}
