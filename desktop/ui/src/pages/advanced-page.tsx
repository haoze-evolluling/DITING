import { SlidersHorizontal } from "lucide-react";

import { Dns64Card } from "../components/advanced/dns64-card";
import { EcsCard } from "../components/advanced/ecs-card";
import { HostsCard } from "../components/advanced/hosts-card";
import { PrivacyCard } from "../components/advanced/privacy-card";
import { RebindCard } from "../components/advanced/rebind-card";
import { PageHeader } from "../components/layout/page-header";
import { PageBody, PageSection } from "../components/ui/section";

export function AdvancedPage() {
  return (
    <>
      <PageHeader
        title="DNS 高级与隐私"
        icon={SlidersHorizontal}
        description="协议加固、重绑定防御、Hosts、ECS 与 DNS64"
      />
      <PageBody>
        <PageSection title="隐私与协议" description="响应细节、敏感记录与协议降级行为">
          <div className="card-grid-2">
            <PrivacyCard />
          </div>
        </PageSection>

        <PageSection title="解析防护" description="重绑定防御与本机 Hosts 覆盖">
          <div className="card-grid-2">
            <RebindCard />
            <HostsCard />
          </div>
        </PageSection>

        <PageSection title="地址扩展" description="客户端子网与 IPv6 合成">
          <div className="card-grid-2">
            <EcsCard />
            <Dns64Card />
          </div>
        </PageSection>
      </PageBody>
    </>
  );
}
