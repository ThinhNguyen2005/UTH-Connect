import { Suspense } from "react";
import HomeContent from "@/components/home/HomeContent";
import RecoveryRedirect from "@/components/home/RecoveryRedirect";

export const dynamic = "force-dynamic";

export default function PortalHomePage() {
  return <>
    <RecoveryRedirect />
    <Suspense fallback={<p role="status">Đang tải trang chủ...</p>}>
      <HomeContent />
    </Suspense>
  </>;
}
