import type { Metadata } from "next";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { SystemMonitoring } from "@/features/system-monitoring/components/SystemMonitoring";

export const metadata: Metadata = {
  title: "Giám sát hệ thống",
  robots: { index: false, follow: false },
};

export default function AdminMonitoringPage() {
  return (
    <AdminLayout>
      <SystemMonitoring />
    </AdminLayout>
  );
}
