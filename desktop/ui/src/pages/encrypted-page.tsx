import { LockKeyhole } from "lucide-react";

import { EncryptedAclCard } from "../components/encrypted/acl-card";
import { CertCard } from "../components/encrypted/cert-card";
import { EncryptedServiceCard } from "../components/encrypted/encrypted-service-card";
import { PageHeader } from "../components/layout/page-header";
import { PageBody, PageSection } from "../components/ui/section";

export function EncryptedPage() {
  return (
    <>
      <PageHeader
        title="加密 DNS"
        icon={LockKeyhole}
        description="DoT / DoH 监听、服务证书与反向代理来源"
      />
      <PageBody>
        <PageSection title="监听与证书" description="DoT / DoH 开关、端口与 TLS 凭据">
          <div className="card-grid-2">
            <EncryptedServiceCard />
            <CertCard />
          </div>
        </PageSection>

        <PageSection title="访问来源" description="反向代理与可信客户端来源">
          <EncryptedAclCard />
        </PageSection>
      </PageBody>
    </>
  );
}
