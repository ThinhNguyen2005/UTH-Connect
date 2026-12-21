"use client";

import { AdminWorklistToolbar } from "@/components/admin/AdminWorklistToolbar";
import type { EventItem } from "@/utils/adminReports";

interface Props {
  events: EventItem[];
  searchEvent: string;
  onSearch: (value: string) => void;
  isExporting: boolean;
  onExport: (id: string) => void;
  loading: boolean;
  loadError: boolean;
}

export default function AttendanceReport({ events, searchEvent, onSearch, isExporting, onExport, loading, loadError }: Props) {
  const filteredEvents = events.filter((event) => event.title.toLowerCase().includes(searchEvent.toLowerCase()));
  return <section className="space-y-4 rounded-xl bg-white p-5">
    <h2 className="text-base font-semibold text-slate-900">Điểm danh sự kiện</h2>
    <p className="text-sm text-slate-600">Tải CSV gồm MSSV, họ tên, email, trạng thái điểm danh, giờ check-in và người quét.</p>
    <AdminWorklistToolbar searchLabel="Tìm sự kiện" searchValue={searchEvent} onSearchChange={onSearch} searchPlaceholder="Tên sự kiện" />
    {loading && <p role="status" className="text-sm text-slate-600">Đang tải sự kiện...</p>}
    {!loading && !loadError && filteredEvents.length === 0 && <p className="text-sm text-slate-600">{events.length === 0 ? "Chưa có sự kiện để xuất báo cáo." : "Không có sự kiện phù hợp."}</p>}
    {!loading && !loadError && filteredEvents.length > 0 && <ul aria-label="Sự kiện phù hợp" className="divide-y divide-slate-200">
      {filteredEvents.map((event) => <li key={event.id} className="flex flex-col gap-3 py-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <h3 className="text-sm font-semibold text-slate-900">{event.title}</h3>
          <p className="mt-1 text-sm text-slate-600">{new Date(event.start_at).toLocaleDateString("vi-VN")} · {event.current_registered} đăng ký</p>
        </div>
        <button type="button" aria-label={`Tải CSV điểm danh: ${event.title}`} aria-busy={isExporting} onClick={() => onExport(event.id)} disabled={isExporting} className="min-h-11 shrink-0 rounded-lg bg-slate-900 px-4 text-sm font-semibold text-white hover:bg-slate-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-uth-navy disabled:opacity-50">Tải CSV điểm danh</button>
      </li>)}
    </ul>}
  </section>;
}
