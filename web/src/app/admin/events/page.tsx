"use client";

import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import { useGetIdentity } from "@refinedev/core";
import { AdminLayout } from "@/components/layout/AdminLayout";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { normalizeRole } from "@/utils/roles";
import { EventCheckInQrModal } from "@/components/events/EventCheckInQrModal";
import { EventAttendanceModal } from "@/components/events/EventAttendanceModal";
import {
  EventAdminRowActions,
  EventCancelConfirmModal,
} from "@/components/events/EventAdminRowActions";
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
import { downloadReportCsv } from "@/utils/downloadReportCsv";
import {
  countAdminEventsByStatus,
  describeEventAdminError,
  filterAdminEvents,
  normalizeEventCampus,
  upsertAdminEvent,
  type AdminEventStatus,
} from "@/utils/eventAdmin";
import { getSessionEpoch, isSessionEpochCurrent, subscribeSessionInvalidation } from "@/utils/sessionCacheCoordinator";
import { fetchAllRows } from "@/utils/supabasePaged";
import {
  AlertCircle,
  Calendar,
  CheckCircle2,
  ExternalLink,
  Plus,
  RefreshCw,
  Search,
  X,
} from "lucide-react";

type AdminEvent = AdminEventLike;
const ADMIN_EVENT_COLUMNS = "id,title,description,location,campus,start_at,end_at,registration_deadline,max_participants,current_registered,status,organizer_name,points,banner_url";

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

const STATUS_FILTERS: { label: string; value: "ALL" | AdminEventStatus }[] = [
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

function formatDateTime(value: string): string {
  return new Date(value).toLocaleString("vi-VN", {
    timeZone: "Asia/Ho_Chi_Minh",
  });
}

export default function AdminEventsPage() {
  const { data: user, isLoading: identityLoading } =
    useGetIdentity<AppUserIdentity>();
  const role = normalizeRole(user?.role);
  const isOrganizerOnly = role === "organizer";
  const [events, setEvents] = useState<AdminEvent[]>([]);
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState<{
    kind: "success" | "error";
    text: string;
  } | null>(null);
  const [statusFilter, setStatusFilter] = useState<"ALL" | AdminEventStatus>(
    "ALL"
  );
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
  const [cancelTarget, setCancelTarget] = useState<{
    id: string;
    title: string;
  } | null>(null);
  const [processingId, setProcessingId] = useState<string | null>(null);
  const listRequest = useRef(0);
  const mutationRunning = useRef(false);
  const pendingEventRefresh = useRef<string | null>(null);
  const identityRef = useRef({ id: user?.id, role });
  identityRef.current = { id: user?.id, role };

  const readEvent = useCallback(async (eventId: string, actorId: string, actorRole: string) => {
    let query = supabaseBrowserClient
      .from("events")
      .select(ADMIN_EVENT_COLUMNS)
      .eq("id", eventId);
    if (actorRole === "organizer") query = query.eq("organizer_id", actorId);
    return query.maybeSingle();
  }, []);

  const loadEvents = useCallback(async () => {
    if (identityLoading || mutationRunning.current) return;
    if (
      (role !== "admin" && role !== "organizer") ||
      (isOrganizerOnly && !user?.id)
    ) {
      setEvents([]);
      setLoading(false);
      return;
    }
    const requestId = ++listRequest.current;
    const actorId = user?.id;
    const actorRole = role;
    const sessionEpoch = getSessionEpoch();
    setLoading(true);
    const { data, error } = await fetchAllRows<AdminEvent>(async (from, to) => {
      let query = supabaseBrowserClient.from("events").select(ADMIN_EVENT_COLUMNS);
      if (isOrganizerOnly && user?.id) {
        query = query.eq("organizer_id", user.id);
      }
      const { data, error } = await query
        .order("start_at", { ascending: false })
        .order("id", { ascending: true })
        .range(from, to);
      return { data, error };
    });
    if (requestId !== listRequest.current) return;
    setLoading(false);
    if (!actorId || !isSessionEpochCurrent(sessionEpoch, actorId) || identityRef.current.id !== actorId || identityRef.current.role !== actorRole) return;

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
    void loadEvents();
  }, [loadEvents]);

  useEffect(() => subscribeSessionInvalidation(() => {
    listRequest.current += 1;
    setEvents([]);
    setLoading(false);
    setProcessingId(null);
  }), []);

  const statusCounts = useMemo(
    () => countAdminEventsByStatus(events, { campus: campusFilter, search }),
    [events, campusFilter, search]
  );

  const filteredEvents = useMemo(
    () =>
      filterAdminEvents(events, {
        status: statusFilter,
        campus: campusFilter,
        search,
      }),
    [events, statusFilter, campusFilter, search]
  );

  const hasActiveFilter =
    statusFilter !== "ALL" ||
    campusFilter !== "ALL" ||
    search.trim().length > 0;

  const resetFilters = () => {
    setStatusFilter("ALL");
    setCampusFilter("ALL");
    setSearch("");
  };

  const refreshEvent = async (eventId: string | null) => {
    if (!eventId) return;
    if (mutationRunning.current) {
      pendingEventRefresh.current = eventId;
      return;
    }
    const actorId = user?.id;
    const actorRole = role;
    if (!actorId || (actorRole !== "admin" && actorRole !== "organizer")) return;
    const sessionEpoch = getSessionEpoch();
    mutationRunning.current = true;
    listRequest.current += 1;
    setLoading(false);
    setProcessingId(eventId);
    try {
      const { data, error } = await readEvent(eventId, actorId, actorRole);
      if (!isSessionEpochCurrent(sessionEpoch, actorId) || identityRef.current.id !== actorId || identityRef.current.role !== actorRole) return;
      if (error || !data) {
        setNotice({ kind: "error", text: "Đã lưu sự kiện nhưng không tải lại được danh sách." });
        return;
      }
      setEvents((current) => upsertAdminEvent(current, data as AdminEvent));
    } catch {
      if (isSessionEpochCurrent(sessionEpoch, actorId) && identityRef.current.id === actorId && identityRef.current.role === actorRole) {
        setNotice({ kind: "error", text: "Đã lưu sự kiện nhưng không tải lại được danh sách." });
      }
    } finally {
      mutationRunning.current = false;
      setProcessingId(null);
      const pendingId = pendingEventRefresh.current;
      pendingEventRefresh.current = null;
      if (pendingId) void refreshEvent(pendingId);
    }
  };

  const handleStatusChange = async (
    eventId: string,
    status: AdminEventStatus
  ) => {
    if (mutationRunning.current) return false;
    const actorId = user?.id;
    const actorRole = role;
    const sessionEpoch = getSessionEpoch();
    if (!actorId || (actorRole !== "admin" && actorRole !== "organizer")) return false;
    mutationRunning.current = true;
    listRequest.current += 1;
    setLoading(false);
    setProcessingId(eventId);
    setNotice(null);
    try {
      const { error } = await supabaseBrowserClient.rpc("set_event_status", {
        p_event_id: eventId,
        p_status: status,
      });
      if (error) {
        setNotice({ kind: "error", text: describeEventAdminError(error) });
        return false;
      }
      if (!isSessionEpochCurrent(sessionEpoch, actorId) || identityRef.current.id !== actorId || identityRef.current.role !== actorRole) return true;
      setNotice({
        kind: "success",
        text:
          status === "CANCELLED"
            ? "Đã hủy sự kiện."
            : "Đã cập nhật trạng thái sự kiện.",
      });
      const { data: updatedEvent, error: refreshError } = await readEvent(eventId, actorId, actorRole);
      if (!isSessionEpochCurrent(sessionEpoch, actorId) || identityRef.current.id !== actorId || identityRef.current.role !== actorRole) return true;
      if (refreshError) {
        setNotice({ kind: "error", text: "Đã đổi trạng thái nhưng không tải lại được sự kiện." });
      } else if (updatedEvent) {
        setEvents((current) => upsertAdminEvent(current, updatedEvent as AdminEvent));
      } else {
        setNotice({ kind: "error", text: "Đã lưu sự kiện nhưng không tìm thấy để làm mới danh sách." });
      }
      return true;
    } catch {
      setNotice({ kind: "error", text: "Không thể cập nhật sự kiện. Vui lòng thử lại." });
      return false;
    } finally {
      mutationRunning.current = false;
      setProcessingId(null);
      const pendingId = pendingEventRefresh.current;
      pendingEventRefresh.current = null;
      if (pendingId) void refreshEvent(pendingId);
    }
  };

  const handleConfirmCancel = async () => {
    if (!cancelTarget) return;
    await handleStatusChange(cancelTarget.id, "CANCELLED");
    setCancelTarget(null);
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
          .eq("status", "REGISTERED")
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

    downloadReportCsv({ filename: `attendance-${event.id}.csv`, csv: content });
  };

  return (
    <AdminLayout allowEventOrganizer>
      <div className="space-y-5">
        <header className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h1 className="admin-heading">
              {isOrganizerOnly ? "Sự kiện của Ban tổ chức" : "Sự kiện"}
            </h1>
            <p className="mt-1 text-sm leading-6 text-slate-600">
              {isOrganizerOnly
                ? "Tạo, sửa, xuất bản, mở QR và xuất CSV điểm danh cho các sự kiện bạn phụ trách"
                : "Tạo, sửa, xuất bản sự kiện và quản lý điểm danh QR toàn trường"}
            </p>
          </div>

          <div className="flex items-center gap-2 self-start sm:self-auto">
            <button
              type="button"
              onClick={() => void loadEvents()}
              disabled={identityLoading || loading || editor !== null || processingId !== null}
              aria-label="Làm mới danh sách sự kiện"
              title="Làm mới danh sách sự kiện"
              className="inline-flex items-center gap-1.5 rounded-lg bg-white hover:bg-slate-100 px-3 py-2 text-xs font-semibold text-slate-700 shadow-subtle transition disabled:opacity-50"
            >
              <RefreshCw
                className={`w-3.5 h-3.5 stroke-[1.5] ${loading ? "animate-spin" : ""}`}
                aria-hidden="true"
              />
              <span>Làm mới</span>
            </button>

            <button
              type="button"
              onClick={() => setEditor({ mode: "create" })}
              disabled={identityLoading || loading || processingId !== null}
              aria-label="Tạo sự kiện"
              className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-slate-900 hover:bg-teal-800 text-white rounded-lg text-xs font-semibold transition"
            >
              <Plus className="w-3.5 h-3.5 stroke-[1.75]" aria-hidden="true" />
              <span>Tạo sự kiện</span>
            </button>
          </div>
        </header>

        {notice && (
          <div
            role={notice.kind === "error" ? "alert" : "status"}
            aria-live={notice.kind === "error" ? "assertive" : "polite"}
            className={`rounded-xl p-3.5 flex items-center gap-2.5 text-xs shadow-subtle ${
              notice.kind === "success"
                ? "bg-emerald-50 text-emerald-900"
                : "bg-red-50 text-red-800"
            }`}
          >
            {notice.kind === "success" ? (
              <CheckCircle2
                className="w-4 h-4 text-emerald-700 stroke-[1.75] shrink-0"
                aria-hidden="true"
              />
            ) : (
              <AlertCircle
                className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0"
                aria-hidden="true"
              />
            )}
            <span className="leading-relaxed flex-1">{notice.text}</span>
            <button
              type="button"
              onClick={() => setNotice(null)}
              className="px-2.5 py-1 rounded-lg text-xs font-semibold hover:bg-black/5 transition"
            >
              Đóng
            </button>
          </div>
        )}

        <section
          aria-label="Lọc và tìm kiếm sự kiện"
          className="bg-white rounded-xl border border-slate-200 p-4 shadow-subtle"
        >
          <div className="flex flex-col xl:flex-row xl:items-center justify-between gap-3">
            <div
              className="flex flex-wrap items-center gap-1.5"
              role="group"
              aria-label="Lọc theo trạng thái sự kiện"
            >
              {STATUS_FILTERS.map((filter) => {
                const active = statusFilter === filter.value;
                return (
                  <button
                    key={filter.value}
                    type="button"
                    aria-pressed={active}
                    onClick={() => setStatusFilter(filter.value)}
                    className={`px-2.5 py-1.5 rounded-lg text-xs font-medium tabular-nums whitespace-nowrap transition ${
                      active
                        ? "bg-teal-700 text-white"
                        : "bg-slate-100 text-slate-700 hover:bg-[#E2E8F0]"
                    }`}
                  >
                    {filter.label} ({statusCounts[filter.value]})
                  </button>
                );
              })}
            </div>

            <div className="flex flex-col sm:flex-row sm:items-center gap-2 shrink-0">
              <select
                aria-label="Lọc theo cơ sở tổ chức"
                value={campusFilter}
                onChange={(e) => setCampusFilter(e.target.value)}
                className="w-full sm:w-auto px-3 py-1.5 bg-slate-100 rounded-lg text-xs font-medium text-slate-700 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
              >
                {CAMPUS_FILTERS.map((filter) => (
                  <option key={filter.value} value={filter.value}>
                    {filter.label}
                  </option>
                ))}
              </select>

              <div className="relative w-full sm:w-60">
                <Search
                  className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                  aria-hidden="true"
                />
                <input
                  type="text"
                  aria-label="Tìm theo tên sự kiện"
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Tìm theo tên sự kiện..."
                  className="w-full pl-8 pr-3 py-1.5 bg-slate-100 rounded-lg text-xs text-slate-900 placeholder:text-slate-500 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
                />
              </div>

              {hasActiveFilter && (
                <button
                  type="button"
                  onClick={resetFilters}
                  className="inline-flex items-center justify-center gap-1 px-2.5 py-1.5 rounded-lg bg-slate-100 hover:bg-[#E2E8F0] text-xs font-semibold text-slate-700 whitespace-nowrap transition"
                >
                  <X className="w-3.5 h-3.5 stroke-[1.75]" aria-hidden="true" />
                  <span>Xóa bộ lọc</span>
                </button>
              )}
            </div>
          </div>
        </section>

        {loading ? (
          <div
            role="status"
            className="bg-white rounded-xl border border-slate-200 p-12 text-center text-xs text-slate-500 shadow-subtle"
          >
            Đang tải danh sách sự kiện...
          </div>
        ) : filteredEvents.length === 0 ? (
          <div className="bg-white rounded-xl border border-slate-200 p-12 shadow-subtle text-center space-y-2">
            <Calendar
              className="w-8 h-8 text-slate-300 stroke-[1.5] mx-auto"
              aria-hidden="true"
            />
            <div className="text-sm font-semibold text-slate-800">
              Không có sự kiện phù hợp
            </div>
            <p className="text-xs text-slate-500">
              {hasActiveFilter
                ? "Thử đổi bộ lọc hoặc xóa từ khóa tìm kiếm."
                : "Hãy tạo sự kiện mới để bắt đầu quản lý."}
            </p>
            {hasActiveFilter && (
              <div className="pt-1">
                <button
                  type="button"
                  onClick={resetFilters}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-slate-900 hover:bg-teal-800 text-xs font-semibold text-white transition"
                >
                  <X className="w-3.5 h-3.5 stroke-[1.75]" aria-hidden="true" />
                  <span>Xóa bộ lọc</span>
                </button>
              </div>
            )}
          </div>
        ) : (
          <>
            {/* Narrow-viewport responsive cards */}
            <div className="lg:hidden space-y-3">
              {filteredEvents.map((event) => {
                const badge = STATUS_BADGE[event.status] || {
                  label: event.status,
                  className: "bg-slate-100 text-slate-600",
                };
                const busy = processingId === event.id;
                const campusLabel =
                  normalizeEventCampus(event.campus) ||
                  event.campus?.trim() ||
                  "CS1";

                return (
                  <div
                    key={event.id}
                    className="bg-white rounded-xl border border-slate-200 p-4 shadow-subtle space-y-3"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span
                          className={`inline-block text-xs font-semibold px-2 py-0.5 rounded ${badge.className}`}
                        >
                          {badge.label}
                        </span>
                        <span className="inline-block text-xs font-medium px-2 py-0.5 rounded bg-slate-100 text-slate-700">
                          {campusLabel}
                        </span>
                      </div>
                      <span className="text-xs font-medium text-slate-600 bg-slate-50 px-2 py-0.5 rounded tabular-nums">
                        {event.current_registered || 0}
                        {event.max_participants > 0
                          ? ` / ${event.max_participants}`
                          : " đăng ký"}
                      </span>
                    </div>

                    <div>
                      <Link
                        href={`/events/${event.id}`}
                        className="block text-sm font-semibold text-slate-900 hover:text-uth-navy leading-snug break-words transition"
                      >
                        {event.title}
                      </Link>
                      <div className="mt-1 flex flex-wrap items-center justify-between gap-2">
                        <span className="text-xs text-slate-500">
                          {event.organizer_name || "Ban tổ chức"}
                        </span>
                        <Link
                          href={`/events/${event.id}`}
                          className="inline-flex items-center gap-1 text-xs font-medium text-uth-navy hover:underline"
                        >
                          <span>Xem chi tiết</span>
                          <ExternalLink
                            className="w-3 h-3 stroke-[1.75]"
                            aria-hidden="true"
                          />
                        </Link>
                      </div>
                    </div>

                    <div className="bg-slate-50 rounded-lg px-3 py-2 text-xs text-slate-600 tabular-nums space-y-0.5">
                      <div>Bắt đầu: {formatDateTime(event.start_at)}</div>
                      <div className="text-slate-400">
                        Kết thúc: {formatDateTime(event.end_at)}
                      </div>
                    </div>

                    <div className="flex justify-end pt-0.5">
                      <EventAdminRowActions
                        event={event}
                        busy={identityLoading || loading || busy}
                        onStatusChange={(id, status) => {
                          void handleStatusChange(id, status);
                        }}
                        onRequestCancel={() =>
                          setCancelTarget({ id: event.id, title: event.title })
                        }
                        onOpenRoster={() =>
                          setRosterEvent({ id: event.id, title: event.title })
                        }
                        onOpenEdit={() => setEditor({ mode: "edit", event })}
                        onOpenQr={() =>
                          setQrEvent({ id: event.id, title: event.title })
                        }
                        onExportCsv={() => {
                          void handleExport(event);
                        }}
                      />
                    </div>
                  </div>
                );
              })}
            </div>

            {/* Desktop Data-Dense Table */}
            <div className="hidden lg:block bg-white rounded-xl border border-slate-200 shadow-subtle overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="bg-slate-50 text-xs font-semibold text-slate-500">
                    <tr>
                      <th scope="col" className="py-3 px-4">
                        Sự kiện
                      </th>
                      <th scope="col" className="py-3 px-4">
                        Cơ sở
                      </th>
                      <th scope="col" className="py-3 px-4">
                        Thời gian
                      </th>
                      <th scope="col" className="py-3 px-4">
                        Đăng ký
                      </th>
                      <th scope="col" className="py-3 px-4">
                        Trạng thái
                      </th>
                      <th scope="col" className="py-3 px-4 text-right">
                        Thao tác
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    {filteredEvents.map((event) => {
                      const badge = STATUS_BADGE[event.status] || {
                        label: event.status,
                        className: "bg-slate-100 text-slate-600",
                      };
                      const busy = processingId === event.id;

                      return (
                        <tr
                          key={event.id}
                          className="odd:bg-white even:bg-slate-50/60 hover:bg-slate-100/70 transition align-middle"
                        >
                          <td className="py-3 px-4 min-w-[240px] max-w-md">
                            <Link
                              href={`/events/${event.id}`}
                              className="font-semibold text-slate-900 hover:text-uth-navy transition line-clamp-2"
                            >
                              {event.title}
                            </Link>
                            <div className="mt-1 flex flex-wrap items-center gap-2 text-xs">
                              <span className="text-slate-500">
                                {event.organizer_name || "Ban tổ chức"}
                              </span>
                              <Link
                                href={`/events/${event.id}`}
                                className="inline-flex items-center gap-1 font-medium text-uth-navy hover:underline"
                              >
                                <span>Xem chi tiết</span>
                                <ExternalLink
                                  className="w-3 h-3 stroke-[1.75]"
                                  aria-hidden="true"
                                />
                              </Link>
                            </div>
                          </td>

                          <td className="py-3 px-4 text-slate-700 whitespace-nowrap font-medium">
                            {normalizeEventCampus(event.campus) ||
                              event.campus?.trim() ||
                              "CS1"}
                          </td>

                          <td className="py-3 px-4 whitespace-nowrap tabular-nums">
                            <div className="text-slate-700">
                              {formatDateTime(event.start_at)}
                            </div>
                            <div className="text-xs text-slate-400">
                              đến {formatDateTime(event.end_at)}
                            </div>
                          </td>

                          <td className="py-3 px-4 text-slate-700 font-medium whitespace-nowrap tabular-nums">
                            {event.current_registered || 0}
                            {event.max_participants > 0
                              ? ` / ${event.max_participants}`
                              : ""}
                          </td>

                          <td className="py-3 px-4 whitespace-nowrap">
                            <span
                              className={`inline-block px-2 py-0.5 rounded text-xs font-semibold ${badge.className}`}
                            >
                              {badge.label}
                            </span>
                          </td>

                          <td className="py-3 px-4 whitespace-nowrap text-right">
                            <EventAdminRowActions
                              event={event}
                              busy={identityLoading || loading || busy}
                              onStatusChange={(id, status) => {
                                void handleStatusChange(id, status);
                              }}
                              onRequestCancel={() =>
                                setCancelTarget({
                                  id: event.id,
                                  title: event.title,
                                })
                              }
                              onOpenRoster={() =>
                                setRosterEvent({
                                  id: event.id,
                                  title: event.title,
                                })
                              }
                              onOpenEdit={() =>
                                setEditor({ mode: "edit", event })
                              }
                              onOpenQr={() =>
                                setQrEvent({ id: event.id, title: event.title })
                              }
                              onExportCsv={() => {
                                void handleExport(event);
                              }}
                            />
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
      </div>

      {editor && (
        <EventEditorModal
          key={editor.mode === "edit" ? `edit-${editor.event.id}` : "create"}
          mode={editor.mode}
          event={editor.mode === "edit" ? editor.event : undefined}
          onSaved={refreshEvent}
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

      {cancelTarget && (
        <EventCancelConfirmModal
          event={cancelTarget}
          busy={processingId === cancelTarget.id}
          onConfirm={() => {
            void handleConfirmCancel();
          }}
          onClose={() => setCancelTarget(null)}
        />
      )}
    </AdminLayout>
  );
}
