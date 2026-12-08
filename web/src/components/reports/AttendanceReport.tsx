"use client";

import { Download, Search } from "lucide-react";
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
  const filteredEvents = events.filter(event => event.title.toLowerCase().includes(searchEvent.toLowerCase()));
  return (
<div className="space-y-6">
          <div className="bg-white rounded-xl p-6 shadow-subtle">
            <h2 className="text-sm font-bold text-slate-900 mb-2">
              Xuất Danh Sách Sinh Viên Điểm Danh Sự Kiện
            </h2>
            <p className="text-xs text-slate-500 mb-4">
              File CSV xuất ra chuẩn cấu trúc như trên ứng dụng Android: gồm MSSV, Họ tên, Email, Trạng thái Điểm danh, Giờ check-in và Người quét.
            </p>

            <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-3 mb-4">
              <div className="relative flex-1">
                <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 stroke-[1.5]" />
                <input
                  type="text"
                  placeholder="Tìm sự kiện theo tên..."
                  value={searchEvent}
                  onChange={(e) => onSearch(e.target.value)}
                  className="w-full pl-9 pr-3 py-2 bg-slate-50 border-0 rounded-lg text-xs focus:ring-2 focus:ring-slate-900 focus:bg-white transition"
                />
              </div>

              <button
                onClick={onExport}
                disabled={isExporting || loading || loadError || !selectedEventId}
                className="inline-flex items-center justify-center gap-2 px-4 py-2 bg-slate-900 text-white rounded-lg text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98] disabled:opacity-50"
              >
                <Download className="w-4 h-4 stroke-[1.5]" />
                <span>{isExporting ? "Đang xử lý..." : "Tải CSV Điểm Danh"}</span>
              </button>
            </div>

            {/* Event list selection */}
            <div className="max-h-[360px] overflow-y-auto space-y-2 pr-1">
              {loading && <p role="status" className="text-sm text-slate-500">Đang tải sự kiện...</p>}
              {!loading && !loadError && !filteredEvents.length && <p className="text-sm text-slate-500">Không có sự kiện phù hợp.</p>}
              {filteredEvents.map((evt) => (
                <div
                  key={evt.id}
                  onClick={() => onSelect(evt.id)}
                  className={`p-3.5 rounded-lg cursor-pointer transition flex items-center justify-between ${
                    selectedEventId === evt.id
                      ? "bg-slate-900 text-white shadow-sm"
                      : "bg-[#F8FAFC] text-slate-800 hover:bg-slate-100"
                  }`}
                >
                  <div>
                    <div className="font-semibold text-xs leading-snug line-clamp-1">
                      {evt.title}
                    </div>
                    <div
                      className={`text-[11px] mt-0.5 ${
                        selectedEventId === evt.id ? "text-slate-300" : "text-slate-400"
                      }`}
                    >
                      {new Date(evt.start_at).toLocaleDateString("vi-VN")} • {evt.campus || "Toàn trường"}
                    </div>
                  </div>

                  <div className="text-right">
                    <span
                      className={`text-[10px] font-semibold px-2 py-0.5 rounded tabular-nums ${
                        selectedEventId === evt.id
                          ? "bg-white/20 text-white"
                          : "bg-slate-200/80 text-slate-700"
                      }`}
                    >
                      {evt.current_registered} đăng ký
                    </span>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
  );
}
