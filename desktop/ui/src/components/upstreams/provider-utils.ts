import type { ProviderConfig } from "../../lib/types";

/** 去掉分隔符后校验证书公钥指纹；空字符串表示未固定。 */
export function validatePin(pin: string | undefined): string | null {
  const cleaned = (pin ?? "").replace(/[:\s]/g, "");
  if (!cleaned) return null;
  return /^[0-9a-fA-F]{64}$/.test(cleaned)
    ? null
    : "证书指纹需为 64 位十六进制（SHA-256）";
}

/** 校验 DoH URL：必须是带主机名的绝对 http(s) 地址。 */
export function validateDohUrl(url: string): string | null {
  const value = url.trim();
  if (!value) return "请填写 DoH URL";
  const match = /^https?:\/\//i.exec(value);
  if (!match) return "DoH URL 需以 http:// 或 https:// 开头";
  const authority = value.slice(match[0].length).split(/[/?#]/)[0] ?? "";
  const hostPort = authority.includes("@")
    ? authority.slice(authority.lastIndexOf("@") + 1)
    : authority;
  const host = hostPort.startsWith("[")
    ? hostPort.slice(1).split("]")[0]
    : hostPort.split(":")[0];
  return host ? null : "DoH URL 缺少主机名";
}

/** 校验 DoT / 传统 DNS 的 host[:port] 服务器地址。 */
export function validateServer(server: string): string | null {
  const value = server.trim();
  if (!value) return "请填写服务器地址";
  if (value.includes("://")) return "服务器地址不应包含协议前缀";
  if (/[/\s]/.test(value)) return "服务器地址不合法";
  const host = value.startsWith("[")
    ? value.slice(1).split("]")[0]
    : value.split(":")[0];
  return host ? null : "服务器地址缺少主机名";
}

/** 路径为空或为 `/` 时补成 `/dns-query`，与服务端规范化保持一致。 */
export function normalizeDohUrl(raw: string): string {
  const value = raw.trim();
  if (!value) return "";
  const lower = value.toLowerCase();
  const schemeLength = lower.startsWith("https://")
    ? "https://".length
    : lower.startsWith("http://")
      ? "http://".length
      : 0;
  if (schemeLength === 0) return value;
  const rest = value.slice(schemeLength);
  const authorityEnd = rest.search(/[/?#]/);
  const authority = authorityEnd < 0 ? rest : rest.slice(0, authorityEnd);
  const tail = authorityEnd < 0 ? "" : rest.slice(authorityEnd);
  const pathEnd = tail.search(/[?#]/);
  const path = pathEnd < 0 ? tail : tail.slice(0, pathEnd);
  if (path === "" || path === "/") {
    return `${value.slice(0, schemeLength)}${authority}/dns-query${pathEnd < 0 ? "" : tail.slice(pathEnd)}`;
  }
  return value;
}

export function normalizeProvider(provider: ProviderConfig): ProviderConfig {
  const protocol = (provider.protocol ?? "").toUpperCase();
  const weight = Number(provider.weight);
  return {
    id: provider.id.trim(),
    protocol,
    server: provider.server.trim(),
    // 非 DoH 协议不保留 URL，避免切换协议后遗留无效地址。
    url: protocol === "DOH" ? normalizeDohUrl(provider.url) : "",
    weight: Number.isFinite(weight) && weight >= 1 ? Math.trunc(weight) : 1,
    pin: (provider.pin ?? "").trim(),
  };
}
