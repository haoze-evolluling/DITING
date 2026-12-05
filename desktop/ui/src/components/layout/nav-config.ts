import {
  Database,
  Gauge,
  Globe2,
  LockKeyhole,
  Network,
  ScrollText,
  Settings2,
  ShieldBan,
  ShieldCheck,
  SlidersHorizontal,
  Waypoints,
} from "lucide-react";

export interface NavEntry {
  to: string;
  label: string;
  /** 窄窗口图标导航使用的短标签，缺省时用 label */
  short?: string;
  icon: React.ComponentType<{ className?: string }>;
  end?: boolean;
  /** 命令面板中的搜索关键词 */
  keywords?: string[];
}

export interface NavGroup {
  label: string;
  items: NavEntry[];
}

/** 全站导航单一来源：侧栏、窄窗口抽屉、命令面板共用，避免三处各写一份。 */
export const navGroups: NavGroup[] = [
  {
    label: "运行",
    items: [
      { to: "/", label: "概览", icon: Gauge, end: true, keywords: ["dashboard", "状态", "首页"] },
      { to: "/logs", label: "查询日志", short: "日志", icon: ScrollText, keywords: ["log", "记录", "审计"] },
      { to: "/cache", label: "解析缓存", short: "缓存", icon: Database, keywords: ["cache", "ttl", "命中"] },
    ],
  },
  {
    label: "防护",
    items: [
      { to: "/filter", label: "规则与拦截", short: "规则", icon: ShieldBan, keywords: ["filter", "订阅", "adblock"] },
      { to: "/safety", label: "安全搜索与浏览", short: "安全", icon: ShieldCheck, keywords: ["safesearch", "家长", "威胁"] },
      { to: "/advanced", label: "DNS 高级与隐私", short: "高级", icon: SlidersHorizontal, keywords: ["privacy", "ecs", "dns64", "hosts"] },
    ],
  },
  {
    label: "网络",
    items: [
      { to: "/upstream", label: "上游解析", short: "上游", icon: Globe2, keywords: ["upstream", "bootstrap", "分流"] },
      { to: "/rewrite", label: "重写与区文件", short: "重写", icon: Waypoints, keywords: ["rewrite", "zone", "cname"] },
      { to: "/lan", label: "局域网与客户端", short: "局域网", icon: Network, keywords: ["lan", "客户端", "限速"] },
      { to: "/encrypted", label: "加密 DNS", short: "加密", icon: LockKeyhole, keywords: ["dot", "doh", "证书"] },
    ],
  },
  {
    label: "管理",
    items: [
      { to: "/settings", label: "设置", icon: Settings2, keywords: ["setting", "外观", "备份", "密码"] },
    ],
  },
];

/** 扁平化后的导航项，供命令面板与窄窗口抽屉遍历。 */
export const navEntries: NavEntry[] = navGroups.flatMap((group) => group.items);

/** 按路径查找导航项，用于顶栏标题与命令面板高亮。 */
export function findNavEntry(pathname: string): NavEntry | undefined {
  return navEntries.find((entry) =>
    entry.end ? pathname === entry.to : pathname.startsWith(entry.to),
  );
}
