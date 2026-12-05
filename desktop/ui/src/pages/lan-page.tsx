import { Network } from "lucide-react";

import { AccessControlCard } from "../components/lan/access-control-card";
import { ClientGroupsCard } from "../components/lan/client-groups-card";
import { ClientsCard } from "../components/lan/clients-card";
import { LanServiceCard } from "../components/lan/lan-service-card";
import { RateLimitCard } from "../components/lan/rate-limit-card";
import { PageHeader } from "../components/layout/page-header";
import { PageBody, PageSection } from "../components/ui/section";

export function LanPage() {
  return (
    <>
      <PageHeader
        title="局域网与客户端"
        icon={Network}
        description="对外 DNS 服务、访问控制、速率限制与客户端识别"
      />
      <PageBody>
        <PageSection title="对外服务" description="53 端口开放、防火墙与访问控制">
          <div className="card-grid-2">
            <LanServiceCard />
            <AccessControlCard />
          </div>
        </PageSection>

        <PageSection title="客户端管理" description="速率限制、别名与按成员分组策略">
          <div className="card-grid-2">
            <RateLimitCard />
            <ClientsCard />
          </div>
          <div className="mt-section">
            <ClientGroupsCard />
          </div>
        </PageSection>
      </PageBody>
    </>
  );
}
