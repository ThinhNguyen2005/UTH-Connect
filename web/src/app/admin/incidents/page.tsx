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
import { acceptSelectedIncidents, isEligibleDuplicateOriginal } from "@/utils/incidentListActions";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import {
  INCIDENT_SEVERITY_ORDER,
  buildIncidentsCsv,
  describeIncidentAdminError,
  formatIncidentDateTime,
  getIncidentCategoryLabel,
  getIncidentSeverityMeta,
  getIncidentStatusMeta,
  getQuickIncidentAction,
  isIncidentConflictError,
  resolveIncidentImageUrls,
  resolveIncidentListViewState,
  type IncidentRecord,
  type IncidentSeverity,
  type IncidentStatusGroup,
} from "@/utils/incidentAdmin";
import {
  INCIDENT_WORKLIST_PAGE_SIZE,
  incidentStatusGroupFromQuery,
  loadIncidentWorklistPage,
} from "@/utils/incidentWorklist";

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
    <div className="relative w-12 h-12 rounded-lg bg-slate-100 overflow-hidden shrink-0 flex items-center justify-center">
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
  const [page, setPage] = useState(0);
  const [totalCount, setTotalCount] = useState(0);
  const [severityCounts, setSeverityCounts] = useState<Record<IncidentSeverity, number>>({
    CRITICAL: 0, HIGH: 0, MEDIUM: 0, LOW: 0,
  });
  const [statusCounts, setStatusCounts] = useState<Record<IncidentStatusGroup, number>>({
    ALL: 0, OPEN: 0, SUBMITTED: 0, PROCESSING: 0, RESOLVED: 0, CLOSED_OTHER: 0,
  });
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
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [hasLoadedOnce, setHasLoadedOnce] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [statusQueryChecked, setStatusQueryChecked] = useState(false);
  const [selected, setSelected] = useState<string[]>([]);
  const [customCampus, setCustomCampus] = useState(false);
  const [duplicateId, setDuplicateId] = useState("");
  const [duplicateNote, setDuplicateNote] = useState("");
  const running = useRef(false);
  const loadSeq = useRef(0);

  useEffect(() => {
    const statuses = new URLSearchParams(window.location.search).getAll("status");
    const initialGroup = incidentStatusGroupFromQuery(statuses);
    if (initialGroup !== "ALL") setStatusGroup(initialGroup);
    setStatusQueryChecked(true);
  }, []);

  const load = useCallback(async () => {
    const seq = ++loadSeq.current;
    setSelected([]);
    setLoading(true);
    try {
      const result = await loadIncidentWorklistPage(
        supabaseBrowserClient,
        { severity: severityFilter, statusGroup, campus: campusFilter, search: debouncedSearch },
        page,
      );
      if (seq !== loadSeq.current) return;
      const lastPage = Math.max(0, Math.ceil(result.totalCount / INCIDENT_WORKLIST_PAGE_SIZE) - 1);
      if (page > lastPage) {
        setPage(lastPage);
        return;
      }
      setItems(result.items);
      setTotalCount(result.totalCount);
      setSeverityCounts(result.severityCounts);
      setStatusCounts(result.statusCounts);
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
  }, [campusFilter, debouncedSearch, page, severityFilter, statusGroup]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch(search);
      setPage(0);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  useEffect(() => {
    if (!statusQueryChecked) return;
    void load();
    return () => {
      loadSeq.current += 1;
    };
  }, [load, statusQueryChecked]);

  const hasActiveFilter =
    severityFilter !== "ALL" ||
    statusGroup !== "ALL" ||
    campusFilter !== "ALL" ||
    search.trim().length > 0;

  function resetFilters() {
    setPage(0);
    setSeverityFilter("ALL");
    setStatusGroup("ALL");
    setCampusFilter("ALL");
    setCustomCampus(false);
    setSearch("");
  }

  const filtered = items;
  const selectable = items.filter((item) => item.status === "SUBMITTED");

  async function handleBulkAccept(asDuplicate = false) {
    if (running.current || loading) return;
    const original = items.find((item) => item.id === duplicateId && isEligibleDuplicateOriginal(item));
    const note = duplicateNote.trim();
    if (asDuplicate && (!original || !note || note.length > 1000)) return;
    const targets = items.filter((item) => selected.includes(item.id) && item.status === "SUBMITTED" && (!asDuplicate || item.id !== duplicateId));
    const verb = asDuplicate ? "Đánh dấu trùng" : "Tiếp nhận";
    if (!targets.length || !window.confirm(`${verb} ${targets.length} phiếu đã chọn${asDuplicate ? ` với phiếu gốc ${original?.code}` : ""}?`)) return;
    running.current = true;
    loadSeq.current += 1;
    setBusyId("bulk");
    setNotice(null);
    try {
      const result = await acceptSelectedIncidents(targets, selected, (item) =>
        supabaseBrowserClient.rpc("transition_incident_report", {
          p_incident_id: item.id, p_expected_version: item.row_version,
          p_target_status: asDuplicate ? "DUPLICATE" : "ACKNOWLEDGED",
          p_note: asDuplicate ? note : null, p_duplicate_of_id: asDuplicate ? duplicateId : null,
        }), asDuplicate ? duplicateId : undefined
      );
      setSelected([]);
      if (asDuplicate) { setDuplicateId(""); setDuplicateNote(""); }
      await load();
      setNotice({
        kind: result.failed.length ? "error" : "success",
        text: `Đã xử lý ${result.succeeded}/${targets.length} phiếu.${result.failed.length ? ` Chưa xử lý: ${result.failed.join(", ")}. Hãy kiểm tra và thử lại.` : ""}`,
      });
    } finally {
      running.current = false;
      setBusyId(null);
    }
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
    totalCount,
    filteredCount: totalCount,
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
          <h1 className="admin-heading">
            Báo cáo sự cố
          </h1>
          <p className="mt-1 text-sm leading-6 text-slate-600">
            Phân loại sự cố và theo dõi tiến độ xử lý.
          </p>
        </div>

        <div className="flex items-center gap-2 self-start sm:self-auto">
          <button
            type="button"
            onClick={() => void load()}
            disabled={loading || busyId !== null}
            aria-label="Làm mới danh sách"
            title="Làm mới danh sách"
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
            onClick={exportCsv}
            disabled={!filtered.length}
            className="inline-flex items-center gap-1.5 rounded-lg bg-slate-900 hover:bg-teal-800 px-3.5 py-2 text-xs font-semibold text-white transition disabled:opacity-50"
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
            className="px-2.5 py-1.5 rounded-lg text-xs font-semibold hover:bg-black/5 transition"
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
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-red-700 hover:bg-red-800 text-white text-xs font-semibold transition disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 stroke-[1.5] ${loading ? "animate-spin" : ""}`} aria-hidden="true" />
            <span>Thử lại</span>
          </button>
        </div>
      )}

      {/* 1-Click Classification & Filter Bar */}
      <section
        aria-label="Phân loại và lọc báo cáo sự cố"
        className="bg-white rounded-xl border border-slate-200 p-4 shadow-subtle space-y-3"
      >
        {/* Row 1: Severity Classification + Search */}
        <div className="flex flex-col md:flex-row md:items-center gap-2.5">
          <div
            className="flex flex-wrap items-center gap-1.5"
            role="group"
            aria-label="Phân loại mức độ sự cố"
          >
            <span className="text-xs font-semibold text-slate-500  mr-1">
              Mức độ:
            </span>
            <button
              type="button"
              aria-pressed={severityFilter === "ALL"}
              onClick={() => { setPage(0); setSeverityFilter("ALL"); }}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold tabular-nums transition ${
                severityFilter === "ALL"
                  ? "bg-teal-700 text-white"
                  : "bg-slate-100 text-slate-700 hover:bg-[#E2E8F0]"
              }`}
            >
              Tất cả ({Object.values(severityCounts).reduce((sum, count) => sum + count, 0)})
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
                  onClick={() => { setPage(0); setSeverityFilter(active ? "ALL" : sev); }}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold tabular-nums transition ${
                    active
                      ? "bg-teal-700 text-white"
                      : `${meta.badgeClass} hover:opacity-90`
                  }`}
                >
                  {meta.label} ({count})
                </button>
              );
            })}
          </div>

          <div className="flex items-center gap-2 md:ml-auto">
            {hasActiveFilter && (
              <button
                type="button"
                onClick={resetFilters}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-slate-100 hover:bg-[#E2E8F0] text-xs font-semibold text-slate-700 whitespace-nowrap transition"
              >
                <X className="w-3.5 h-3.5 stroke-[1.75]" aria-hidden="true" />
                <span>Xóa bộ lọc</span>
              </button>
            )}

            <div className="relative w-full md:w-64">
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
                className="w-full pl-8 pr-3 py-1.5 bg-slate-100 rounded-lg text-xs text-slate-900 placeholder:text-slate-500 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
              />
            </div>
          </div>
          <select aria-label="Lọc mức độ sự cố" value={severityFilter} onChange={(e) => { setPage(0); setSeverityFilter(e.target.value as "ALL" | IncidentSeverity); }} className="px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-700 focus:outline-none focus:ring-2 focus:ring-slate-900">
            <option value="ALL">Mọi mức độ ({Object.values(severityCounts).reduce((sum, count) => sum + count, 0)})</option>
            {INCIDENT_SEVERITY_ORDER.map((sev) => <option key={sev} value={sev}>{getIncidentSeverityMeta(sev).label} ({severityCounts[sev]})</option>)}
          </select>
          <select aria-label="Lọc cơ sở" value={customCampus ? "OTHER" : campusFilter} onChange={(e) => { setPage(0); setCustomCampus(e.target.value === "OTHER"); setCampusFilter(e.target.value === "OTHER" ? "" : e.target.value); }} className="px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-700 focus:outline-none focus:ring-2 focus:ring-slate-900">
            {STATIC_CAMPUSES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
            <option value="OTHER">Cơ sở khác</option>
          </select>
          {customCampus && <input type="text" aria-label="Lọc theo cơ sở khác" placeholder="Tên cơ sở" value={campusFilter} onChange={(e) => { setPage(0); setCampusFilter(e.target.value); }} className="px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs focus:outline-none focus:ring-2 focus:ring-slate-900" />}
          {hasActiveFilter && <button type="button" onClick={resetFilters} className="inline-flex items-center gap-1 px-3 py-2 rounded-lg bg-[#F1F5F9] text-xs font-semibold text-slate-700 whitespace-nowrap"><X className="w-3.5 h-3.5" aria-hidden="true" /> Xóa bộ lọc</button>}
        </div>

        {/* Row 2: Status Group + Campus */}
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div
            className="flex flex-wrap items-center gap-1.5"
            role="group"
            aria-label="Lọc trạng thái xử lý"
          >
            {STATUS_TABS.map((tab) => {
              const active = statusGroup === tab.value;
              return (
                <button
                  key={tab.value}
                  type="button"
                  aria-pressed={active}
                  onClick={() => { setPage(0); setStatusGroup(tab.value); }}
                  className={`px-2.5 py-1.5 rounded-lg text-xs font-medium tabular-nums whitespace-nowrap transition ${
                    active
                      ? "bg-[#086F73] text-white"
                      : "bg-slate-50 text-slate-600 hover:bg-slate-100"
                  }`}
                >
                  {tab.label} ({statusCounts[tab.value]})
                </button>
              );
            })}
          </div>

          <div className="flex flex-wrap items-center gap-1 shrink-0" role="group" aria-label="Lọc cơ sở">
            {STATIC_CAMPUSES.map((c) => (
              <button
                key={c.value}
                type="button"
                aria-pressed={campusFilter === c.value}
                onClick={() => { setPage(0); setCampusFilter(c.value); }}
                className={`px-2.5 py-1.5 rounded-lg text-xs font-medium whitespace-nowrap transition ${
                  campusFilter === c.value
                    ? "bg-teal-700 text-white"
                    : "bg-slate-100 text-slate-700 hover:bg-[#E2E8F0]"
                }`}
              >
                {c.label}
              </button>
            ))}
            <input
              type="text"
              aria-label="Lọc theo cơ sở khác"
              placeholder="Cơ sở khác"
              value={campusFilter === "ALL" || STATIC_CAMPUSES.some(campus => campus.value === campusFilter) ? "" : campusFilter}
              onChange={event => { setPage(0); setCampusFilter(event.target.value || "ALL"); }}
              className="w-32 px-2.5 py-1.5 rounded-lg bg-slate-100 text-xs text-slate-700 placeholder:text-slate-500 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900"
            />
          </div>
        </div>
      </section>

      {/* Incident List */}
      {viewState === "loading" ? (
        <div
          role="status"
          className="bg-white rounded-xl border border-slate-200 p-12 text-center text-xs text-slate-500 shadow-subtle"
        >
          Đang tải danh sách sự cố…
        </div>
      ) : viewState === "error" ? (
        <div
          role="alert"
          className="bg-white rounded-xl border border-slate-200 p-12 text-center shadow-subtle space-y-3"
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
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-slate-900 hover:bg-teal-800 text-xs font-semibold text-white transition disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 stroke-[1.5] ${loading ? "animate-spin" : ""}`} aria-hidden="true" />
              <span>Thử lại</span>
            </button>
          </div>
        </div>
      ) : viewState === "empty" || viewState === "filtered_empty" ? (
        <div className="bg-white rounded-xl border border-slate-200 p-12 text-center shadow-subtle space-y-2">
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
          <div className="flex flex-wrap items-center gap-3 text-xs text-slate-700">
            <label className="inline-flex items-center gap-2"><input type="checkbox" checked={selectable.length > 0 && selectable.every((item) => selected.includes(item.id))} onChange={(e) => setSelected(e.target.checked ? selectable.map((item) => item.id) : [])} disabled={!selectable.length || busyId !== null || loading} /> Chọn phiếu mới trên trang này</label>
            <button type="button" onClick={() => void handleBulkAccept()} disabled={!selected.length || busyId !== null || loading} className="rounded-lg bg-slate-900 px-3 py-2 font-semibold text-white disabled:opacity-50">Tiếp nhận đã chọn ({selected.length})</button>
            <select aria-label="Chọn phiếu gốc để gộp trùng" value={duplicateId} onChange={(event) => setDuplicateId(event.target.value)} className="rounded-lg bg-white px-3 py-2">
              <option value="">Chọn phiếu gốc trên trang</option>
              {items.filter(isEligibleDuplicateOriginal).map((item) => <option key={item.id} value={item.id}>{item.code} · {item.room_code}</option>)}
            </select>
            <input aria-label="Lý do gộp trùng" placeholder="Lý do gộp trùng" maxLength={1000} value={duplicateNote} onChange={(event) => setDuplicateNote(event.target.value)} className="rounded-lg bg-white px-3 py-2" />
            <button type="button" onClick={() => void handleBulkAccept(true)} disabled={!items.some((item) => item.id === duplicateId && isEligibleDuplicateOriginal(item)) || !duplicateNote.trim() || !selected.some((id) => id !== duplicateId) || busyId !== null || loading} className="rounded-lg bg-amber-800 px-3 py-2 font-semibold text-white disabled:opacity-50">Gộp trùng đã chọn</button>
          </div>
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
                  className="bg-white rounded-xl border border-slate-200 p-4 shadow-subtle space-y-3"
                >
                  <div className="flex gap-3 min-w-0">
                    {item.status === "SUBMITTED" && <input type="checkbox" aria-label={`Chọn ${item.code}`} checked={selected.includes(item.id)} onChange={(e) => setSelected((prev) => e.target.checked ? [...prev, item.id] : prev.filter((id) => id !== item.id))} disabled={busyId !== null || loading} />}
                    <Link
                      href={`/admin/incidents/${item.id}`}
                      aria-label={`Xem chi tiết ${item.code}`}
                    >
                      <IncidentThumbnail paths={item.image_paths} />
                    </Link>

                    <div className="min-w-0 flex-1 space-y-1">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span
                          className={`px-2 py-0.5 rounded text-xs font-semibold ${sevMeta.badgeClass}`}
                        >
                          {sevMeta.label}
                        </span>
                        <span
                          className={`px-2 py-0.5 rounded text-xs font-semibold ${statusMeta.badgeClass}`}
                        >
                          {statusMeta.label}
                        </span>
                        <span className="px-2 py-0.5 rounded bg-slate-100 text-slate-700 text-xs font-medium">
                          {getIncidentCategoryLabel(item.category)}
                        </span>
                      </div>

                      <Link
                        href={`/admin/incidents/${item.id}`}
                        className="block text-sm font-semibold text-slate-900 hover:text-[#086F73] break-words leading-snug transition"
                      >
                        {item.title}
                      </Link>

                      <div className="text-xs text-slate-600 tabular-nums">
                        {item.code} · {item.campus} · Phòng {item.room_code}
                      </div>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
                    <span className="text-xs text-slate-500 tabular-nums">
                      {formatIncidentDateTime(item.created_at)}
                    </span>

                    <div className="flex items-center gap-1.5">
                      {quickAction && (
                        <button
                          type="button"
                          disabled={isBusy || loading || busyId !== null}
                          onClick={() => void handleQuickProgress(item)}
                          className="rounded-lg bg-slate-900 hover:bg-teal-800 px-3 py-1.5 text-xs font-semibold text-white transition disabled:opacity-50"
                        >
                          {isBusy ? "Đang lưu…" : quickAction.label}
                        </button>
                      )}
                      <Link
                        href={`/admin/incidents/${item.id}`}
                        className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                          item.status === "IN_PROGRESS"
                            ? "bg-slate-900 hover:bg-teal-800 text-white"
                            : "bg-slate-100 hover:bg-[#E2E8F0] text-slate-800"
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
          <div className="hidden md:block bg-white rounded-xl border border-slate-200 shadow-subtle overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="bg-slate-50 text-xs font-semibold text-slate-500">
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
                  {filtered.map((item) => {
                    const sevMeta = getIncidentSeverityMeta(item.severity);
                    const statusMeta = getIncidentStatusMeta(item.status);
                    const quickAction = getQuickIncidentAction(item.status);
                    const isBusy = busyId === item.id;

                    return (
                      <tr
                        key={item.id}
                        className="odd:bg-white even:bg-slate-50/60 hover:bg-slate-100/70 transition align-middle"
                      >
                        <td className="py-3 px-4">{item.status === "SUBMITTED" && <input type="checkbox" aria-label={`Chọn ${item.code}`} checked={selected.includes(item.id)} onChange={(e) => setSelected((prev) => e.target.checked ? [...prev, item.id] : prev.filter((id) => id !== item.id))} disabled={busyId !== null || loading} />}</td>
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
                          <div className="text-xs text-slate-500 mt-0.5">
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
                          <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-slate-500">
                            <span className="px-1.5 py-0.5 rounded bg-slate-100 text-slate-700 font-medium">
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
                            className={`inline-block px-2 py-0.5 rounded text-xs font-semibold ${sevMeta.badgeClass}`}
                          >
                            {sevMeta.label}
                          </span>
                        </td>

                        <td className="py-3 px-4 whitespace-nowrap">
                          <span
                            className={`inline-block px-2 py-0.5 rounded text-xs font-semibold ${statusMeta.badgeClass}`}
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
                                className="rounded-lg bg-slate-900 hover:bg-teal-800 px-3 py-1.5 text-xs font-semibold text-white transition disabled:opacity-50"
                              >
                                {isBusy ? "Đang lưu…" : quickAction.label}
                              </button>
                            )}

                            <Link
                              href={`/admin/incidents/${item.id}`}
                              className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                                item.status === "IN_PROGRESS"
                                  ? "bg-slate-900 hover:bg-teal-800 text-white"
                                  : "bg-slate-100 hover:bg-[#E2E8F0] text-slate-800"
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
        </>
      )}
      {viewState === "content" && totalCount > 0 && (
        <nav aria-label="Phân trang báo cáo sự cố" className="flex items-center justify-between gap-3 rounded-lg bg-white px-4 py-3 text-xs shadow-subtle">
          <span className="text-slate-600 tabular-nums">
            {page * INCIDENT_WORKLIST_PAGE_SIZE + 1}–{Math.min((page + 1) * INCIDENT_WORKLIST_PAGE_SIZE, totalCount)} / {totalCount}
          </span>
          <div className="flex items-center gap-2">
            <button type="button" onClick={() => setPage(value => Math.max(0, value - 1))} disabled={page === 0 || loading} className="rounded-md border border-slate-200 px-3 py-2 font-medium text-slate-700 disabled:opacity-50">Trước</button>
            <span aria-live="polite" className="text-slate-600">Trang {page + 1} / {Math.max(1, Math.ceil(totalCount / INCIDENT_WORKLIST_PAGE_SIZE))}</span>
            <button type="button" onClick={() => setPage(value => value + 1)} disabled={(page + 1) * INCIDENT_WORKLIST_PAGE_SIZE >= totalCount || loading} className="rounded-md border border-slate-200 px-3 py-2 font-medium text-slate-700 disabled:opacity-50">Sau</button>
          </div>
        </nav>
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
