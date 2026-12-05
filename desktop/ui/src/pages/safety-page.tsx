import { ShieldCheck } from "lucide-react";

import { PageHeader } from "../components/layout/page-header";
import { SafeBrowsingCard } from "../components/safety/safebrowsing-card";
import { SafeSearchCard } from "../components/safety/safesearch-card";
import { PageBody, PageSection } from "../components/ui/section";

export function SafetyPage() {
  return (
    <>
      <PageHeader
        title="安全搜索与浏览"
        icon={ShieldCheck}
        description="强制安全搜索结果、威胁情报拦截与家长控制"
      />
      <PageBody>
        <PageSection title="内容过滤" description="搜索引擎安全搜索与上游威胁情报">
          <div className="card-grid-2">
            <SafeSearchCard />
            <SafeBrowsingCard />
          </div>
        </PageSection>
      </PageBody>
    </>
  );
}
