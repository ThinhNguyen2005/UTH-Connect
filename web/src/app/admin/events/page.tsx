"use client";

import React, { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useGetIdentity } from "@refinedev/core";
import { AdminLayout } from "@/components/layout/AdminLayout";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { normalizeRole } from "@/utils/roles";
import { EventCheckInQrModal } from "@/components/events/EventCheckInQrModal";
import { EventAttendanceModal } from "@/components/events/EventAttendanceModal";
import {
  EventEditorModal,
  type AdminEventLike,
} from "@/components/events/EventEditorModal";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import {
  buildAttendanceCsv,
  type AttendanceRecord,
  type AttendanceRegistration,
} from "@/utils/attendanceCsv";
import {
  describeEventAdminError,
  getEventStatusActions,
  isEventEditable,
  normalizeEventCampus,
} from "@/utils/eventAdmin";
import { fetchAllRows } from "@/utils/supabasePaged";
import {
  AlertCircle,
  Calendar,
  CheckCircle2,
  Download,
  ExternalLink,
  Pencil,
  Plus,
  QrCode,
  Search,
  Users,
} from "lucide-react";

type AdminEvent = AdminEventLike;

const STATUS_BADGE: Record<string, { label: string; className: string }> = {
  DRAFT: { label: "Bản nháp", className: "bg-slate-100 text-slate-600" },
  PUBLISHED: {
    label: "Đang mở",
    className: "bg-uth-navy-subtle text-uth-navy",
  },
  HAPPENING: {
    label: "Đang diễn ra",
    className: "bg-emerald-50 text-emerald-800",
  },
  COMPLETED: { label: "Đã kết thúc", className: "bg-slate-100 text-slate-500" },
  CANCELLED: { label: "Đã hủy", className: "bg-red-50 text-red-700" },
};

const STATUS_FILTERS = [
  { label: "Tất cả", value: "ALL" },
  { label: "Bản nháp", value: "DRAFT" },
  { label: "Đang mở", value: "PUBLISHED" },
  { label: "Đang diễn ra", value: "HAPPENING" },
  { label: "Đã kết thúc", value: "COMPLETED" },
  { label: "Đã hủy", value: "CANCELLED" },
];

const CAMPUS_FILTERS = [
  { label: "Tất cả cơ sở", value: "ALL" },
  { label: "Cơ sở 1", value: "CS1" },
  { label: "Cơ sở 2", value: "CS2" },
  { label: "Cơ sở 3", value: "CS3" },
];

const TONE_CLASS: Record<string, string> = {
  primary: "bg-uth-navy hover:bg-uth-navy-dark text-white",
  neutral: "bg-slate-900 hover:bg-slate-800 text-white",
  danger: "bg-red-50 hover:bg-red-100 text-red-700",
};

function formatDateTime(value: string): string {
  return new Date(value).toLocaleString("vi-VN", {
    timeZone: "Asia/Ho_Chi_Minh",
  });
}

export default function AdminEventsPage() {
  const { data: user, isLoading: identityLoading } = useGetIdentity<AppUserIdentity>();
  const role = normalizeRole(user?.role);
  const isOrganizerOnly = role === "organizer";
  const [events, setEvents] = useState<AdminEvent[]>([]);
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState<{
    kind: "success" | "error";
    text: string;
  } | null>(null);
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [campusFilter, setCampusFilter] = useState("ALL");
  const [search, setSearch] = useState("");
  const [editor, setEditor] = useState<
    { mode: "create" } | { mode: "edit"; event: AdminEvent } | null
  >(null);
  const [qrEvent, setQrEvent] = useState<{ id: string; title: string } | null>(
    null
  );
  const [rosterEvent, setRosterEvent] = useState<{
    id: string;
    title: string;
  } | null>(null);
  const [processingId, setProcessingId] = useState<string | null>(null);
  const [confirmCancelId, setConfirmCancelId] = useState<string | null>(null);

  const loadEvents = useCallback(async () => {
    if (identityLoading) return;
    if ((role !== "admin" && role !== "organizer") || (isOrganizerOnly && !user?.id)) {
      setEvents([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    const { data, error } = await fetchAllRows<AdminEvent>(
      async (from, to) => {
        let query = supabaseBrowserClient
          .from("events")
          .select("*");
        if (isOrganizerOnly && user?.id) {
          query = query.eq("organizer_id", user.id);
        }
        const { data, error } = await query
          .order("start_at", { ascending: false })
          .order("id", { ascending: true })
          .range(from, to);
        return { data, error };
      }
    );
    setLoading(false);

    if (error) {
      setNotice({
        kind: "error",
        text: "Không tải được danh sách sự kiện. Vui lòng thử lại.",
      });
      return;
    }
    setEvents(data);
  }, [identityLoading, isOrganizerOnly, role, user?.id]);

  useEffect(() => {
    loadEvents();
  }, [loadEvents]);

  const filteredEvents = useMemo(() => {
    const term = search.trim().toLowerCase();
    return events.filter((event) => {
      if (statusFilter !== "ALL" && event.status !== statusFilter) return false;
      if (
        campusFilter !== "ALL" &&
        normalizeEventCampus(event.campus) !== campusFilter
      ) {
        return false;
      }
      if (term && !event.title.toLowerCase().includes(term)) return false;
      return true;
    });
  }, [events, statusFilter, campusFilter, search]);

  const handleStatusChange = async (eventId: string, status: string) => {
    setProcessingId(eventId);
    setNotice(null);
    const { error } = await supabaseBrowserClient.rpc("set_event_status", {
      p_event_id: eventId,
      p_status: status,
    });
    setProcessingId(null);

    if (error) {
      setNotice({ kind: "error", text: describeEventAdminError(error) });
      return;
    }
    setNotice({ kind: "success", text: "Đã cập nhật trạng thái sự kiện." });
    await loadEvents();
  };

  const handleExport = async (event: AdminEvent) => {
    setProcessingId(event.id);
    setNotice(null);

    const [regResult, attResult] = await Promise.all([
      fetchAllRows<AttendanceRegistration>(async (from, to) => {
        const { data, error } = await supabaseBrowserClient
          .from("registrations")
          .select("user_id, student_id, display_name, email")
          .eq("event_id", event.id)
          .order("user_id", { ascending: true })
          .range(from, to);
        return { data, error };
      }),
      fetchAllRows<AttendanceRecord>(async (from, to) => {
        const { data, error } = await supabaseBrowserClient
          .from("attendance")
          .select("user_id, checked_in_at, checked_in_by")
          .eq("event_id", event.id)
          .order("user_id", { ascending: true })
          .range(from, to);
        return { data, error };
      }),
    ]);

    setProcessingId(null);
    if (regResult.error || attResult.error) {
      setNotice({
        kind: "error",
        text: "Không tải được dữ liệu điểm danh để xuất CSV.",
      });
      return;
    }

    const content = buildAttendanceCsv({
      eventTitle: event.title,
      exportedAt: new Date().toLocaleString("vi-VN", {
        timeZone: "Asia/Ho_Chi_Minh",
      }),
      registrations: regResult.data,
      attendance: attResult.data,
    });

    const blob = new Blob(["\uFEFF" + content], {
      type: "text/csv;charset=utf-8;",
    });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `attendance-${event.id}.csv`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  return (
    <AdminLayout allowEventOrganizer>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight">
            {isOrganizerOnly ? "Sự kiện của Ban tổ chức" : "Quản lý Sự kiện"}
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            {isOrganizerOnly
              ? "Tạo, sửa, xuất bản, mở QR và xuất CSV điểm danh cho các sự kiện bạn phụ trách"
              : "Tạo, sửa, xuất bản sự kiện và quản lý điểm danh QR toàn trường"}
          </p>
        </div>

        <button
          type="button"
          onClick={() => setEditor({ mode: "create" })}
          className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-slate-900 hover:bg-slate-800 text-white rounded-lg text-xs font-semibold transition active:scale-[0.98]"
        >
          <Plus className="w-3.5 h-3.5 stroke-[1.75]" />
          <span>Tạo sự kiện</span>
        </button>
      </div>

      {notice && (
        <div
          className={`mb-5 rounded-xl p-3.5 flex items-start gap-2.5 ${
            notice.kind === "success"
              ? "bg-emerald-50 text-emerald-900"
              : "bg-red-50 text-red-800"
          }`}
        >
          {notice.kind === "success" ? (
            <CheckCircle2 className="w-4 h-4 text-emerald-700 stroke-[1.75] shrink-0 mt-0.5" />
          ) : (
            <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0 mt-0.5" />
          )}
          <span className="text-xs leading-relaxed flex-1">{notice.text}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="text-[11px] font-semibold opacity-75 hover:opacity-100"
          >
            Đóng
          </button>
        </div>
      )}

      <div className="flex flex-col gap-3 mb-5">
        <div className="flex flex-wrap gap-1.5">
          {STATUS_FILTERS.map((filter) => (
            <button
              key={filter.value}
              type="button"
              onClick={() => setStatusFilter(filter.value)}
              className={`px-3 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
                statusFilter === filter.value
                  ? "bg-slate-900 text-white"
                  : "bg-white text-slate-600 hover:bg-slate-100 shadow-subtle"
              }`}
            >
              {filter.label}
            </button>
          ))}
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center gap-2">
          <div className="flex flex-wrap gap-1.5">
            {CAMPUS_FILTERS.map((filter) => (
              <button
                key={filter.value}
                type="button"
                onClick={() => setCampusFilter(filter.value)}
                className={`px-3 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
                  campusFilter === filter.value
                    ? "bg-uth-navy text-white"
                    : "bg-white text-slate-600 hover:bg-slate-100 shadow-subtle"
                }`}
              >
                {filter.label}
              </button>
            ))}
          </div>

          <div className="relative sm:ml-auto sm:w-64">
            <Search className="absolute left-2.5 top-2.5 h-3.5 w-3.5 text-slate-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Tìm theo tên sự kiện..."
              className="w-full rounded-lg bg-white shadow-subtle pl-8 pr-3 py-1.5 text-xs outline-none transition focus:ring-1 focus:ring-slate-900"
            />
          </div>
        </div>
      </div>

      {loading ? (
        <div className="py-12 text-center text-xs text-slate-400">
          Đang tải danh sách sự kiện...
        </div>
      ) : filteredEvents.length === 0 ? (
        <div className="py-12 bg-white rounded-xl shadow-subtle text-center">
          <Calendar className="w-8 h-8 text-slate-300 stroke-[1.5] mx-auto mb-2" />
          <div className="text-sm font-semibold text-slate-800">
            Không có sự kiện phù hợp
          </div>
          <p className="text-xs text-slate-400 mt-1">
            Thử đổi bộ lọc hoặc tạo sự kiện mới.
          </p>
        </div>
      ) : (
        <>
          <div className="lg:hidden space-y-3">
            {filteredEvents.map((event) => {
              const badge = STATUS_BADGE[event.status] || {
                label: event.status,
                className: "bg-slate-100 text-slate-600",
              };
              const statusActions = getEventStatusActions(event.status);
              const canEdit = isEventEditable(event.status);
              const canOpenQr =
                event.status === "PUBLISHED" ||
                event.status === "HAPPENING";
              const canExport = canOpenQr || event.status === "COMPLETED";
              const canViewRoster = event.status !== "DRAFT";
              const busy = processingId === event.id;
              const campusLabel =
                normalizeEventCampus(event.campus) || event.campus?.trim() || "CS1";

              return (
                <div
                  key={event.id}
                  className="bg-white rounded-xl p-4 shadow-subtle space-y-3"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span
                        className={`inline-block text-[10px] font-semibold px-2 py-0.5 rounded ${badge.className}`}
                      >
                        {badge.label}
                      </span>
                      <span className="inline-block text-[10px] font-semibold px-2 py-0.5 rounded bg-[#F1F5F9] text-slate-700">
                        {campusLabel}
                      </span>
                    </div>
                    <span className="text-[11px] font-medium text-slate-600 bg-[#F8FAFC] px-2 py-0.5 rounded tabular-nums">
                      {event.current_registered || 0}
                      {event.max_participants > 0
                        ? ` / ${event.max_participants}`
                        : " đăng ký"}
                    </span>
                  </div>

                  <div>
                    <Link
                      href={`/events/${event.id}`}
                      className="block text-sm font-bold text-slate-900 hover:text-uth-navy leading-snug break-words transition"
                    >
                      {event.title}
                    </Link>
                    <div className="mt-1 flex flex-wrap items-center justify-between gap-2">
                      <span className="text-[11px] text-slate-400">
                        {event.organizer_name || "Ban tổ chức"}
                      </span>
                      <Link
                        href={`/events/${event.id}`}
                        className="inline-flex items-center gap-1 text-[11px] font-medium text-uth-navy hover:underline"
                      >
                        <span>Xem chi tiết</span>
                        <ExternalLink className="w-3 h-3 stroke-[1.75]" />
                      </Link>
                    </div>
                  </div>

                  <div className="bg-[#F8FAFC] rounded-lg px-3 py-2 text-[11px] text-slate-600 tabular-nums space-y-0.5">
                    <div>Bắt đầu: {formatDateTime(event.start_at)}</div>
                    <div className="text-slate-400">
                      Kết thúc: {formatDateTime(event.end_at)}
                    </div>
                  </div>

                  {(canEdit || statusActions.length > 0 || canOpenQr || canExport || canViewRoster) && (
                    <div className="flex flex-wrap gap-1.5">
                      {canViewRoster && (
                        <button
                          type="button"
                          onClick={() =>
                            setRosterEvent({ id: event.id, title: event.title })
                          }
                          disabled={busy}
                          className="inline-flex items-center justify-center gap-1 px-2.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                        >
                          <Users className="w-3 h-3 stroke-[1.75]" />
                          <span>Danh sách</span>
                        </button>
                      )}
                      {canEdit && (
                        <button
                          type="button"
                          onClick={() => setEditor({ mode: "edit", event })}
                          disabled={busy}
                          className="inline-flex items-center justify-center gap-1 px-2.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                        >
                          <Pencil className="w-3 h-3 stroke-[1.75]" />
                          <span>Sửa</span>
                        </button>
                      )}

                      {statusActions.map((action) => (
                        <button
                          key={action.status}
                          type="button"
                          onClick={() => {
                            if (
                              action.tone === "danger" &&
                              confirmCancelId !== event.id
                            ) {
                              setConfirmCancelId(event.id);
                              return;
                            }
                            setConfirmCancelId(null);
                            handleStatusChange(event.id, action.status);
                          }}
                          disabled={busy}
                          className={`inline-flex items-center justify-center px-2.5 py-1.5 rounded-lg text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50 ${TONE_CLASS[action.tone]}`}
                        >
                          {action.tone === "danger" &&
                          confirmCancelId === event.id
                            ? "Xác nhận?"
                            : action.label}
                        </button>
                      ))}

                      {canOpenQr && (
                        <button
                          type="button"
                          onClick={() =>
                            setQrEvent({ id: event.id, title: event.title })
                          }
                          disabled={busy}
                          className="inline-flex items-center justify-center gap-1 px-2.5 py-1.5 rounded-lg bg-uth-navy hover:bg-uth-navy-dark text-white text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                        >
                          <QrCode className="w-3 h-3 stroke-[1.75]" />
                          <span>QR</span>
                        </button>
                      )}

                      {canExport && (
                        <button
                          type="button"
                          onClick={() => handleExport(event)}
                          disabled={busy}
                          className="inline-flex items-center justify-center gap-1 px-2.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                        >
                          <Download className="w-3 h-3 stroke-[1.75]" />
                          <span>CSV</span>
                        </button>
                      )}
                    </div>
                  )}
                </div>
              );
            })}
          </div>

          <div className="hidden lg:block bg-white rounded-xl shadow-subtle overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-xs">
              <thead className="bg-[#F8FAFC] text-left text-[10px] uppercase tracking-wider text-slate-400">
                <tr>
                  <th className="px-4 py-3 font-semibold">Sự kiện</th>
                  <th className="px-4 py-3 font-semibold">Cơ sở</th>
                  <th className="px-4 py-3 font-semibold">Thời gian</th>
                  <th className="px-4 py-3 font-semibold">Đăng ký</th>
                  <th className="px-4 py-3 font-semibold">Trạng thái</th>
                  <th className="px-4 py-3 font-semibold text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {filteredEvents.map((event) => {
                  const badge = STATUS_BADGE[event.status] || {
                    label: event.status,
                    className: "bg-slate-100 text-slate-600",
                  };
                  const statusActions = getEventStatusActions(event.status);
                  const canEdit = isEventEditable(event.status);
                  const canOpenQr =
                    event.status === "PUBLISHED" ||
                    event.status === "HAPPENING";
                  const canExport =
                    canOpenQr || event.status === "COMPLETED";
                  const canViewRoster = event.status !== "DRAFT";
                  const busy = processingId === event.id;

                  return (
                    <tr
                      key={event.id}
                      className="odd:bg-white even:bg-[#F8FAFC]/60 hover:bg-[#F1F5F9]/70 transition"
                    >
                      <td className="px-4 py-3 align-top">
                        <Link
                          href={`/events/${event.id}`}
                          className="font-semibold text-slate-900 hover:text-uth-navy transition line-clamp-2"
                        >
                          {event.title}
                        </Link>
                        <div className="text-[10px] text-slate-400 mt-0.5">
                          {event.organizer_name || "Ban tổ chức"}
                        </div>
                        <Link
                          href={`/events/${event.id}`}
                          className="mt-1 inline-flex items-center gap-1 text-[11px] font-medium text-uth-navy hover:underline"
                        >
                          <span>Xem chi tiết</span>
                          <ExternalLink className="w-3 h-3 stroke-[1.75]" />
                        </Link>
                      </td>
                      <td className="px-4 py-3 align-top text-slate-600 whitespace-nowrap">
                        {normalizeEventCampus(event.campus) ||
                          event.campus?.trim() ||
                          "CS1"}
                      </td>
                      <td className="px-4 py-3 align-top">
                        <div className="text-slate-700 tabular-nums">
                          {formatDateTime(event.start_at)}
                        </div>
                        <div className="text-[10px] text-slate-400 tabular-nums">
                          đến {formatDateTime(event.end_at)}
                        </div>
                      </td>
                      <td className="px-4 py-3 align-top text-slate-700 tabular-nums">
                        {event.current_registered || 0}
                        {event.max_participants > 0
                          ? ` / ${event.max_participants}`
                          : ""}
                      </td>
                      <td className="px-4 py-3 align-top">
                        <span
                          className={`inline-block text-[10px] font-semibold px-2 py-0.5 rounded ${badge.className}`}
                        >
                          {badge.label}
                        </span>
                      </td>
                      <td className="px-4 py-3 align-top">
                        <div className="ml-auto grid w-[500px] grid-cols-6 gap-1.5">
                          <div>
                            {canViewRoster && (
                              <button
                                type="button"
                                onClick={() =>
                                  setRosterEvent({ id: event.id, title: event.title })
                                }
                                disabled={busy}
                                className="inline-flex w-full items-center justify-center gap-1 px-1.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                              >
                                <Users className="w-3 h-3 stroke-[1.75]" />
                                <span>Danh sách</span>
                              </button>
                            )}
                          </div>
                          <div>
                            {canEdit && (
                              <button
                                type="button"
                                onClick={() =>
                                  setEditor({ mode: "edit", event })
                                }
                                disabled={busy}
                                className="inline-flex w-full items-center justify-center gap-1 px-1.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                              >
                                <Pencil className="w-3 h-3 stroke-[1.75]" />
                                <span>Sửa</span>
                              </button>
                            )}
                          </div>

                          {[0, 1].map((slot) => {
                            const action = statusActions[slot];
                            return (
                              <div key={slot}>
                                {action && (
                                  <button
                                    type="button"
                                    onClick={() => {
                                      if (
                                        action.tone === "danger" &&
                                        confirmCancelId !== event.id
                                      ) {
                                        setConfirmCancelId(event.id);
                                        return;
                                      }
                                      setConfirmCancelId(null);
                                      handleStatusChange(event.id, action.status);
                                    }}
                                    disabled={busy}
                                    className={`inline-flex w-full items-center justify-center px-1.5 py-1.5 rounded-lg text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50 ${TONE_CLASS[action.tone]}`}
                                  >
                                    {action.tone === "danger" &&
                                    confirmCancelId === event.id
                                      ? "Xác nhận?"
                                      : action.label}
                                  </button>
                                )}
                              </div>
                            );
                          })}

                          <div>
                            {canOpenQr && (
                              <button
                                type="button"
                                onClick={() =>
                                  setQrEvent({ id: event.id, title: event.title })
                                }
                                disabled={busy}
                                className="inline-flex w-full items-center justify-center gap-1 px-1.5 py-1.5 rounded-lg bg-uth-navy hover:bg-uth-navy-dark text-white text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                              >
                                <QrCode className="w-3 h-3 stroke-[1.75]" />
                                <span>QR</span>
                              </button>
                            )}
                          </div>

                          <div>
                            {canExport && (
                              <button
                                type="button"
                                onClick={() => handleExport(event)}
                                disabled={busy}
                                className="inline-flex w-full items-center justify-center gap-1 px-1.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                              >
                                <Download className="w-3 h-3 stroke-[1.75]" />
                                <span>CSV</span>
                              </button>
                            )}
                          </div>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
        </>
      )}

      {editor && (
        <EventEditorModal
          key={editor.mode === "edit" ? `edit-${editor.event.id}` : "create"}
          mode={editor.mode}
          event={editor.mode === "edit" ? editor.event : undefined}
          onSaved={loadEvents}
          onClose={() => setEditor(null)}
        />
      )}

      {rosterEvent && (
        <EventAttendanceModal
          event={rosterEvent}
          onClose={() => setRosterEvent(null)}
        />
      )}

      {qrEvent && (
        <EventCheckInQrModal
          event={qrEvent}
          onClose={() => setQrEvent(null)}
        />
      )}
    </AdminLayout>
  );
}
