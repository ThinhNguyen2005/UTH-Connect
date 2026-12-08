"use client";

import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import {
  AlertCircle,
  CheckCircle2,
  Download,
  RefreshCw,
  Search,
  Wrench,
} from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { normalizeEventCampus } from "@/utils/eventAdmin";
import {
  INCIDENT_SELECT_COLUMNS,
  INCIDENT_SEVERITY_ORDER,
  buildIncidentsCsv,
  describeIncidentAdminError,
  filterAndSortIncidents,
  getIncidentCategoryLabel,
  getIncidentSeverityMeta,
  getIncidentStatusMeta,
  getQuickIncidentAction,
  isSafeIncidentImagePath,
  matchesStatusGroup,
  type IncidentRecord,
  type IncidentSeverity,
  type IncidentStatusGroup,
} from "@/utils/incidentAdmin";

const STATUS_TABS: { value: IncidentStatusGroup; label: string }[] = [
  { value: "ALL", label: "Tất cả" },
  { value: "OPEN", label: "Cần xử lý" },
  { value: "SUBMITTED", label: "Mới gửi" },
  { value: "PROCESSING", label: "Đang xử lý" },
  { value: "RESOLVED", label: "Đã khắc phục" },
  { value: "CLOSED_OTHER", label: "Từ chối / Khác" },
];

const STATIC_CAMPUSES = [
  { value: "ALL", label: "Tất cả cơ sở" },
  { value: "CS1", label: "CS1" },
  { value: "CS2", label: "CS2" },
  { value: "CS3", label: "CS3" },
] as const;

function resolveIncidentThumbUrl(paths: string[] | null | undefined): string | null {
  if (!Array.isArray(paths)) return null;
  const firstValid = paths.find((p) => isSafeIncidentImagePath(p));
  if (!firstValid) return null;
  return (
    supabaseBrowserClient.storage.from("media_uploads").getPublicUrl(firstValid)
      .data.publicUrl || null
  );
}

function IncidentThumbnail({ paths }: { paths: string[] }) {
  const [failed, setFailed] = useState(false);
  const src = resolveIncidentThumbUrl(paths);
  const extraCount = Math.max(0, (paths?.length || 0) - 1);

  return (
    <div className="relative w-12 h-12 rounded-lg bg-[#F1F5F9] overflow-hidden shrink-0 flex items-center justify-center">
      {src && !failed ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={src}
          alt=""
          onError={() => setFailed(true)}
          className="w-full h-full object-cover"
        />
      ) : (
        <Wrench className="w-4 h-4 text-slate-400 stroke-[1.5]" aria-hidden="true" />
      )}
      {extraCount > 0 && src && !failed && (
        <span className="absolute bottom-0.5 right-0.5 px-1 py-0.5 rounded bg-slate-900/80 text-white text-[9px] font-semibold tabular-nums leading-none">
          +{extraCount}
        </span>
      )}
    </div>
  );
}

function formatShortDateTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleString("vi-VN", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function IncidentsContent() {
  const [items, setItems] = useState<IncidentRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [notice, setNotice] = useState<{
    kind: "success" | "error";
    text: string;
  } | null>(null);

  const [severityFilter, setSeverityFilter] = useState<"ALL" | IncidentSeverity>("ALL");
  const [statusGroup, setStatusGroup] = useState<IncidentStatusGroup>("ALL");
  const [campusFilter, setCampusFilter] = useState("ALL");
  const [search, setSearch] = useState("");
  const running = useRef(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const { data, error: loadError } = await supabaseBrowserClient
        .from("incident_reports")
        .select(INCIDENT_SELECT_COLUMNS)
        .order("created_at", { ascending: false })
        .limit(200);
      if (loadError) throw loadError;
      setItems((data || []) as IncidentRecord[]);
    } catch {
      setNotice({
        kind: "error",
        text: "Không tải được báo cáo sự cố. Vui lòng thử làm mới.",
      });
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const extraCampuses = useMemo(
    () =>
      Array.from(
        new Set(
          items
            .map((i) => (i.campus ?? "").trim())
            .filter((value) => value.length > 0 && !normalizeEventCampus(value))
        )
      ).sort(),
    [items]
  );

  const severityCounts = useMemo(() => {
    const counts: Record<IncidentSeverity, number> = {
      CRITICAL: 0,
      HIGH: 0,
      MEDIUM: 0,
      LOW: 0,
    };
    for (const item of items) {
      if (item.severity in counts) {
        counts[item.severity as IncidentSeverity] += 1;
      }
    }
    return counts;
  }, [items]);

  const statusCounts = useMemo(() => {
    const counts: Record<IncidentStatusGroup, number> = {
      ALL: items.length,
      OPEN: 0,
      SUBMITTED: 0,
      PROCESSING: 0,
      RESOLVED: 0,
      CLOSED_OTHER: 0,
    };
    for (const item of items) {
      if (matchesStatusGroup(item.status, "OPEN")) counts.OPEN += 1;
      if (matchesStatusGroup(item.status, "SUBMITTED")) counts.SUBMITTED += 1;
      if (matchesStatusGroup(item.status, "PROCESSING")) counts.PROCESSING += 1;
      if (matchesStatusGroup(item.status, "RESOLVED")) counts.RESOLVED += 1;
      if (matchesStatusGroup(item.status, "CLOSED_OTHER")) counts.CLOSED_OTHER += 1;
    }
    return counts;
  }, [items]);

  const filtered = useMemo(
    () =>
      filterAndSortIncidents(items, {
        severity: severityFilter,
        statusGroup,
        campus: campusFilter,
        search,
      }),
    [items, severityFilter, statusGroup, campusFilter, search]
  );

  async function handleQuickProgress(item: IncidentRecord) {
    const action = getQuickIncidentAction(item.status);
    if (!action || running.current) return;
    running.current = true;
    setBusyId(item.id);
    setNotice(null);
    try {
      const { error } = await supabaseBrowserClient.rpc(
        "transition_incident_report",
        {
          p_incident_id: item.id,
          p_expected_version: item.row_version,
          p_target_status: action.targetStatus,
          p_note: null,
          p_duplicate_of_id: null,
        }
      );
      if (error) {
        if (error.message.includes("INCIDENT_CONFLICT")) {
          await load();
        }
        setNotice({ kind: "error", text: describeIncidentAdminError(error) });
        return;
      }
      setItems((prev) =>
        prev.map((entry) =>
          entry.id === item.id
            ? {
                ...entry,
                status: action.targetStatus,
                row_version: entry.row_version + 1,
              }
            : entry
        )
      );
      setNotice({
        kind: "success",
        text: `Đã chuyển phiếu ${item.code} sang "${getIncidentStatusMeta(action.targetStatus).label}".`,
      });
    } catch {
      setNotice({
        kind: "error",
        text: "Không thể kết nối máy chủ. Vui lòng thử lại.",
      });
    } finally {
      running.current = false;
      setBusyId(null);
    }
  }

  function exportCsv() {
    if (!filtered.length) return;
    const content = buildIncidentsCsv(filtered);
    const url = URL.createObjectURL(
      new Blob([content], { type: "text/csv;charset=utf-8" })
    );
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = "bao-cao-su-co.csv";
    anchor.click();
    URL.revokeObjectURL(url);
  }

  return (
    <div className="space-y-5">
      {/* Header */}
      <header className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight">
            Báo cáo sự cố
          </h1>
          <p className="mt-0.5 text-xs text-slate-500">
            Phân loại mức độ ưu tiên, xem nhanh ảnh hiện trạng và tiếp nhận xử lý cơ sở vật chất.
          </p>
        </div>

        <div className="flex items-center gap-2 self-start sm:self-auto">
          <button
            type="button"
            onClick={() => void load()}
            disabled={loading}
            aria-label="Làm mới danh sách"
            title="Làm mới danh sách"
            className="inline-flex items-center gap-1.5 rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 text-xs font-semibold text-slate-700 shadow-subtle transition active:scale-[0.98] disabled:opacity-50"
          >
            <RefreshCw
              className={`w-3.5 h-3.5 stroke-[1.5] ${loading ? "animate-spin" : ""}`}
              aria-hidden="true"
            />
            <span>Làm mới</span>
          </button>

          <button
            type="button"
            onClick={exportCsv}
            disabled={!filtered.length}
            className="inline-flex items-center gap-1.5 rounded-lg bg-slate-900 hover:bg-slate-800 px-3.5 py-2 text-xs font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
          >
            <Download className="w-3.5 h-3.5 stroke-[1.5]" aria-hidden="true" />
            <span>Xuất CSV</span>
          </button>
        </div>
      </header>

      {/* Notice Banner */}
      {notice && (
        <div
          role={notice.kind === "error" ? "alert" : "status"}
          className={`rounded-xl p-3.5 flex items-start gap-2.5 text-xs ${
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
          <span className="leading-relaxed flex-1">{notice.text}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="text-[11px] font-semibold opacity-75 hover:opacity-100"
          >
            Đóng
          </button>
        </div>
      )}

      {/* 1-Click Classification & Filter Bar */}
      <section
        aria-label="Phân loại và lọc báo cáo sự cố"
        className="bg-white rounded-xl p-4 shadow-subtle space-y-3"
      >
        {/* Row 1: Severity Classification */}
        <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Phân loại mức độ sự cố">
          <span className="text-[11px] font-semibold text-slate-400 uppercase tracking-wider mr-1">
            Mức độ:
          </span>
          <button
            type="button"
            aria-pressed={severityFilter === "ALL"}
            onClick={() => setSeverityFilter("ALL")}
            className={`px-3 py-1.5 rounded-lg text-xs font-semibold tabular-nums transition active:scale-[0.98] ${
              severityFilter === "ALL"
                ? "bg-slate-900 text-white"
                : "bg-[#F1F5F9] text-slate-600 hover:bg-[#E2E8F0]"
            }`}
          >
            Tất cả ({items.length})
          </button>

          {INCIDENT_SEVERITY_ORDER.map((sev) => {
            const meta = getIncidentSeverityMeta(sev);
            const active = severityFilter === sev;
            const count = severityCounts[sev];
            return (
              <button
                key={sev}
                type="button"
                aria-pressed={active}
                onClick={() => setSeverityFilter(active ? "ALL" : sev)}
                className={`px-3 py-1.5 rounded-lg text-xs font-semibold tabular-nums transition active:scale-[0.98] ${
                  active
                    ? "bg-slate-900 text-white"
                    : `${meta.badgeClass} hover:opacity-90`
                }`}
              >
                {meta.label} ({count})
              </button>
            );
          })}
        </div>

        {/* Row 2: Status Group + Campus + Search */}
        <div className="flex flex-col lg:flex-row lg:items-center gap-2.5">
          <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Lọc trạng thái xử lý">
            {STATUS_TABS.map((tab) => {
              const active = statusGroup === tab.value;
              return (
                <button
                  key={tab.value}
                  type="button"
                  aria-pressed={active}
                  onClick={() => setStatusGroup(tab.value)}
                  className={`px-2.5 py-1.5 rounded-lg text-xs font-medium tabular-nums transition active:scale-[0.98] ${
                    active
                      ? "bg-[#086F73] text-white"
                      : "bg-[#F8FAFC] text-slate-600 hover:bg-[#F1F5F9]"
                  }`}
                >
                  {tab.label} ({statusCounts[tab.value]})
                </button>
              );
            })}
          </div>

          <div className="flex flex-col sm:flex-row sm:items-center gap-2 lg:ml-auto">
            <div className="flex flex-wrap gap-1" role="group" aria-label="Lọc cơ sở">
              {STATIC_CAMPUSES.map((c) => (
                <button
                  key={c.value}
                  type="button"
                  aria-pressed={campusFilter === c.value}
                  onClick={() => setCampusFilter(c.value)}
                  className={`px-2.5 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
                    campusFilter === c.value
                      ? "bg-slate-900 text-white"
                      : "bg-[#F1F5F9] text-slate-600 hover:bg-[#E2E8F0]"
                  }`}
                >
                  {c.label}
                </button>
              ))}
              {extraCampuses.map((value) => (
                <button
                  key={value}
                  type="button"
                  aria-pressed={campusFilter === value}
                  onClick={() => setCampusFilter(value)}
                  className={`px-2.5 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
                    campusFilter === value
                      ? "bg-slate-900 text-white"
                      : "bg-[#F1F5F9] text-slate-600 hover:bg-[#E2E8F0]"
                  }`}
                >
                  {value}
                </button>
              ))}
            </div>

            <div className="relative w-full sm:w-64">
              <Search
                className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                aria-hidden="true"
              />
              <input
                type="text"
                aria-label="Tìm mã phiếu, phòng, hạng mục hoặc tiêu đề"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Tìm mã, phòng, hạng mục..."
                className="w-full pl-8 pr-3 py-1.5 bg-[#F1F5F9] rounded-lg text-xs text-slate-900 placeholder:text-slate-400 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
              />
            </div>
          </div>
        </div>
      </section>

      {/* Incident List */}
      {loading ? (
        <div
          role="status"
          className="bg-white rounded-xl p-12 text-center text-xs text-slate-400 shadow-subtle"
        >
          Đang tải danh sách sự cố…
        </div>
      ) : filtered.length === 0 ? (
        <div className="bg-white rounded-xl p-12 text-center shadow-subtle space-y-1.5">
          <Wrench
            className="w-8 h-8 text-slate-300 stroke-[1.5] mx-auto"
            aria-hidden="true"
          />
          <p className="text-sm font-semibold text-slate-800">
            Không có báo cáo sự cố phù hợp
          </p>
          <p className="text-xs text-slate-400">
            Thử chọn mức độ hoặc trạng thái khác trên thanh phân loại.
          </p>
        </div>
      ) : (
        <>
          {/* Mobile & Tablet Cards */}
          <div className="md:hidden space-y-3">
            {filtered.map((item) => {
              const sevMeta = getIncidentSeverityMeta(item.severity);
              const statusMeta = getIncidentStatusMeta(item.status);
              const quickAction = getQuickIncidentAction(item.status);
              const isBusy = busyId === item.id;

              return (
                <div
                  key={item.id}
                  className="bg-white rounded-xl p-4 shadow-subtle space-y-3"
                >
                  <div className="flex gap-3 min-w-0">
                    <Link
                      href={`/admin/incidents/${item.id}`}
                      aria-label={`Xem chi tiết ${item.code}`}
                    >
                      <IncidentThumbnail paths={item.image_paths} />
                    </Link>

                    <div className="min-w-0 flex-1 space-y-1">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span
                          className={`px-2 py-0.5 rounded text-[10px] font-semibold ${sevMeta.badgeClass}`}
                        >
                          {sevMeta.label}
                        </span>
                        <span
                          className={`px-2 py-0.5 rounded text-[10px] font-semibold ${statusMeta.badgeClass}`}
                        >
                          {statusMeta.label}
                        </span>
                        <span className="px-2 py-0.5 rounded bg-[#F1F5F9] text-slate-600 text-[10px] font-medium">
                          {getIncidentCategoryLabel(item.category)}
                        </span>
                      </div>

                      <Link
                        href={`/admin/incidents/${item.id}`}
                        className="block text-sm font-semibold text-slate-900 hover:text-[#086F73] break-words leading-snug transition"
                      >
                        {item.title}
                      </Link>

                      <div className="text-[11px] text-slate-500 tabular-nums">
                        {item.code} · {item.campus} · Phòng {item.room_code}
                      </div>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
                    <span className="text-[11px] text-slate-400 tabular-nums">
                      {formatShortDateTime(item.created_at)}
                    </span>

                    <div className="flex items-center gap-1.5">
                      {quickAction && (
                        <button
                          type="button"
                          disabled={isBusy}
                          onClick={() => void handleQuickProgress(item)}
                          className="rounded-lg bg-slate-900 hover:bg-slate-800 px-3 py-1.5 text-xs font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
                        >
                          {isBusy ? "Đang lưu…" : quickAction.label}
                        </button>
                      )}
                      <Link
                        href={`/admin/incidents/${item.id}`}
                        className="rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] px-3 py-1.5 text-xs font-semibold text-slate-800 transition active:scale-[0.98]"
                      >
                        {item.status === "IN_PROGRESS" ? "Khắc phục" : "Xem"}
                      </Link>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>

          {/* Desktop Data-Dense Table */}
          <div className="hidden md:block bg-white rounded-xl shadow-subtle overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="bg-[#F8FAFC] text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                  <tr>
                    <th className="py-3 px-4">Ảnh</th>
                    <th className="py-3 px-4">Mã &amp; Vị trí</th>
                    <th className="py-3 px-4">Sự cố &amp; Hạng mục</th>
                    <th className="py-3 px-4">Mức độ</th>
                    <th className="py-3 px-4">Trạng thái</th>
                    <th className="py-3 px-4 text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {filtered.map((item) => {
                    const sevMeta = getIncidentSeverityMeta(item.severity);
                    const statusMeta = getIncidentStatusMeta(item.status);
                    const quickAction = getQuickIncidentAction(item.status);
                    const isBusy = busyId === item.id;

                    return (
                      <tr
                        key={item.id}
                        className="odd:bg-white even:bg-[#F8FAFC]/60 hover:bg-[#F1F5F9]/70 transition align-middle"
                      >
                        <td className="py-3 px-4 w-16">
                          <Link
                            href={`/admin/incidents/${item.id}`}
                            aria-label={`Xem ảnh và chi tiết ${item.code}`}
                            className="inline-block"
                          >
                            <IncidentThumbnail paths={item.image_paths} />
                          </Link>
                        </td>

                        <td className="py-3 px-4 whitespace-nowrap tabular-nums">
                          <Link
                            href={`/admin/incidents/${item.id}`}
                            className="font-semibold text-slate-900 hover:text-[#086F73] transition"
                          >
                            {item.code}
                          </Link>
                          <div className="text-[11px] text-slate-500 mt-0.5">
                            {item.campus} · Phòng {item.room_code}
                          </div>
                        </td>

                        <td className="py-3 px-4 max-w-md">
                          <Link
                            href={`/admin/incidents/${item.id}`}
                            className="font-semibold text-slate-900 hover:text-[#086F73] line-clamp-1 transition"
                          >
                            {item.title}
                          </Link>
                          <div className="mt-1 flex flex-wrap items-center gap-2 text-[11px] text-slate-500">
                            <span className="px-1.5 py-0.5 rounded bg-[#F1F5F9] text-slate-700 font-medium">
                              {getIncidentCategoryLabel(item.category)}
                            </span>
                            {item.location_detail && (
                              <span className="truncate max-w-[180px]">
                                {item.location_detail}
                              </span>
                            )}
                            <span className="text-slate-400 tabular-nums">
                              {formatShortDateTime(item.created_at)}
                            </span>
                          </div>
                        </td>

                        <td className="py-3 px-4 whitespace-nowrap">
                          <span
                            className={`inline-block px-2 py-0.5 rounded text-[11px] font-semibold ${sevMeta.badgeClass}`}
                          >
                            {sevMeta.label}
                          </span>
                        </td>

                        <td className="py-3 px-4 whitespace-nowrap">
                          <span
                            className={`inline-block px-2 py-0.5 rounded text-[11px] font-semibold ${statusMeta.badgeClass}`}
                          >
                            {statusMeta.label}
                          </span>
                        </td>

                        <td className="py-3 px-4 whitespace-nowrap text-right">
                          <div className="inline-flex items-center justify-end gap-1.5">
                            {quickAction && (
                              <button
                                type="button"
                                disabled={isBusy}
                                onClick={() => void handleQuickProgress(item)}
                                className="rounded-lg bg-slate-900 hover:bg-slate-800 px-3 py-1.5 text-[11px] font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
                              >
                                {isBusy ? "Đang lưu…" : quickAction.label}
                              </button>
                            )}

                            <Link
                              href={`/admin/incidents/${item.id}`}
                              className={`rounded-lg px-3 py-1.5 text-[11px] font-semibold transition active:scale-[0.98] ${
                                item.status === "IN_PROGRESS"
                                  ? "bg-slate-900 hover:bg-slate-800 text-white"
                                  : "bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-800"
                              }`}
                            >
                              {item.status === "IN_PROGRESS"
                                ? "Khắc phục"
                                : "Xem"}
                            </Link>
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
    </div>
  );
}

export default function AdminIncidentsPage() {
  return (
    <AdminLayout>
      <IncidentsContent />
    </AdminLayout>
  );
}
