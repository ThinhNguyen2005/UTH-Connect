"use client";

import React, { useEffect, useRef, useState } from "react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import AttendanceReport from "@/components/reports/AttendanceReport";
import { AdminBriefingCard } from "@/features/admin-briefing/components/AdminBriefingCard";
import { buildAttendanceReport, buildEventsReport, buildUsersReport, buildHousingReport, buildBooksReport, loadReportEvents, type EventItem, type ReportDownload } from "@/utils/adminReports";
import { downloadReportCsv } from "@/utils/downloadReportCsv";
import {
  Download,
  Calendar,
  Users,
  Home,
  BookOpen,
  CheckCircle2,
  Clock,
} from "lucide-react";

export default function AdminReportsPage() {
  const [activeTab, setActiveTab] = useState<"attendance" | "events" | "users" | "community">("attendance");
  const [events, setEvents] = useState<EventItem[]>([]);
  const [selectedEventId, setSelectedEventId] = useState<string>("");
  const [searchEvent, setSearchEvent] = useState("");
  const [isExporting, setIsExporting] = useState(false);
  const [exportMessage, setExportMessage] = useState<string | null>(null);
  const [exportError, setExportError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(false);
  const [reload, setReload] = useState(0);
  const exporting = useRef(false);

  useEffect(() => {
    let active = true;
    async function loadEvents() {
      setLoading(true);
      setLoadError(false);
      try {
        const data = await loadReportEvents(supabaseBrowserClient);
        if (!active) return;
        setEvents(data);
        setSelectedEventId(data[0]?.id ?? "");
      } catch {
        if (active) {
          setEvents([]);
          setSelectedEventId("");
          setLoadError(true);
        }
      } finally {
        if (active) setLoading(false);
      }
    }
    void loadEvents();
    return () => { active = false; };
  }, [reload]);

  const runExport = async (build: () => Promise<ReportDownload>) => {
    if (exporting.current) return;
    exporting.current = true;
    setIsExporting(true);
    setExportMessage(null);
    setExportError(null);
    try {
      const report = await build();
      downloadReportCsv(report);
      setExportMessage(report.message);
    } catch {
      setExportError("Không thể xuất báo cáo. Vui lòng kiểm tra kết nối và quyền truy cập rồi thử lại.");
    } finally {
      exporting.current = false;
      setIsExporting(false);
    }
  };
  const handleExportAttendance = () => runExport(() => buildAttendanceReport(supabaseBrowserClient, selectedEventId, events));
  const handleExportEvents = () => runExport(() => buildEventsReport(supabaseBrowserClient));
  const handleExportUsers = () => runExport(() => buildUsersReport(supabaseBrowserClient));
  const handleExportHousing = () => runExport(() => buildHousingReport(supabaseBrowserClient));
  const handleExportBooks = () => runExport(() => buildBooksReport(supabaseBrowserClient));

  return (
    <AdminLayout>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="admin-heading">
            Xuất báo cáo
          </h1>
          <p className="mt-1 text-sm leading-6 text-slate-600">
            Chọn loại báo cáo để tải tệp CSV dùng trong Excel.
          </p>
        </div>
      </div>

      {exportMessage && (
        <div className="mb-6 p-4 rounded-xl bg-emerald-50 text-emerald-800 text-xs font-semibold flex items-center gap-2 shadow-subtle">
          <CheckCircle2 className="w-4 h-4 text-emerald-600 shrink-0" />
          <span>{exportMessage}</span>
        </div>
      )}

      {exportError && <p role="alert" className="mb-6 p-4 rounded-xl bg-slate-100 text-slate-900 text-sm">{exportError}</p>}
      {loadError && (
        <p role="alert" className="mb-6 text-sm text-slate-700">
          Không tải được danh sách sự kiện. <button type="button" onClick={() => setReload(value => value + 1)} className="underline">Thử lại</button>
        </p>
      )}

      <div className="mb-6">
        <AdminBriefingCard
          scope="reports"
          dataSignature={loading ? undefined : `${events.length}:${reload}`}
          disabled={loadError}
        />
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap gap-2 mb-6">
        <button
          type="button"
          aria-pressed={activeTab === "attendance"}
          onClick={() => setActiveTab("attendance")}
          className={`min-h-11 px-3 py-2 rounded-lg text-sm font-semibold whitespace-nowrap shrink-0 flex items-center gap-2 transition ${
            activeTab === "attendance"
              ? "bg-teal-700 text-white"
              : "bg-white text-slate-600 hover:bg-slate-100"
          }`}
        >
          <Clock className="w-4 h-4 stroke-[1.5]" />
          <span>Điểm danh Sự kiện</span>
        </button>

        <button
          type="button"
          aria-pressed={activeTab === "events"}
          onClick={() => setActiveTab("events")}
          className={`min-h-11 px-3 py-2 rounded-lg text-sm font-semibold whitespace-nowrap shrink-0 flex items-center gap-2 transition ${
            activeTab === "events"
              ? "bg-teal-700 text-white"
              : "bg-white text-slate-600 hover:bg-slate-100"
          }`}
        >
          <Calendar className="w-4 h-4 stroke-[1.5]" />
          <span>Tất cả Sự kiện</span>
        </button>

        <button
          type="button"
          aria-pressed={activeTab === "users"}
          onClick={() => setActiveTab("users")}
          className={`min-h-11 px-3 py-2 rounded-lg text-sm font-semibold whitespace-nowrap shrink-0 flex items-center gap-2 transition ${
            activeTab === "users"
              ? "bg-teal-700 text-white"
              : "bg-white text-slate-600 hover:bg-slate-100"
          }`}
        >
          <Users className="w-4 h-4 stroke-[1.5]" />
          <span>Tài khoản và quyền</span>
        </button>

        <button
          type="button"
          aria-pressed={activeTab === "community"}
          onClick={() => setActiveTab("community")}
          className={`min-h-11 px-3 py-2 rounded-lg text-sm font-semibold whitespace-nowrap shrink-0 flex items-center gap-2 transition ${
            activeTab === "community"
              ? "bg-teal-700 text-white"
              : "bg-white text-slate-600 hover:bg-slate-100"
          }`}
        >
          <Home className="w-4 h-4 stroke-[1.5]" />
          <span>Tin trọ và chợ sách</span>
        </button>
      </div>

      {/* Tab 1: Điểm danh Sự kiện */}
      {activeTab === "attendance" && (
        <AttendanceReport events={events} selectedEventId={selectedEventId} onSelect={setSelectedEventId} searchEvent={searchEvent} onSearch={setSearchEvent} isExporting={isExporting} onExport={handleExportAttendance} loading={loading} loadError={loadError} />
      )}

      {/* Tab 2: Tất cả Sự kiện */}
      {activeTab === "events" && (
        <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-subtle">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mb-4">
            <div>
              <h2 className="text-sm font-bold text-slate-900">
                Danh sách sự kiện
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                Bao gồm danh sách sự kiện, thời gian, số lượng đăng ký, sức chứa và điểm rèn luyện.
              </p>
            </div>

            <button
              onClick={handleExportEvents}
              disabled={isExporting}
              className="inline-flex items-center gap-2 px-4 py-2 bg-teal-700 text-white rounded-lg text-xs font-semibold hover:bg-teal-800 transition disabled:opacity-50"
            >
              <Download className="w-4 h-4 stroke-[1.5]" />
              <span>{isExporting ? "Đang xuất..." : "Tải CSV"}</span>
            </button>
          </div>
          <div className="p-4 rounded-lg bg-slate-50 text-xs text-slate-600">
            Hiện có <strong className="text-slate-900 font-semibold tabular-nums">{events.length}</strong> sự kiện được lưu trong hệ thống.
          </div>
        </div>
      )}

      {/* Tab 3: Tài khoản & RBAC */}
      {activeTab === "users" && (
        <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-subtle">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mb-4">
            <div>
              <h2 className="text-sm font-bold text-slate-900">
                Tài khoản và quyền
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                Danh sách chi tiết thành viên, email, vai trò (admin, organizer, student) và trạng thái xác thực MSSV.
              </p>
            </div>

            <button
              onClick={handleExportUsers}
              disabled={isExporting}
              className="inline-flex items-center gap-2 px-4 py-2 bg-teal-700 text-white rounded-lg text-xs font-semibold hover:bg-teal-800 transition disabled:opacity-50"
            >
              <Download className="w-4 h-4 stroke-[1.5]" />
              <span>{isExporting ? "Đang xuất..." : "Tải CSV"}</span>
            </button>
          </div>
          <div className="p-4 rounded-lg bg-slate-50 text-xs text-slate-600">
            Hỗ trợ rà soát định kỳ danh sách sinh viên xác thực và ban tổ chức sự kiện.
          </div>
        </div>
      )}

      {/* Tab 4: Tiện ích Nhà trọ & Chợ sách */}
      {activeTab === "community" && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-subtle flex flex-col justify-between">
            <div>
              <div className="flex items-center gap-2 mb-2">
                <Home className="w-4 h-4 text-slate-700 stroke-[1.5]" />
                <h2 className="text-sm font-bold text-slate-900">
                  Tin trọ
                </h2>
              </div>
              <p className="text-xs text-slate-500 mb-4 leading-relaxed">
                Xuất danh sách toàn bộ tin trọ: giá thuê, cơ sở gần nhất, thông tin chủ trọ và trạng thái kiểm duyệt (OPEN, PENDING, REJECTED, FULFILLED).
              </p>
            </div>

            <button
              onClick={handleExportHousing}
              disabled={isExporting}
              className="inline-flex items-center justify-center gap-2 px-4 py-2 bg-teal-700 text-white rounded-lg text-xs font-semibold hover:bg-teal-800 transition disabled:opacity-50"
            >
              <Download className="w-4 h-4 stroke-[1.5]" />
              <span>{isExporting ? "Đang xuất..." : "Tải CSV"}</span>
            </button>
          </div>

          <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-subtle flex flex-col justify-between">
            <div>
              <div className="flex items-center gap-2 mb-2">
                <BookOpen className="w-4 h-4 text-slate-700 stroke-[1.5]" />
                <h2 className="text-sm font-bold text-slate-900">
                  Chợ sách
                </h2>
              </div>
              <p className="text-xs text-slate-500 mb-4 leading-relaxed">
                Xuất danh sách bài đăng sách: tên sách, môn học, giá bán/trao đổi, tình trạng sách và trạng thái giao dịch (AVAILABLE, SOLD).
              </p>
            </div>

            <button
              onClick={handleExportBooks}
              disabled={isExporting}
              className="inline-flex items-center justify-center gap-2 px-4 py-2 bg-teal-700 text-white rounded-lg text-xs font-semibold hover:bg-teal-800 transition disabled:opacity-50"
            >
              <Download className="w-4 h-4 stroke-[1.5]" />
              <span>{isExporting ? "Đang xuất..." : "Tải CSV"}</span>
            </button>
          </div>
        </div>
      )}
    </AdminLayout>
  );
}
