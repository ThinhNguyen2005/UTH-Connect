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
  X,
} from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { normalizeEventCampus } from "@/utils/eventAdmin";
import { fetchAllRows } from "@/utils/supabasePaged";
import { acceptSelectedIncidents, paginateIncidents } from "@/utils/incidentListActions";
import {
  INCIDENT_SELECT_COLUMNS,
  INCIDENT_SEVERITY_ORDER,
  buildIncidentsCsv,
  describeIncidentAdminError,
  filterAndSortIncidents,
  formatIncidentDateTime,
  getIncidentCategoryLabel,
  getIncidentSeverityMeta,
  getIncidentStatusMeta,
  getQuickIncidentAction,
  isIncidentConflictError,
  matchesStatusGroup,
  resolveIncidentImageUrls,
  resolveIncidentListViewState,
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

function IncidentThumbnail({ paths }: { paths: string[] }) {
  const [failedSrc, setFailedSrc] = useState<string | null>(null);
  const urls = useMemo(
    () => resolveIncidentImageUrls(supabaseBrowserClient.storage, paths),
    [paths]
  );
  const src = urls[0] ?? null;
  const extraCount = Math.max(0, urls.length - 1);
  const failed = Boolean(src && failedSrc === src);

  return (
    <div className="relative w-12 h-12 rounded-lg bg-[#F1F5F9] overflow-hidden shrink-0 flex items-center justify-center">
      {src && !failed ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img
          key={src}
          src={src}
          alt=""
          onError={() => setFailedSrc(src)}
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
  const [page, setPage] = useState(1);
  const [selected, setSelected] = useState<string[]>([]);
  const [hasLoadedOnce, setHasLoadedOnce] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const running = useRef(false);
  const loadSeq = useRef(0);

  const load = useCallback(async () => {
    const seq = ++loadSeq.current;
    setLoading(true);
    try {
      const { data, error: fetchError } = await fetchAllRows<IncidentRecord>(
        async (from, to) => {
          const { data: rows, error } = await supabaseBrowserClient
            .from("incident_reports")
            .select(INCIDENT_SELECT_COLUMNS)
            .order("created_at", { ascending: false })
            .order("id", { ascending: true })
            .range(from, to);
          return { data: (rows as IncidentRecord[] | null) ?? null, error };
        }
      );
      if (seq !== loadSeq.current) return;
      if (fetchError) throw fetchError;
      setItems(data);
      setLoadError(null);
      setHasLoadedOnce(true);
    } catch {
      if (seq !== loadSeq.current) return;
      setLoadError("Không tải được báo cáo sự cố. Vui lòng thử lại.");
    } finally {
      if (seq === loadSeq.current) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    void load();
    return () => {
      loadSeq.current += 1;
    };
  }, [load]);

  const hasActiveFilter =
    severityFilter !== "ALL" ||
    statusGroup !== "ALL" ||
    campusFilter !== "ALL" ||
    search.trim().length > 0;

  function resetFilters() {
    setSeverityFilter("ALL");
    setStatusGroup("ALL");
    setCampusFilter("ALL");
    setSearch("");
  }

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

  // Faceted severity counts respect active status/campus/search filters.
  const severityScopeItems = useMemo(
    () =>
      filterAndSortIncidents(items, {
        severity: "ALL",
        statusGroup,
        campus: campusFilter,
        search,
      }),
    [items, statusGroup, campusFilter, search]
  );

  const severityCounts = useMemo(() => {
    const counts: Record<IncidentSeverity, number> = {
      CRITICAL: 0,
      HIGH: 0,
      MEDIUM: 0,
      LOW: 0,
    };
    for (const item of severityScopeItems) {
      if (item.severity in counts) {
        counts[item.severity as IncidentSeverity] += 1;
      }
    }
    return counts;
  }, [severityScopeItems]);

  // Faceted status counts respect active severity/campus/search filters.
  const statusScopeItems = useMemo(
    () =>
      filterAndSortIncidents(items, {
        severity: severityFilter,
        statusGroup: "ALL",
        campus: campusFilter,
        search,
      }),
    [items, severityFilter, campusFilter, search]
  );

  const statusCounts = useMemo(() => {
    const counts: Record<IncidentStatusGroup, number> = {
      ALL: statusScopeItems.length,
      OPEN: 0,
      SUBMITTED: 0,
      PROCESSING: 0,
      RESOLVED: 0,
      CLOSED_OTHER: 0,
    };
    for (const item of statusScopeItems) {
      if (matchesStatusGroup(item.status, "OPEN")) counts.OPEN += 1;
      if (matchesStatusGroup(item.status, "SUBMITTED")) counts.SUBMITTED += 1;
      if (matchesStatusGroup(item.status, "PROCESSING")) counts.PROCESSING += 1;
      if (matchesStatusGroup(item.status, "RESOLVED")) counts.RESOLVED += 1;
      if (matchesStatusGroup(item.status, "CLOSED_OTHER")) counts.CLOSED_OTHER += 1;
    }
    return counts;
  }, [statusScopeItems]);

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

  const pageSize = 20;
  const { pageCount, currentPage, items: pageItems } = paginateIncidents(filtered, page, pageSize);
  const selectable = pageItems.filter((item) => item.status === "SUBMITTED");
  useEffect(() => { setPage(1); setSelected([]); }, [severityFilter, statusGroup, campusFilter, search]);

  async function handleBulkAccept() {
    if (running.current || loading) return;
    const targets = items.filter((item) => selected.includes(item.id) && item.status === "SUBMITTED");
    if (!targets.length || !window.confirm(`Tiếp nhận ${targets.length} phiếu đã chọn?`)) return;
    running.current = true;
    setBusyId("bulk");
    setNotice(null);
    const result = await acceptSelectedIncidents(targets, selected, (item) =>
        supabaseBrowserClient.rpc("transition_incident_report", {
          p_incident_id: item.id, p_expected_version: item.row_version,
          p_target_status: "ACKNOWLEDGED", p_note: null, p_duplicate_of_id: null,
        })
    );
    setSelected([]);
    await load();
    setNotice({ kind: result.failed.length ? "error" : "success", text: `Đã tiếp nhận ${result.succeeded}/${targets.length} phiếu.${result.failed.length ? ` Chưa tiếp nhận: ${result.failed.join(", ")}. Hãy kiểm tra và thử lại.` : ""}` });
    running.current = false;
    setBusyId(null);
  }

  async function handleQuickProgress(item: IncidentRecord) {
    const action = getQuickIncidentAction(item.status);
    if (!action || running.current || loading) return;
    running.current = true;
    loadSeq.current += 1;
    setLoading(false);
    setBusyId(item.id);
    setNotice(null);
    try {
      const { data: nextVersion, error } = await supabaseBrowserClient.rpc(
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
        if (isIncidentConflictError(error)) {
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
                row_version:
                  typeof nextVersion === "number"
                    ? nextVersion
                    : entry.row_version + 1,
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
      new Blob([content], { type: "text/csv;charset=utf-8;" })
    );
    const anchor = document.createElement("a");
    try {
      anchor.href = url;
      anchor.download = "bao-cao-su-co.csv";
      document.body.appendChild(anchor);
      anchor.click();
    } finally {
      anchor.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    }
  }

  const viewState = resolveIncidentListViewState({
    loading,
    hasLoadedOnce,
    totalCount: items.length,
    filteredCount: filtered.length,
    loadError,
  });

  return (
    <div
      className={
        notice
          ? "space-y-5 pb-[calc(6rem+env(safe-area-inset-bottom))] md:pb-0"
          : "space-y-5"
      }
    >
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
            disabled={loading || busyId !== null}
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

      {/* Action Feedback Notice (single live region, stays visible on mobile scroll) */}
      {notice && (
        <div
          role={notice.kind === "error" ? "alert" : "status"}
          aria-live={notice.kind === "error" ? "assertive" : "polite"}
          className={`fixed bottom-[calc(1rem+env(safe-area-inset-bottom))] inset-x-4 md:sticky md:top-[4.25rem] md:bottom-auto md:inset-x-auto z-20 rounded-xl p-3.5 flex items-center gap-2.5 text-xs shadow-ambient md:shadow-subtle ${
            notice.kind === "success"
              ? "bg-emerald-50 text-emerald-900"
              : "bg-red-50 text-red-800"
          }`}
        >
          {notice.kind === "success" ? (
            <CheckCircle2 className="w-4 h-4 text-emerald-700 stroke-[1.75] shrink-0" aria-hidden="true" />
          ) : (
            <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0" aria-hidden="true" />
          )}
          <span className="leading-relaxed flex-1">{notice.text}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="px-2.5 py-1.5 rounded-lg text-[11px] font-semibold hover:bg-black/5 transition"
          >
            Đóng
          </button>
        </div>
      )}

      {/* Refresh Error Banner (keeps cached rows visible + offers Retry) */}
      {loadError && items.length > 0 && (
        <div
          role="alert"
          className="rounded-xl p-3.5 bg-red-50 text-red-800 shadow-subtle flex flex-wrap items-center gap-2.5 text-xs"
        >
          <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0" aria-hidden="true" />
          <span className="leading-relaxed flex-1">{loadError}</span>
          <button
            type="button"
            onClick={() => void load()}
            disabled={loading || busyId !== null}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-red-700 hover:bg-red-800 text-white text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 stroke-[1.5] ${loading ? "animate-spin" : ""}`} aria-hidden="true" />
            <span>Thử lại</span>
          </button>
        </div>
      )}

      {/* 1-Click Classification & Filter Bar */}
      <section
        aria-label="Phân loại và lọc báo cáo sự cố"
        className="bg-white rounded-xl p-4 shadow-subtle space-y-3"
      >
        <div className="flex flex-col md:flex-row gap-2.5">
          <div className="relative flex-1">
            <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" aria-hidden="true" />
            <input type="text" aria-label="Tìm mã phiếu, phòng, hạng mục hoặc tiêu đề" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Tìm mã, phòng, hạng mục..." className="w-full pl-8 pr-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-900" />
          </div>
          <select aria-label="Lọc mức độ sự cố" value={severityFilter} onChange={(e) => setSeverityFilter(e.target.value as "ALL" | IncidentSeverity)} className="px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-700 focus:outline-none focus:ring-2 focus:ring-slate-900">
            <option value="ALL">Mọi mức độ ({severityScopeItems.length})</option>
            {INCIDENT_SEVERITY_ORDER.map((sev) => <option key={sev} value={sev}>{getIncidentSeverityMeta(sev).label} ({severityCounts[sev]})</option>)}
          </select>
          <select aria-label="Lọc cơ sở" value={campusFilter} onChange={(e) => setCampusFilter(e.target.value)} className="px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-700 focus:outline-none focus:ring-2 focus:ring-slate-900">
            {STATIC_CAMPUSES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
            {extraCampuses.map((value) => <option key={value} value={value}>{value}</option>)}
          </select>
          {hasActiveFilter && <button type="button" onClick={resetFilters} className="inline-flex items-center gap-1 px-3 py-2 rounded-lg bg-[#F1F5F9] text-xs font-semibold text-slate-700 whitespace-nowrap"><X className="w-3.5 h-3.5" aria-hidden="true" /> Xóa bộ lọc</button>}
        </div>
        <div className="flex items-center gap-1.5 overflow-x-auto" role="group" aria-label="Lọc trạng thái xử lý">
          {STATUS_TABS.map((tab) => <button key={tab.value} type="button" aria-pressed={statusGroup === tab.value} onClick={() => setStatusGroup(tab.value)} className={`px-2.5 py-1.5 rounded-lg text-xs font-medium tabular-nums whitespace-nowrap ${statusGroup === tab.value ? "bg-[#086F73] text-white" : "bg-[#F8FAFC] text-slate-600 hover:bg-[#F1F5F9]"}`}>{tab.label} ({statusCounts[tab.value]})</button>)}
        </div>
      </section>

      {/* Incident List */}
      {viewState === "loading" ? (
        <div
          role="status"
          className="bg-white rounded-xl p-12 text-center text-xs text-slate-500 shadow-subtle"
        >
          Đang tải danh sách sự cố…
        </div>
      ) : viewState === "error" ? (
        <div
          role="alert"
          className="bg-white rounded-xl p-12 text-center shadow-subtle space-y-3"
        >
          <AlertCircle
            className="w-8 h-8 text-red-500 stroke-[1.5] mx-auto"
            aria-hidden="true"
          />
          <p className="text-sm font-semibold text-slate-900">
            Không thể tải danh sách báo cáo sự cố
          </p>
          <p className="text-xs text-slate-600 max-w-md mx-auto">
            {loadError}
          </p>
          <div className="pt-1">
            <button
              type="button"
              onClick={() => void load()}
              disabled={loading || busyId !== null}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-slate-900 hover:bg-slate-800 text-xs font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 stroke-[1.5] ${loading ? "animate-spin" : ""}`} aria-hidden="true" />
              <span>Thử lại</span>
            </button>
          </div>
        </div>
      ) : viewState === "empty" || viewState === "filtered_empty" ? (
        <div className="bg-white rounded-xl p-12 text-center shadow-subtle space-y-2">
          <Wrench
            className="w-8 h-8 text-slate-400 stroke-[1.5] mx-auto"
            aria-hidden="true"
          />
          <p className="text-sm font-semibold text-slate-800">
            {viewState === "filtered_empty"
              ? "Không có báo cáo sự cố phù hợp"
              : "Hiện chưa có báo cáo sự cố nào"}
          </p>
          <p className="text-xs text-slate-500">
            {viewState === "filtered_empty"
              ? "Không tìm thấy phiếu nào khớp với tổ hợp bộ lọc hiện tại."
              : "Các báo cáo sự cố cơ sở vật chất mới gửi sẽ hiển thị tại đây."}
          </p>
          {viewState === "filtered_empty" && hasActiveFilter && (
            <div className="pt-1">
              <button
                type="button"
                onClick={resetFilters}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-slate-900 hover:bg-slate-800 text-xs font-semibold text-white transition active:scale-[0.98]"
              >
                <X className="w-3.5 h-3.5 stroke-[1.75]" aria-hidden="true" />
                <span>Xóa bộ lọc</span>
              </button>
            </div>
          )}
        </div>
      ) : (
        <>
          <div className="flex flex-wrap items-center gap-3 text-xs text-slate-700">
            <label className="inline-flex items-center gap-2"><input type="checkbox" checked={selectable.length > 0 && selectable.every((item) => selected.includes(item.id))} onChange={(e) => setSelected(e.target.checked ? selectable.map((item) => item.id) : [])} disabled={!selectable.length || busyId !== null} /> Chọn phiếu mới trên trang này</label>
            <button type="button" onClick={() => void handleBulkAccept()} disabled={!selected.length || busyId !== null || loading} className="rounded-lg bg-slate-900 px-3 py-2 font-semibold text-white disabled:opacity-50">Tiếp nhận đã chọn ({selected.length})</button>
          </div>
          {/* Mobile & Tablet Cards */}
          <div className="md:hidden space-y-3">
            {pageItems.map((item) => {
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
                    {item.status === "SUBMITTED" && <input type="checkbox" aria-label={`Chọn ${item.code}`} checked={selected.includes(item.id)} onChange={(e) => setSelected((prev) => e.target.checked ? [...prev, item.id] : prev.filter((id) => id !== item.id))} disabled={busyId !== null} />}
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
                        <span className="px-2 py-0.5 rounded bg-[#F1F5F9] text-slate-700 text-[10px] font-medium">
                          {getIncidentCategoryLabel(item.category)}
                        </span>
                      </div>

                      <Link
                        href={`/admin/incidents/${item.id}`}
                        className="block text-sm font-semibold text-slate-900 hover:text-[#086F73] break-words leading-snug transition"
                      >
                        {item.title}
                      </Link>

                      <div className="text-[11px] text-slate-600 tabular-nums">
                        {item.code} · {item.campus} · Phòng {item.room_code}
                      </div>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
                    <span className="text-[11px] text-slate-500 tabular-nums">
                      {formatIncidentDateTime(item.created_at)}
                    </span>

                    <div className="flex items-center gap-1.5">
                      {quickAction && (
                        <button
                          type="button"
                          disabled={isBusy || loading || busyId !== null}
                          onClick={() => void handleQuickProgress(item)}
                          className="rounded-lg bg-slate-900 hover:bg-slate-800 px-3 py-1.5 text-xs font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
                        >
                          {isBusy ? "Đang lưu…" : quickAction.label}
                        </button>
                      )}
                      <Link
                        href={`/admin/incidents/${item.id}`}
                        className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition active:scale-[0.98] ${
                          item.status === "IN_PROGRESS"
                            ? "bg-slate-900 hover:bg-slate-800 text-white"
                            : "bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-800"
                        }`}
                      >
                        {item.status === "IN_PROGRESS" ? "Khắc phục / Xem" : "Xem"}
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
                <thead className="bg-[#F8FAFC] text-[10px] font-semibold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th scope="col" className="py-3 px-4">Chọn</th>
                    <th scope="col" className="py-3 px-4">
                      Ảnh
                    </th>
                    <th scope="col" className="py-3 px-4">
                      Mã &amp; Vị trí
                    </th>
                    <th scope="col" className="py-3 px-4">
                      Sự cố &amp; Hạng mục
                    </th>
                    <th scope="col" className="py-3 px-4">
                      Mức độ
                    </th>
                    <th scope="col" className="py-3 px-4">
                      Trạng thái
                    </th>
                    <th scope="col" className="sticky right-0 z-10 bg-[#F8FAFC] py-3 px-4 text-right shadow-[-4px_0_8px_-6px_rgba(15,23,42,0.35)]">
                      Thao tác
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {pageItems.map((item) => {
                    const sevMeta = getIncidentSeverityMeta(item.severity);
                    const statusMeta = getIncidentStatusMeta(item.status);
                    const quickAction = getQuickIncidentAction(item.status);
                    const isBusy = busyId === item.id;

                    return (
                      <tr
                        key={item.id}
                        className="odd:bg-white even:bg-[#F8FAFC]/60 hover:bg-[#F1F5F9]/70 transition align-middle"
                      >
                        <td className="py-3 px-4">{item.status === "SUBMITTED" && <input type="checkbox" aria-label={`Chọn ${item.code}`} checked={selected.includes(item.id)} onChange={(e) => setSelected((prev) => e.target.checked ? [...prev, item.id] : prev.filter((id) => id !== item.id))} disabled={busyId !== null} />}</td>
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

                        <td className="py-3 px-4 min-w-[220px] max-w-md">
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
                            <span className="tabular-nums">
                              {formatIncidentDateTime(item.created_at)}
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

                        <td className="sticky right-0 bg-white py-3 px-4 whitespace-nowrap text-right shadow-[-4px_0_8px_-6px_rgba(15,23,42,0.35)]">
                          <div className="inline-flex items-center justify-end gap-1.5">
                            {quickAction && (
                              <button
                                type="button"
                                disabled={isBusy || loading || busyId !== null}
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
                                ? "Khắc phục / Xem"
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
          <nav aria-label="Phân trang sự cố" className="flex items-center justify-between gap-3 text-xs text-slate-600">
            <span>Trang {currentPage}/{pageCount} · {filtered.length} phiếu</span>
            <div className="flex gap-2"><button type="button" disabled={currentPage <= 1} onClick={() => { setPage(currentPage - 1); setSelected([]); }} className="rounded-lg bg-white px-3 py-2 font-semibold disabled:opacity-40">Trước</button><button type="button" disabled={currentPage >= pageCount} onClick={() => { setPage(currentPage + 1); setSelected([]); }} className="rounded-lg bg-white px-3 py-2 font-semibold disabled:opacity-40">Sau</button></div>
          </nav>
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
