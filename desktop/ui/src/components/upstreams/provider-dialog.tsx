import { useEffect, useState } from "react";
import { ScanLine } from "lucide-react";
import { toast } from "sonner";

import { api, describeError } from "../../lib/api";
import type { ProviderConfig } from "../../lib/types";
import { Field } from "../ui/field";
import { Button } from "../ui/button";
import {
  Dialog,
  DialogBody,
  DialogContent,
  DialogFooter,
  DialogHeader,
} from "../ui/dialog";
import { Input } from "../ui/input";
import { Select } from "../ui/select";
import {
  normalizeProvider,
  validateDohUrl,
  validatePin,
  validateServer,
} from "./provider-utils";

const protocolOptions = [
  { value: "PLAIN", label: "UDP / TCP（传统 DNS）" },
  { value: "DOT", label: "DoT（DNS over TLS）" },
  { value: "DOH", label: "DoH（DNS over HTTPS）" },
];

const emptyProvider: ProviderConfig = {
  id: "",
  protocol: "DOT",
  server: "",
  url: "",
  weight: 1,
  pin: "",
};

export function ProviderDialog({
  open,
  onOpenChange,
  initial,
  onSubmit,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  initial: ProviderConfig | null;
  onSubmit: (provider: ProviderConfig) => boolean | void;
}) {
  const [draft, setDraft] = useState<ProviderConfig>(emptyProvider);
  const [stamp, setStamp] = useState("");
  const [parsing, setParsing] = useState(false);

  useEffect(() => {
    if (!open) return;
    setDraft(initial ? { ...emptyProvider, ...initial } : { ...emptyProvider });
    setStamp("");
  }, [open, initial]);

  const update = (patch: Partial<ProviderConfig>) =>
    setDraft((current) => ({ ...current, ...patch }));

  const parseStamp = async () => {
    if (!stamp.trim()) {
      toast.error("请先粘贴 DNS Stamp");
      return;
    }
    setParsing(true);
    try {
      const parsed = await api.parseStamp(stamp.trim());
      setDraft((current) => ({
        ...current,
        id: current.id || parsed.providerName || parsed.server || parsed.url || "新上游",
        protocol: parsed.protocol || current.protocol,
        server: parsed.server || current.server,
        url: parsed.url || current.url,
        pin: parsed.pin || current.pin,
      }));
      toast.success("已从 Stamp 解析上游信息");
    } catch (error) {
      toast.error(describeError(error));
    } finally {
      setParsing(false);
    }
  };

  const protocol = draft.protocol.toUpperCase();
  const isDoh = protocol === "DOH";
  const idError = draft.id.trim().length > 0 ? null : "请填写上游名称";
  const pinError = validatePin(draft.pin);
  const endpointError = isDoh ? validateDohUrl(draft.url) : validateServer(draft.server);
  const valid = !idError && !pinError && !endpointError;

  const submit = () => {
    if (!valid) {
      toast.error(idError ?? endpointError ?? pinError ?? "请完善上游配置");
      return;
    }
    // 父组件可能因重名等原因拒绝本次提交，此时保持对话框打开。
    if (onSubmit(normalizeProvider(draft)) === false) return;
    onOpenChange(false);
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader
          title={initial ? "编辑上游" : "添加上游"}
          description="支持传统 DNS、DoT 与 DoH。名称将作为上游标识，必须唯一。"
        />
        <DialogBody className="space-y-section">
          <div className="rounded-panel border border-border bg-surface-2 p-3">
            <div className="flex items-center justify-between gap-2">
              <span className="flex items-center gap-1.5 text-xs text-text-2">
                <ScanLine className="h-3.5 w-3.5 text-text-3" />
                从 DNS Stamp 导入
              </span>
              <Button size="sm" variant="ghost" loading={parsing} onClick={() => void parseStamp()}>
                解析
              </Button>
            </div>
            <Input
              className="mt-2"
              value={stamp}
              placeholder="sdns://..."
              onChange={(event) => setStamp(event.target.value)}
            />
          </div>

          <Field label="名称">
            <Input
              value={draft.id}
              placeholder="例如：阿里云 (DoT)"
              onChange={(event) => update({ id: event.target.value })}
            />
          </Field>

          <Field label="协议">
            <Select
              value={draft.protocol.toUpperCase()}
              options={protocolOptions}
              onValueChange={(value) => update({ protocol: value })}
            />
          </Field>

          {isDoh ? (
            <Field
              label="DoH URL"
              hint={
                <span className={endpointError ? "text-danger" : undefined}>
                  {endpointError ?? "例如 https://dns.alidns.com/dns-query"}
                </span>
              }
            >
              <Input
                value={draft.url}
                placeholder="https://example.com/dns-query"
                onChange={(event) => update({ url: event.target.value })}
              />
            </Field>
          ) : (
            <Field
              label="服务器地址"
              hint={
                <span className={endpointError ? "text-danger" : undefined}>
                  {endpointError ??
                    (protocol === "PLAIN"
                      ? "例如 223.5.5.5:53；省略端口时默认 53"
                      : "例如 dns.alidns.com:853；省略端口时默认 853")}
                </span>
              }
            >
              <Input
                value={draft.server}
                placeholder={protocol === "PLAIN" ? "1.1.1.1:53" : "dns.alidns.com:853"}
                onChange={(event) => update({ server: event.target.value })}
              />
            </Field>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="权重" hint="智能选择与并发竞速中提高优先级">
              <Input
                type="number"
                min={1}
                step={1}
                value={draft.weight ?? 1}
                onChange={(event) => update({ weight: Number(event.target.value) })}
              />
            </Field>
            <Field
              label="证书公钥指纹"
              hint={
                <span className={pinError ? "text-danger" : undefined}>
                  {pinError ?? "可选，用于固定 DoT/DoH 证书"}
                </span>
              }
            >
              <Input
                value={draft.pin ?? ""}
                placeholder="64 位十六进制，可含冒号"
                onChange={(event) => update({ pin: event.target.value })}
              />
            </Field>
          </div>
        </DialogBody>
        <DialogFooter>
          <Button variant="ghost" onClick={() => onOpenChange(false)}>
            取消
          </Button>
          <Button variant="primary" onClick={submit} disabled={!valid}>
            保存上游
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
