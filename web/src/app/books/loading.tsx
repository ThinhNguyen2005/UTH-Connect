import { PortalLayout } from "@/components/layout/PortalLayout";

export default function BooksLoading() {
  return <PortalLayout><p role="status" className="py-12 text-center text-slate-500">Đang tải sách giáo trình...</p></PortalLayout>;
}
