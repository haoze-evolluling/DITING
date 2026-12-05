import { useAuthStore } from "../stores/auth";

import { downloadFile } from "./download";
import type {
  AdapterInfo,
  ApiEnvelope,
  AuthStatus,
  BlockedServicesResponse,
  BlockingSchedule,
  CacheConfig,
  CacheDomainStat,
  CacheEntriesResponse,
  CachePersistStatus,
  CacheStats,
  CheckHostResult,
  ClientGroup,
  ClientGroupConfigResponse,
  ConfigImportResult,
  DiagnosticPingResult,
  DiagnosticQueryResult,
  DiagnosticTraceResult,
  DiagnosticUpstreamResult,
  ECSConfig,
  EmergencyRestoreResult,
  EncryptedDNSStatus,
  FilterConfig,
  FilterList,
  FilterListsResponse,
  FilterPauseResponse,
  FilterRulesResponse,
  FilterStats,
  HostsConfig,
  LanStatus,
  Background,
  BackgroundInput,
  LoginResult,
  MetaInfo,
  PortCheckResult,
  ProviderConfig,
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
  StampParseResult,
  StatusResponse,
  UpstreamTestResult,
  WebStatus,
  ZoneConfigResponse,
  ZoneTestResponse,
} from "./types";

export class ApiError extends Error {
  status: number;
  conflict?: unknown;

  constructor(message: string, status = 0, conflict?: unknown) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.conflict = conflict;
  }
}

interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "DELETE";
  body?: unknown;
  query?: Record<string, string | number | boolean | undefined>;
  signal?: AbortSignal;
  auth?: boolean;
}

function buildUrl(path: string, query?: RequestOptions["query"]): string {
  const url = path;
  if (!query) return url;
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === "") continue;
    params.set(key, String(value));
  }
  const suffix = params.toString();
  return suffix ? `${url}?${suffix}` : url;
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = "GET", body, query, signal, auth = true } = options;
  const headers: Record<string, string> = { Accept: "application/json" };
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (auth) {
    const token = useAuthStore.getState().token;
    if (token) headers.Authorization = `Bearer ${token}`;
  }

  let response: Response;
  try {
    response = await fetch(buildUrl(path, query), {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    });
  } catch (error) {
    if (error instanceof DOMException && error.name === "AbortError") throw error;
    throw new ApiError(
      "无法连接谛听管理服务。请确认 diting-service 正在运行，并检查管理端口。",
    );
  }

  const text = await response.text();
  let payload: ApiEnvelope<T> | null = null;
  if (text) {
    try {
      payload = JSON.parse(text) as ApiEnvelope<T>;
    } catch {
      payload = null;
    }
  }

  if (response.status === 401 && path !== "/api/v1/auth/login") {
    useAuthStore.getState().clear();
  }

  if (!response.ok || !payload || payload.success === false) {
    const message =
      payload?.error ||
      payload?.message ||
      `请求失败（HTTP ${response.status}）`;
    throw new ApiError(message, response.status, payload?.conflict);
  }

  return payload.data as T;
}

type WriteOptions = Omit<RequestOptions, "method" | "body">;

/** POST 简写：请求体可省略，认证与查询参数按需透传。 */
function post<T>(path: string, body?: unknown, options: WriteOptions = {}): Promise<T> {
  return request<T>(path, { ...options, method: "POST", body });
}

function del<T>(path: string, query?: RequestOptions["query"]): Promise<T> {
  return request<T>(path, { method: "DELETE", query });
}

export const api = {
  health: () => request<string>("/api/v1/health", { auth: false }),
  meta: () => request<MetaInfo>("/api/v1/meta", { auth: false }),
  authStatus: () => request<AuthStatus>("/api/v1/auth/status", { auth: false }),

  setup: (username: string, password: string) =>
    post<void>("/api/v1/auth/setup", { username, password }, { auth: false }),

  login: (username: string, password: string) =>
    post<LoginResult>("/api/v1/auth/login", { username, password }, { auth: false }),

  resetPassword: (newPassword: string) =>
    post<LoginResult>("/api/v1/auth/reset-password", { newPassword }, { auth: false }),

  logout: () => post<void>("/api/v1/auth/logout"),

  changePassword: (username: string, oldPassword: string, newPassword: string) =>
    post<void>("/api/v1/auth/password", { username, oldPassword, newPassword }),

  // 登录页背景：GET 供登录页在未认证时读取，写入需有效会话
  loginBackground: () =>
    request<Background>("/api/v1/auth/background", { auth: false }),
  setLoginBackground: (input: BackgroundInput) =>
    post<Background>("/api/v1/auth/background", input),
  resetLoginBackground: () => del<Background>("/api/v1/auth/background"),

  // 主界面背景：只对已登录用户可见，GET 与写入都需有效会话
  appBackground: () => request<Background>("/api/v1/app/background"),
  setAppBackground: (input: BackgroundInput) =>
    post<Background>("/api/v1/app/background", input),
  resetAppBackground: () => del<Background>("/api/v1/app/background"),

  status: () => request<StatusResponse>("/api/v1/status"),
  serviceStatus: () => request<ServiceStatus>("/api/v1/service/status"),
  adapters: () => request<AdapterInfo[]>("/api/v1/adapters"),

  // 配置备份
  exportConfig: () =>
    downloadFile("/api/v1/config/export", "DITING-config.json"),
  importConfig: (content: string) =>
    post<ConfigImportResult>("/api/v1/config/import", { content }),

  startDns: () => post<void>("/api/v1/dns/start"),
  stopDns: () => post<void>("/api/v1/dns/stop"),
  enableTakeover: () => post<void>("/api/v1/takeover/enable"),
  disableTakeover: () => post<void>("/api/v1/takeover/disable"),
  setAdapterTakeover: (adapterId: string, enable: boolean) =>
    post<void>("/api/v1/takeover/adapter", { adapterId, enable }),
  emergencyRestore: () =>
    post<EmergencyRestoreResult>("/api/v1/takeover/emergency-restore"),

  portCheck: () => request<PortCheckResult>("/api/v1/portcheck"),
  portAutofix: (startDns: boolean) =>
    post<PortCheckResult>("/api/v1/portcheck/autofix", { startDNS: startDns }),

  // 网络诊断
  diagnoseQuery: (domain: string, qtype: string) =>
    post<DiagnosticQueryResult>("/api/v1/diagnostics/query", { domain, qtype }),
  diagnoseUpstreams: (domain: string, attempts: number) =>
    post<DiagnosticUpstreamResult[]>("/api/v1/diagnostics/upstreams", {
      domain,
      attempts,
    }),
  diagnosePing: (target: string, count: number, timeoutSeconds: number) =>
    post<DiagnosticPingResult>("/api/v1/diagnostics/ping", {
      target,
      count,
      timeoutSeconds,
    }),
  diagnoseTrace: (target: string, maxHops: number) =>
    post<DiagnosticTraceResult>("/api/v1/diagnostics/traceroute", {
      target,
      maxHops,
    }),

  queryStats: () => request<QueryLogStats>("/api/v1/querylog/stats"),
  querySearch: (params: QuerySearchParams) =>
    request<QuerySearchResult>("/api/v1/querylog/search", {
      query: { ...params, includeFile: true },
    }),
  queryConfig: () => request<QueryLogConfig>("/api/v1/querylog/config"),
  updateQueryConfig: (patch: Partial<QueryLogConfig>) =>
    post<void>("/api/v1/querylog/config", patch),
  clearQueryLog: () => post<void>("/api/v1/querylog/clear"),
  exportQueryLog: (params: QuerySearchParams, format: "csv" | "json") =>
    downloadFile(
      buildUrl("/api/v1/querylog/export", { ...params, format }),
      `DITING-querylog.${format}`,
    ),

  // 解析缓存
  cacheStats: () => request<CacheStats>("/api/v1/cache/stats"),
  cacheEntries: (query = "", limit = 100) =>
    request<CacheEntriesResponse>("/api/v1/cache/entries", {
      query: { query, limit },
    }),
  cacheTop: (limit = 10) =>
    request<CacheDomainStat[]>("/api/v1/cache/top", { query: { limit } }),
  clearCache: () => post<void>("/api/v1/cache/clear"),
  cacheConfig: () => request<CacheConfig>("/api/v1/cache/config"),
  updateCacheConfig: (patch: Partial<CacheConfig>) =>
    post<void>("/api/v1/cache/config", patch),
  cachePersistStatus: () =>
    request<CachePersistStatus>("/api/v1/cache/persist"),
  dumpCache: () => post<CachePersistStatus>("/api/v1/cache/dump"),
  loadCache: () => post<CachePersistStatus>("/api/v1/cache/load"),

  // 上游解析
  upstreamConfig: () => request<ResolverConfig>("/api/v1/upstream"),
  configureUpstream: (patch: Partial<ResolverConfig>) =>
    post<void>("/api/v1/upstream/configure", patch),
  testUpstream: (
    provider: Pick<ProviderConfig, "protocol" | "server" | "url" | "pin">,
  ) => post<UpstreamTestResult>("/api/v1/upstream/test", provider),
  configureBootstrap: (patch: {
    enabled?: boolean;
    servers: { id: string; name: string; address: string; weight?: number }[];
  }) => post<void>("/api/v1/bootstrap/configure", patch),
  parseStamp: (stamp: string) =>
    post<StampParseResult>("/api/v1/upstream/stamp", { stamp }),

  // 规则与拦截
  filterStats: () => request<FilterStats>("/api/v1/filter/stats"),
  filterConfig: () => request<FilterConfig>("/api/v1/filter/config"),
  updateFilterConfig: (patch: Partial<FilterConfig>) =>
    post<void>("/api/v1/filter/config", patch),
  filterLists: () => request<FilterListsResponse>("/api/v1/filter/lists"),
  addFilterList: (list: Partial<FilterList>) =>
    post<void>("/api/v1/filter/lists/add", list),
  updateFilterList: (list: FilterList) =>
    post<void>("/api/v1/filter/lists/update", list),
  deleteFilterList: (id: string) =>
    post<void>("/api/v1/filter/lists/delete", { id }),
  refreshFilterLists: (id?: string) =>
    post<void>("/api/v1/filter/lists/refresh", id ? { id } : {}),
  customRules: () => request<FilterRulesResponse>("/api/v1/filter/rules"),
  saveCustomRules: (rules: string[]) =>
    post<void>("/api/v1/filter/rules", { rules }),
  checkDomain: (domain: string, qtype = "A") =>
    post<CheckHostResult>("/api/v1/filter/check", { domain, qtype }),
  filterSchedule: () =>
    request<ScheduleConfigResponse>("/api/v1/filter/schedule"),
  configureSchedule: (patch: {
    enabled?: boolean;
    schedules?: BlockingSchedule[];
  }) => post<void>("/api/v1/filter/schedule", patch),
  filterPause: () => request<FilterPauseResponse>("/api/v1/filter/pause"),
  setFilterPause: (paused: boolean, durationSec = 0) =>
    post<void>("/api/v1/filter/pause", { paused, durationSec }),
  blockedServices: () =>
    request<BlockedServicesResponse>("/api/v1/filter/services"),
  configureBlockedServices: (patch: {
    ids?: string[];
    groups?: string[];
    schedules?: Record<string, BlockingSchedule[]>;
  }) => post<BlockedServicesResponse>("/api/v1/filter/services", patch),

  // DNS 高级与隐私
  configureDns64: (patch: { enabled: boolean; prefixes: string[] }) =>
    post<void>("/api/v1/dns/dns64/configure", patch),
  configureUnqualified: (blockUnqualified: boolean) =>
    post<void>("/api/v1/dns/unqualified/configure", { blockUnqualified }),
  configurePrivacy: (patch: {
    enableEDE?: boolean;
    blockPrivatePTR?: boolean;
    blockIPv6?: boolean;
    blockECH?: boolean;
    ednsPadding?: number;
    blockANY?: boolean;
    blockANYMode?: string;
  }) => post<void>("/api/v1/dns/privacy/configure", patch),
  configureRebind: (patch: { enabled?: boolean; allowedDomains?: string[] }) =>
    post<void>("/api/v1/dns/rebind/configure", patch),
  configureHosts: (patch: Partial<HostsConfig>) =>
    post<void>("/api/v1/dns/hosts/configure", patch),
  configureEcs: (patch: Partial<ECSConfig>) =>
    post<void>("/api/v1/dns/ecs/configure", patch),

  // 域名重写与区文件
  rewriteRules: () => request<RewriteRule[]>("/api/v1/dns/rewrite/rules"),
  addRewriteRule: (rule: RewriteRule) =>
    post<void>("/api/v1/dns/rewrite/rules", rule),
  deleteRewriteRule: (domain: string) =>
    del<void>("/api/v1/dns/rewrite/rules", { domain }),
  configureRewrite: (patch: {
    enabled?: boolean;
    ttl?: number;
    rules?: RewriteRule[];
  }) => post<void>("/api/v1/dns/rewrite/configure", patch),
  zoneConfig: () =>
    request<ZoneConfigResponse>("/api/v1/dns/zone/config"),
  configureZone: (patch: {
    enabled?: boolean;
    ttl?: number;
    zones?: { id: string; origin: string; content: string; enabled: boolean }[];
  }) => post<ZoneConfigResponse>("/api/v1/dns/zone/config", patch),
  testZone: (origin: string, content: string, ttl: number) =>
    post<ZoneTestResponse>("/api/v1/dns/zone/test", { origin, content, ttl }),

  // 安全搜索与安全浏览
  safeSearchConfig: () =>
    request<SafeSearchConfig>("/api/v1/safesearch/config"),
  configureSafeSearch: (patch: {
    enabled?: boolean;
    disabled?: string[];
    ttl?: number;
  }) => post<void>("/api/v1/safesearch/config", patch),
  safeBrowsingStatus: () =>
    request<SafeBrowsingResponse>("/api/v1/filter/safebrowsing"),
  configureSafeBrowsing: (patch: {
    enabled?: boolean;
    parentalEnabled?: boolean;
    timeoutMs?: number;
    cacheSize?: number;
    // 服务端请求结构体按 camelCase 推导为 cacheTtlSeconds。
    cacheTtlSeconds?: number;
  }) => post<SafeBrowsingResponse>("/api/v1/filter/safebrowsing", patch),

  // 局域网与客户端
  lanStatus: () => request<LanStatus>("/api/v1/dns/lan"),
  configureLan: (allowLAN: boolean, configureFirewall: boolean) =>
    post<void>("/api/v1/dns/lan/configure", { allowLAN, configureFirewall }),
  configureLanFirewall: (enable: boolean) =>
    post<void>("/api/v1/dns/lan/firewall", { enable }),
  configureAccess: (allowedClients: string[], blockedClients: string[]) =>
    post<void>("/api/v1/dns/access/configure", {
      allowedClients,
      blockedClients,
    }),
  configureRateLimit: (patch: {
    enabled: boolean;
    rate: number;
    burst: number;
    ipv4Prefix: number;
    ipv6Prefix: number;
    exemptIPs: string[];
  }) =>
    post<void>("/api/v1/dns/ratelimit/configure", {
      enabled: patch.enabled,
      rate: patch.rate,
      burst: patch.burst,
      ipv4Prefix: patch.ipv4Prefix,
      ipv6Prefix: patch.ipv6Prefix,
      // 状态接口返回 exemptIPs，但请求结构体按 camelCase 推导为 exemptIps。
      exemptIps: patch.exemptIPs,
    }),
  setClientAlias: (ip: string, name: string) =>
    post<void>("/api/v1/clients/alias", { ip, name }),
  clientGroups: () =>
    request<ClientGroupConfigResponse>("/api/v1/clients/groups"),
  configureClientGroups: (patch: {
    enabled?: boolean;
    groups?: ClientGroup[];
  }) => post<void>("/api/v1/clients/groups", patch),

  // Web 远程管理
  webStatus: () => request<WebStatus>("/api/v1/web/status"),
  configureWeb: (patch: {
    enabled: boolean;
    port: number;
    configureFirewall: boolean;
  }) => post<void>("/api/v1/web/configure", patch),
  configureWebFirewall: (enable: boolean) =>
    post<void>("/api/v1/web/firewall", { enable }),

  // 加密 DNS
  encryptedStatus: () =>
    request<EncryptedDNSStatus>("/api/v1/encrypted/dns/status"),
  configureEncryptedDns: (patch: Record<string, unknown>) =>
    post<EncryptedDNSStatus>("/api/v1/encrypted/dns/configure", patch),
  generateEncryptedCert: (patch: {
    keyType: string;
    commonName: string;
    dnsNames: string[];
    ipAddresses: string[];
    validDays: number;
    force: boolean;
  }) =>
    post<EncryptedDNSStatus>("/api/v1/encrypted/dns/cert/generate", patch),
  importEncryptedCert: (patch: {
    mode: "pem" | "pkcs12";
    certPem?: string;
    keyPem?: string;
    data?: string;
    password?: string;
  }) =>
    post<EncryptedDNSStatus>("/api/v1/encrypted/dns/cert/import", patch),
  configureEncryptedAcl: (patch: {
    enabled?: boolean;
    trustedSources?: string[];
    clientIpHeader?: string;
    confirmUnrestricted?: boolean;
  }) => post<EncryptedDNSStatus>("/api/v1/encrypted/dns/acl", patch),

  downloadMobileConfig: (protocol: "https" | "tls") =>
    downloadFile(
      `/api/v1/encrypted/mobileconfig?protocol=${protocol}`,
      `diting-${protocol}.mobileconfig`,
    ),
};

export function websocketUrl(token: string): string {
  const wsOrigin = window.location.origin
    .replace(/^http:/i, "ws:")
    .replace(/^https:/i, "wss:");
  return `${wsOrigin}/api/v1/events?token=${encodeURIComponent(token)}`;
}

export function describeError(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  if (error instanceof Error) return error.message;
  return "操作失败，请稍后重试。";
}
