import {
  keepPreviousData,
  useQuery,
  type UseQueryOptions,
  type UseQueryResult,
} from "@tanstack/react-query";

import { api } from "../lib/api";
import type {
  AdapterInfo,
  AuthStatus,
  BlockedServicesResponse,
  CacheConfig,
  CacheDomainStat,
  CacheEntriesResponse,
  CachePersistStatus,
  CacheStats,
  ClientGroupConfigResponse,
  EncryptedDNSStatus,
  FilterConfig,
  FilterListsResponse,
  FilterPauseResponse,
  FilterRulesResponse,
  LanStatus,
  Background,
  MetaInfo,
  QueryLogConfig,
  QueryLogStats,
  QuerySearchParams,
  QuerySearchResult,
  ResolverConfig,
  RewriteRule,
  SafeBrowsingResponse,
  SafeSearchConfig,
  ScheduleConfigResponse,
  ServiceStatus,
  StatusResponse,
  WebStatus,
  ZoneConfigResponse,
} from "../lib/types";
import { useAuthStore } from "../stores/auth";

type AuthedQueryOptions<T> = Omit<UseQueryOptions<T>, "queryKey" | "queryFn" | "enabled"> & {
  enabled?: boolean;
};

/** 管理 API 查询：未登录时不请求，失败只重试一次。 */
function useAuthedQuery<T>(
  queryKey: readonly unknown[],
  queryFn: () => Promise<T>,
  options: AuthedQueryOptions<T> = {},
): UseQueryResult<T> {
  const token = useAuthStore((state) => state.token);
  const { enabled = true, ...rest } = options;
  return useQuery({
    queryKey,
    queryFn,
    enabled: Boolean(token) && enabled,
    retry: 1,
    ...rest,
  });
}

export function useAuthStatus(): UseQueryResult<AuthStatus> {
  return useQuery({
    queryKey: ["auth-status"],
    queryFn: api.authStatus,
    retry: 1,
    refetchInterval: 30_000,
  });
}

export function useLoginBackground(): UseQueryResult<Background> {
  return useQuery({
    queryKey: ["login-background"],
    queryFn: api.loginBackground,
    staleTime: 30_000,
    retry: 1,
  });
}

export function useAppBackground(): UseQueryResult<Background> {
  return useAuthedQuery(["app-background"], api.appBackground, { staleTime: 30_000 });
}

export function useMeta(): UseQueryResult<MetaInfo> {
  return useQuery({
    queryKey: ["meta"],
    queryFn: api.meta,
    staleTime: 60_000,
    retry: 1,
  });
}

export function useStatus(): UseQueryResult<StatusResponse> {
  return useAuthedQuery(["status"], api.status, { refetchInterval: 5_000 });
}

export function useServiceStatus(): UseQueryResult<ServiceStatus> {
  return useAuthedQuery(["service-status"], api.serviceStatus, {
    refetchInterval: 30_000,
  });
}

export function useAdapters(enabled = true): UseQueryResult<AdapterInfo[]> {
  return useAuthedQuery(["adapters"], api.adapters, {
    enabled,
    refetchInterval: 20_000,
  });
}

export function useQueryStats(): UseQueryResult<QueryLogStats> {
  return useAuthedQuery(["query-stats"], api.queryStats, {
    refetchInterval: 15_000,
  });
}

export function useQueryLogConfig(): UseQueryResult<QueryLogConfig> {
  return useAuthedQuery(["query-config"], api.queryConfig);
}

export function useQueryLogSearch(
  params: QuerySearchParams,
  enabled = true,
): UseQueryResult<QuerySearchResult> {
  return useAuthedQuery(["query-search", params], () => api.querySearch(params), {
    enabled,
    placeholderData: keepPreviousData,
    refetchOnWindowFocus: false,
  });
}

export function useUpstreamConfig(): UseQueryResult<ResolverConfig> {
  return useAuthedQuery(["upstream-config"], api.upstreamConfig, {
    refetchInterval: 30_000,
  });
}

export function useFilterConfig(): UseQueryResult<FilterConfig> {
  return useAuthedQuery(["filter-config"], api.filterConfig);
}

export function useFilterLists(): UseQueryResult<FilterListsResponse> {
  return useAuthedQuery(["filter-lists"], api.filterLists, {
    refetchInterval: 30_000,
  });
}

export function useCustomRules(): UseQueryResult<FilterRulesResponse> {
  return useAuthedQuery(["filter-rules"], api.customRules);
}

export function useFilterSchedule(): UseQueryResult<ScheduleConfigResponse> {
  return useAuthedQuery(["filter-schedule"], api.filterSchedule, {
    refetchInterval: 60_000,
  });
}

export function useFilterPause(): UseQueryResult<FilterPauseResponse> {
  return useAuthedQuery(["filter-pause"], api.filterPause, {
    refetchInterval: 15_000,
  });
}

export function useBlockedServices(): UseQueryResult<BlockedServicesResponse> {
  return useAuthedQuery(["blocked-services"], api.blockedServices);
}

export function useLanStatus(): UseQueryResult<LanStatus> {
  return useAuthedQuery(["lan-status"], api.lanStatus, {
    refetchInterval: 30_000,
  });
}

export function useEncryptedStatus(): UseQueryResult<EncryptedDNSStatus> {
  return useAuthedQuery(["encrypted-status"], api.encryptedStatus, {
    refetchInterval: 60_000,
  });
}

export function useCacheStats(): UseQueryResult<CacheStats> {
  return useAuthedQuery(["cache-stats"], api.cacheStats, {
    refetchInterval: 10_000,
  });
}

export function useCacheConfig(): UseQueryResult<CacheConfig> {
  return useAuthedQuery(["cache-config"], api.cacheConfig);
}

export function useCacheEntries(
  query: string,
  limit: number,
): UseQueryResult<CacheEntriesResponse> {
  return useAuthedQuery(["cache-entries", query, limit], () => api.cacheEntries(query, limit), {
    placeholderData: keepPreviousData,
    refetchOnWindowFocus: false,
  });
}

export function useCacheTop(limit = 10): UseQueryResult<CacheDomainStat[]> {
  return useAuthedQuery(["cache-top", limit], () => api.cacheTop(limit), {
    refetchInterval: 30_000,
  });
}

export function useCachePersistStatus(): UseQueryResult<CachePersistStatus> {
  return useAuthedQuery(["cache-persist"], api.cachePersistStatus, {
    refetchInterval: 30_000,
  });
}

export function useRewriteRules(): UseQueryResult<RewriteRule[]> {
  return useAuthedQuery(["rewrite-rules"], api.rewriteRules, {
    refetchInterval: 30_000,
  });
}

export function useZoneConfig(): UseQueryResult<ZoneConfigResponse> {
  return useAuthedQuery(["zone-config"], api.zoneConfig, {
    refetchInterval: 30_000,
  });
}

export function useSafeSearchConfig(): UseQueryResult<SafeSearchConfig> {
  return useAuthedQuery(["safesearch-config"], api.safeSearchConfig);
}

export function useSafeBrowsing(): UseQueryResult<SafeBrowsingResponse> {
  return useAuthedQuery(["safebrowsing"], api.safeBrowsingStatus, {
    refetchInterval: 30_000,
  });
}

export function useClientGroups(): UseQueryResult<ClientGroupConfigResponse> {
  return useAuthedQuery(["client-groups"], api.clientGroups, {
    refetchInterval: 60_000,
  });
}

export function useWebStatus(): UseQueryResult<WebStatus> {
  return useAuthedQuery(["web-status"], api.webStatus, {
    refetchInterval: 30_000,
  });
}
