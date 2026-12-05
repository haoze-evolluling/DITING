import { ShieldBan } from "lucide-react";

import { BlockedServicesCard } from "../components/filters/blocked-services-card";
import { CustomRulesCard } from "../components/filters/custom-rules-card";
import { FilterListsCard } from "../components/filters/filter-lists-card";
import { FilterOverviewCard } from "../components/filters/filter-overview-card";
import { ScheduleCard } from "../components/filters/schedule-card";
import { PageHeader } from "../components/layout/page-header";
import { PageBody, PageSection } from "../components/ui/section";

export function FilterPage() {
  return (
    <>
      <PageHeader
        title="规则与拦截"
        icon={ShieldBan}
        description="订阅源、自定义规则、内置服务与时间计划"
      />
      <PageBody>
        <PageSection title="拦截状态" description="总开关、拦截统计与临时暂停">
          <div className="card-grid-2">
            <FilterOverviewCard />
            <ScheduleCard />
          </div>
        </PageSection>

        <PageSection title="规则来源" description="在线订阅源与本地自定义规则">
          <div className="card-grid-2">
            <FilterListsCard />
            <CustomRulesCard />
          </div>
        </PageSection>

        <PageSection title="内置服务" description="按应用或整组阻断内置域名">
          <BlockedServicesCard />
        </PageSection>
      </PageBody>
    </>
  );
}
