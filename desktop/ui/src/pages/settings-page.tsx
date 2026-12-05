import { useEffect, useState } from "react";
import { Copy, Info, LogOut, Settings2 } from "lucide-react";

import { PageHeader } from "../components/layout/page-header";
import { AppearanceCard } from "../components/settings/appearance-card";
import { AppBackgroundCard } from "../components/settings/app-background-card";
import { BackupCard } from "../components/settings/backup-card";
import { LoginBackgroundCard } from "../components/settings/login-background-card";
import { PasswordCard } from "../components/settings/password-card";
import { QueryLogCard } from "../components/settings/query-log-card";
import { ServiceCard } from "../components/settings/service-card";
import { WebAccessCard } from "../components/settings/web-access-card";
import { Button } from "../components/ui/button";
import { Card, CardContent, CardFooter, CardHeader } from "../components/ui/card";
import { InfoRow } from "../components/ui/info-row";
import { PageBody, PageSection } from "../components/ui/section";
import { useMeta, useStatus } from "../hooks/use-api";
import { useLogout } from "../hooks/use-logout";
import { copyText } from "../lib/clipboard";
import { cn } from "../lib/cn";
import { formatUnixSeconds } from "../lib/format";
import { useAuthStore } from "../stores/auth";

const sections = [
  { id: "appearance", label: "外观与背景" },
  { id: "account", label: "账户与连接" },
  { id: "data", label: "数据与备份" },
  { id: "service", label: "服务与关于" },
] as const;

function AccountCard() {
  const username = useAuthStore((state) => state.username);
  const expiresAt = useAuthStore((state) => state.expiresAt);
  const logout = useLogout();

  return (
    <Card className="flex flex-col">
      <CardHeader title="账户与连接" description="当前管理凭据和桌面服务地址。" />
      <CardContent className="flex-1 pt-1">
        <InfoRow label="管理员">{username ?? "admin"}</InfoRow>
        <InfoRow label="会话到期">{formatUnixSeconds(expiresAt ?? 0)}</InfoRow>
        <InfoRow label="管理服务" mono>
          {window.location.origin}
        </InfoRow>
      </CardContent>
      <CardFooter>
        <span className="text-2xs text-text-3">退出后需要重新输入管理员密码</span>
        <Button size="sm" variant="dangerSoft" onClick={() => void logout()}>
          <LogOut className="h-3.5 w-3.5" />
          退出登录
        </Button>
      </CardFooter>
    </Card>
  );
}

function AboutCard() {
  const status = useStatus();
  const meta = useMeta();

  return (
    <Card>
      <CardHeader
        title="关于"
        description="谛听桌面端与本地优先设计。"
        icon={<Info className="h-4 w-4" />}
      />
      <CardContent className="pt-2">
        <div className="flex items-center gap-3">
          <img src="/icon.webp" alt="" className="h-11 w-11 rounded-panel ring-1 ring-border" />
          <div>
            <div className="text-lg font-semibold text-text">谛听 DITING</div>
            <div className="text-2xs text-text-3">
              桌面管理端 v{__APP_VERSION__} · 服务 v{status.data?.version ?? "—"}
            </div>
          </div>
        </div>
        <p className="mt-3 text-xs leading-5 text-text-3">
          解析、规则、缓存与查询日志均在本机完成。桌面管理端只通过回环地址与本机服务通信，不依赖云端账户。
        </p>
        <div className="mt-3">
          <InfoRow label="开源地址" mono>
            <button
              type="button"
              onClick={() => copyText("https://github.com/haoze-evolluling/DITING", "地址")}
              className="motion-surface inline-flex max-w-full items-center gap-1 break-all text-right hover:text-text"
            >
              github.com/haoze-evolluling/DITING
              <Copy className="h-3 w-3" />
            </button>
          </InfoRow>
          <InfoRow label="许可证">GNU General Public License v3.0</InfoRow>
          <InfoRow label="数据库位置" mono>
            {meta.data?.databasePath ?? "—"}
          </InfoRow>
        </div>
      </CardContent>
    </Card>
  );
}

/** 锚点目录：高亮当前视口所在的分区，点击平滑滚动到对应分区。 */
function SectionDirectory() {
  const [active, setActive] = useState<string>(sections[0].id);

  useEffect(() => {
    const nodes = sections
      .map((section) => document.getElementById(section.id))
      .filter((node): node is HTMLElement => node !== null);
    if (nodes.length === 0) return;

    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((entry) => entry.isIntersecting)
          .sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top);
        if (visible[0]) setActive(visible[0].target.id);
      },
      { rootMargin: "-80px 0px -60% 0px", threshold: 0 },
    );
    nodes.forEach((node) => observer.observe(node));
    return () => observer.disconnect();
  }, []);

  return (
    // 吸顶时保持透明外框，只让胶囊自身带底色与边框：宽度随内容收拢，
    // 不再通栏铺满，避免出现一条没有内容支撑的白条。
    <nav aria-label="设置分区" className="sticky top-3 z-20 mb-6 flex">
      <div className="glass-float inline-flex max-w-full gap-0.5 overflow-x-auto rounded-control border border-border p-1 shadow-[var(--shadow-card)]">
        {sections.map((section) => (
          <a
            key={section.id}
            href={`#${section.id}`}
            onClick={(event) => {
              event.preventDefault();
              document
                .getElementById(section.id)
                ?.scrollIntoView({ behavior: "smooth", block: "start" });
              setActive(section.id);
            }}
            className={cn(
              "motion-surface shrink-0 rounded-chip px-3 py-1.5 text-sm font-medium",
              active === section.id
                ? "bg-accent-soft text-accent"
                : "text-text-3 hover:bg-surface-3 hover:text-text",
            )}
          >
            {section.label}
          </a>
        ))}
      </div>
    </nav>
  );
}

export function SettingsPage() {
  return (
    <>
      <PageHeader
        title="设置"
        icon={Settings2}
        description="外观、日志、桌面服务与连接信息"
      />
      <SectionDirectory />

      <PageBody>
        <PageSection
          id="appearance"
          title="外观与背景"
          description="主题、强调色、动画档位，以及登录页与主界面背景"
        >
          <div className="card-grid-2">
            <AppearanceCard />
            <AppBackgroundCard />
            <LoginBackgroundCard />
          </div>
        </PageSection>

        <PageSection
          id="account"
          title="账户与连接"
          description="管理员凭据、密码与 Web 远程管理"
        >
          <div className="card-grid-2">
            <AccountCard />
            <PasswordCard />
            <div className="card-grid-full">
              <WebAccessCard />
            </div>
          </div>
        </PageSection>

        <PageSection
          id="data"
          title="数据与备份"
          description="查询日志留存策略与配置导入导出"
        >
          <div className="card-grid-2">
            <QueryLogCard />
            <BackupCard />
          </div>
        </PageSection>

        <PageSection
          id="service"
          title="服务与关于"
          description="系统服务安装状态、运行环境与版本信息"
        >
          <div className="card-grid-2">
            <ServiceCard />
            <AboutCard />
          </div>
        </PageSection>
      </PageBody>
    </>
  );
}
