import { Suspense, useEffect, type ReactNode } from "react";

import { finishRouteProgress, startRouteProgress } from "./route-progress";

function RouteFallback() {
  useEffect(() => {
    startRouteProgress();
    return () => finishRouteProgress();
  }, []);
  return <div className="min-h-[320px]" aria-hidden />;
}

function RouteReady() {
  useEffect(() => {
    finishRouteProgress();
  }, []);
  return null;
}

export function PageSuspense({ children }: { children: ReactNode }) {
  return (
    <Suspense fallback={<RouteFallback />}>
      {children}
      <RouteReady />
    </Suspense>
  );
}
