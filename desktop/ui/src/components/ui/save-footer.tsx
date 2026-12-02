import { Save } from "lucide-react";

import { Button } from "./button";
import { CardFooter } from "./card";

const labels = {
  standard: { dirty: "存在未保存修改", clean: "配置已同步" },
  upstream: { dirty: "存在未保存的修改", clean: "配置已与运行服务同步" },
} as const;

/** 配置卡片底部：左侧提示草稿状态，右侧保存按钮。 */
export function SaveFooter({
  dirty,
  valid = true,
  pending,
  onSave,
  variant = "standard",
  showIcon = true,
}: {
  dirty: boolean;
  valid?: boolean;
  pending: boolean;
  onSave: () => void;
  variant?: keyof typeof labels;
  showIcon?: boolean;
}) {
  const text = labels[variant];
  return (
    <CardFooter>
      <span className="text-[10.5px] text-text-3">
        {dirty ? text.dirty : text.clean}
      </span>
      <Button
        size="sm"
        variant="primary"
        disabled={!dirty || !valid}
        loading={pending}
        onClick={onSave}
      >
        {showIcon ? <Save className="h-3.5 w-3.5" /> : null}
        保存
      </Button>
    </CardFooter>
  );
}
