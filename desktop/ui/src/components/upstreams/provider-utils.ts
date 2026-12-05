import type { ProviderConfig } from "../../lib/types";

export function normalizeProvider(provider: ProviderConfig): ProviderConfig {
  return {
    id: provider.id.trim(),
    protocol: (provider.protocol ?? "").toUpperCase(),
    server: provider.server.trim(),
    url: provider.url.trim(),
    weight: Number(provider.weight) > 0 ? Number(provider.weight) : 1,
    pin: (provider.pin ?? "").trim(),
  };
}
