"use client";

import { AdminWorklistToolbar } from "@/components/admin/AdminWorklistToolbar";
import type { EventItem } from "@/utils/adminReports";

interface Props {
  events: EventItem[];
  selectedEventId: string;
  onSelect: (id: string) => void;
  searchEvent: string;
  onSearch: (value: string) => void;
  isExporting: boolean;
  onExport: () => void;
  loading: boolean;
  loadError: boolean;
}

export default function AttendanceReport({ events, selectedEventId, onSelect, searchEvent, onSearch, isExporting, onExport, loading, loadError }: Props) {
  const filteredEvents = events.filter((event) => event.title.toLowerCase().includes(searchEvent.toLowerCase()));
  return <section className="space-y-4 rounded-xl bg-white p-5">
    <h2 className="text-base font-semibold text-slate-900">Điểm danh sự kiện</h2>
    <p className="text-sm text-slate-600">Tải CSV gồm MSSV, họ tên, email, trạng thái điểm danh, giờ check-in và người quét.</p>
    <AdminWorklistToolbar searchLabel="Tìm sự kiện" searchValue={searchEvent} onSearchChange={onSearch} searchPlaceholder="Tên sự kiện" filters={
      <label className="text-sm text-slate-700">Sự kiện
        <select value={selectedEventId} onChange={(event) => onSelect(event.target.value)} disabled={loading || loadError || filteredEvents.length === 0} className="mt-1 block min-h-11 max-w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-900">
          {!filteredEvents.some((event) => event.id === selectedEventId) && <option value={selectedEventId}>Sự kiện đã chọn</option>}
          {filteredEvents.map((event) => <option key={event.id} value={event.id}>{event.title} · {new Date(event.start_at).toLocaleDateString("vi-VN")} · {event.current_registered} đăng ký</option>)}
        </select>
      </label>
    } />
    {loading && <p role="status" className="text-sm text-slate-600">Đang tải sự kiện...</p>}
    {!loading && !loadError && filteredEvents.length === 0 && <p className="text-sm text-slate-600">Không có sự kiện phù hợp.</p>}
    <button type="button" onClick={onExport} disabled={isExporting || loading || loadError || !selectedEventId} className="min-h-11 rounded-lg bg-slate-900 px-4 text-sm font-semibold text-white hover:bg-slate-800 disabled:opacity-50">{isExporting ? "Đang xử lý..." : "Tải CSV điểm danh"}</button>
  </section>;
}
