import { useState } from "react";
import { toast } from "sonner";

import { api, describeError } from "../../lib/api";
import type { ProviderConfig, UpstreamTestResult } from "../../lib/types";
import type { TestState } from "./provider-row";

interface ProviderTestOptions {
  successMessage?: (provider: ProviderConfig, result: UpstreamTestResult) => string;
}

export function useProviderTests(options: ProviderTestOptions = {}) {
  const [tests, setTests] = useState<Record<string, TestState>>({});

  const testProvider = async (provider: ProviderConfig) => {
    setTests((current) => ({ ...current, [provider.id]: { loading: true } }));
    try {
      const result = await api.testUpstream(provider);
      setTests((current) => ({ ...current, [provider.id]: { loading: false, result } }));
      if (result.success) {
        toast.success(options.successMessage?.(provider, result) ?? `${provider.id} 测试通过`);
      } else {
        toast.error(`${provider.id} 测试失败：${result.error ?? "未知错误"}`);
      }
    } catch (error) {
      const message = describeError(error);
      setTests((current) => ({
        ...current,
        [provider.id]: { loading: false, error: message },
      }));
      toast.error(message);
    }
  };

  const testAll = async (providers: ProviderConfig[]) => {
    for (const provider of providers) {
      await testProvider(provider);
    }
  };

  return { tests, testProvider, testAll, clearTests: () => setTests({}) };
}
