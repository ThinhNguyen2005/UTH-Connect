"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import { RefreshCw, X } from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { TrackingDesk } from "./TrackingDesk";
import { RideWorklist } from "./RideWorklist";
import { RideTabs, type RideTab } from "./RideTabs";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { subscribeSessionInvalidation } from "@/utils/sessionCacheCoordinator";
import { getErrorMessage } from "@/utils/errorMessage";
import {
  buildResolvePayload,
  campusLabel,
  directionLabel,
  formatMatchRate,
  formatRideTripSummary,
  formatVietnamTimestamp,
  normalizeReportFilter,
  postStatusLabel,
  reasonLabel,
  reportStatusLabel,
  roleLabel,
} from "@/utils/rideShareAdmin";
import type {
  RideReportContext,
  RideReportFilter,
  RideReportResolutionStatus,
  RideReportRow,
  RideReportStatus,
  RideShareStats,
} from "@/types/rideShare";

const PAGE_SIZE = 50;

const FILTER_TABS: readonly { value: RideReportFilter; label: string }[] = [
  { value: "OPEN", label: "Đang mở" },
  { value: "REVIEWED", label: "Đã xử lý" },
  { value: "DISMISSED", label: "Đã bỏ qua" },
  { value: "ALL", label: "Tất cả" },
];

const REPORT_STATUS_BADGE: Record<RideReportStatus, string> = {
  OPEN: "bg-amber-50 text-amber-800 border border-amber-200",
  REVIEWED: "bg-emerald-50 text-emerald-800 border border-emerald-200",
  DISMISSED: "bg-slate-100 text-slate-700 border border-slate-200",
};

const POST_STATUS_BADGE: Record<string, string> = {
  OPEN: "bg-emerald-50 text-emerald-800 border border-emerald-200",
  MATCHED: "bg-teal-50 text-teal-800 border border-teal-200",
  COMPLETED: "bg-slate-100 text-slate-700 border border-slate-200",
  CANCELLED: "bg-red-50 text-red-700 border border-red-200",
  EXPIRED: "bg-slate-100 text-slate-600 border border-slate-200",
};

const REPORT_SELECT = [
  "id",
  "reporter_id",
  "reported_user_id",
  "post_id",
  "match_id",
  "reason",
  "details",
  "status",
  "admin_note",
  "resolved_by",
  "resolved_at",
  "created_at",
  "reporter:profiles!ride_reports_reporter_id_fkey(display_name, email)",
  "reported_user:profiles!ride_reports_reported_user_id_fkey(display_name, email)",
  "post:ride_posts!ride_reports_post_id_fkey(id, area_label, direction, origin_campus, destination_campus, status, role)",
].join(", ");

const EMPTY_COUNTS: Record<RideReportFilter, number> = {
  OPEN: 0,
  REVIEWED: 0,
  DISMISSED: 0,
  ALL: 0,
};

function shortId(id: string): string {
  return id.length > 8 ? `${id.slice(0, 8)}…` : id;
}

function personDisplay(
  name: string | null | undefined,
  email: string | null | undefined,
  id: string
): { primary: string; secondary: string | null } {
  const cleanName = name?.trim();
  const cleanEmail = email?.trim();
  if (cleanName) return { primary: cleanName, secondary: cleanEmail || null };
  if (cleanEmail) return { primary: cleanEmail, secondary: null };
  return { primary: shortId(id), secondary: null };
}

function isPostClosable(status: string | null | undefined): boolean {
  return status === "OPEN" || status === "MATCHED";
}

function isPointOutsideDialog(event: React.PointerEvent<HTMLDialogElement>, dialog: HTMLDialogElement): boolean {
  const rect = dialog.getBoundingClientRect();
  return (
    event.clientX < rect.left ||
    event.clientX > rect.right ||
    event.clientY < rect.top ||
    event.clientY > rect.bottom
  );
}

export default function AdminRideSharePage() {
  const [tab, setTab] = useState<RideTab>("posts");
  const [refresh, setRefresh] = useState(0);
  const statsRequestId = useRef(0);
  const [filter, setFilter] = useState<RideReportFilter>("OPEN");
  const [page, setPage] = useState(0);
  const [reports, setReports] = useState<RideReportRow[]>([]);
  const [counts, setCounts] = useState<Record<RideReportFilter, number>>(EMPTY_COUNTS);
  const [stats, setStats] = useState<RideShareStats | null>(null);
  const [statsError, setStatsError] = useState("");
  const [loading, setLoading] = useState(true);
  const [listError, setListError] = useState("");
  const [toast, setToast] = useState("");

  const [selectedRow, setSelectedRow] = useState<RideReportRow | null>(null);
  const [context, setContext] = useState<RideReportContext | null>(null);
  const [contextLoading, setContextLoading] = useState(false);
  const [contextError, setContextError] = useState("");
  const [note, setNote] = useState("");
  const [closePost, setClosePost] = useState(false);
  const [busy, setBusy] = useState(false);

  const drawerRef = useRef<HTMLDialogElement>(null);
  const pointerDownOutsideRef = useRef(false);
  const mutationRunning = useRef(false);
  const listRequestId = useRef(0);
  const contextRequestId = useRef(0);

  useEffect(() => {
    if (typeof window === "undefined") return;
    const syncFromUrl = () => {
      const params = new URLSearchParams(window.location.search);
      const view = params.get("tab");
      setTab(view === "live" || view === "history" || view === "cases" || view === "matches" || view === "reports" ? view : params.has("status") ? "reports" : "posts");
      setFilter(normalizeReportFilter(params.get("status")));
      setPage(0);
    };
    syncFromUrl();
    window.addEventListener("popstate", syncFromUrl);
    return () => window.removeEventListener("popstate", syncFromUrl);
  }, []);

  useEffect(() => {
    return subscribeSessionInvalidation(() => {
      statsRequestId.current += 1;
      listRequestId.current += 1;
      contextRequestId.current += 1;
      if (drawerRef.current?.open) drawerRef.current.close();
      setReports([]);
      setCounts(EMPTY_COUNTS);
      setStats(null);
      setStatsError("");
      setListError("");
      setToast("");
      setSelectedRow(null);
      setContext(null);
      setContextError("");
      setNote("");
      setClosePost(false);
    });
  }, []);

  const loadStats = useCallback(async () => {
    const requestId = ++statsRequestId.current;
    try {
      const { data, error } = await supabaseBrowserClient.rpc("admin_ride_share_stats");
      if (requestId !== statsRequestId.current) return;
      if (error) throw error;
      setStats(data as RideShareStats);
      setStatsError("");
    } catch (err) {
      if (requestId !== statsRequestId.current) return;
      setStats(null);
      setStatsError(getErrorMessage(err, "Không tải được thống kê ghép xe."));
    }
  }, []);

  const loadReports = useCallback(async () => {
    const requestId = ++listRequestId.current;
    setLoading(true);
    setListError("");

    const from = page * PAGE_SIZE;
    const to = from + PAGE_SIZE - 1;

    try {
      let listQuery = supabaseBrowserClient
        .from("ride_reports")
        .select(REPORT_SELECT, { count: "exact" })
        .order("created_at", { ascending: false })
        .order("id", { ascending: true })
        .range(from, to);

      if (filter !== "ALL") {
        listQuery = listQuery.eq("status", filter);
      }

      const [listResult, openCountRes, reviewedCountRes, dismissedCountRes, allCountRes] =
        await Promise.all([
          listQuery.returns<RideReportRow[]>(),
          supabaseBrowserClient.from("ride_reports").select("id", { count: "exact", head: true }).eq("status", "OPEN"),
          supabaseBrowserClient.from("ride_reports").select("id", { count: "exact", head: true }).eq("status", "REVIEWED"),
          supabaseBrowserClient.from("ride_reports").select("id", { count: "exact", head: true }).eq("status", "DISMISSED"),
          supabaseBrowserClient.from("ride_reports").select("id", { count: "exact", head: true }),
        ]);

      if (requestId !== listRequestId.current) return;

      if (listResult.error) throw listResult.error;
      if (openCountRes.error) throw openCountRes.error;
      if (reviewedCountRes.error) throw reviewedCountRes.error;
      if (dismissedCountRes.error) throw dismissedCountRes.error;
      if (allCountRes.error) throw allCountRes.error;

      const filteredTotal = listResult.count ?? 0;
      const lastPage = Math.max(0, Math.ceil(filteredTotal / PAGE_SIZE) - 1);
      if (page > lastPage) {
        setPage(lastPage);
        return;
      }

      setReports(listResult.data ?? []);
      setCounts({
        OPEN: openCountRes.count ?? 0,
        REVIEWED: reviewedCountRes.count ?? 0,
        DISMISSED: dismissedCountRes.count ?? 0,
        ALL: allCountRes.count ?? 0,
      });
    } catch (err) {
      if (requestId !== listRequestId.current) return;
      setReports([]);
      setListError(getErrorMessage(err, "Không tải được danh sách báo cáo ghép xe. Vui lòng thử làm mới."));
    } finally {
      if (requestId === listRequestId.current) {
        setLoading(false);
      }
    }
  }, [filter, page]);

  useEffect(() => {
    if (tab === "reports") void loadReports();
    return () => { listRequestId.current += 1; };
  }, [loadReports, tab, refresh]);

  useEffect(() => {
    void loadStats();
  }, [loadStats, refresh]);

  const loadReportContext = useCallback(async (reportId: string) => {
    const requestId = ++contextRequestId.current;
    setContextLoading(true);
    setContextError("");
    setContext(null);
    try {
      const { data, error } = await supabaseBrowserClient.rpc("admin_ride_report_context", {
        p_report_id: reportId,
      });
      if (requestId !== contextRequestId.current) return;
      if (error) throw error;
      const parsed = data as RideReportContext;
      setContext(parsed);
      setNote(parsed.report.admin_note ?? "");
    } catch (err) {
      if (requestId !== contextRequestId.current) return;
      setContextError(getErrorMessage(err, "Không tải được ngữ cảnh chuyến đi và tin nhắn. Vui lòng thử lại."));
    } finally {
      if (requestId === contextRequestId.current) {
        setContextLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!selectedRow) return;
    const dialog = drawerRef.current;
    if (dialog && !dialog.open && typeof dialog.showModal === "function") {
      dialog.showModal();
    }
    void loadReportContext(selectedRow.id);
  }, [selectedRow, loadReportContext]);

  function openDrawer(row: RideReportRow) {
    setSelectedRow(row);
    setNote(row.admin_note ?? "");
    setClosePost(false);
    setToast("");
    setContextError("");
  }

  function resetDrawerState() {
    contextRequestId.current += 1;
    setSelectedRow(null);
    setContext(null);
    setContextError("");
    setContextLoading(false);
    setNote("");
    setClosePost(false);
  }

  function closeDrawer() {
    if (mutationRunning.current) return;
    if (drawerRef.current?.open) {
      drawerRef.current.close();
    }
    resetDrawerState();
  }

  function selectFilter(nextFilter: RideReportFilter) {
    setFilter(nextFilter);
    setPage(0);
    if (typeof window !== "undefined") {
      const url = new URL(window.location.href);
      url.searchParams.set("status", nextFilter);
      window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
    }
  }

  async function resolveReport(status: RideReportResolutionStatus) {
    if (!selectedRow || mutationRunning.current) return;
    mutationRunning.current = true;
    setBusy(true);
    setToast("");
    try {
      const canClosePost = Boolean(
        (context?.report.post_id ?? selectedRow.post_id) &&
          isPostClosable(context?.post?.status ?? selectedRow.post?.status)
      );
      const payload = buildResolvePayload({
        reportId: selectedRow.id,
        status,
        closePost: canClosePost && closePost,
        note,
      });
      const { error } = await supabaseBrowserClient.rpc("admin_resolve_ride_report", payload);
      if (error) throw error;

      if (drawerRef.current?.open) {
        drawerRef.current.close();
      }
      resetDrawerState();
      setToast(
        status === "REVIEWED"
          ? canClosePost && closePost
            ? "Đã đánh dấu báo cáo đã xử lý và đóng chuyến liên quan."
            : "Đã đánh dấu báo cáo đã xử lý."
          : "Đã bỏ qua báo cáo."
      );
      await loadReports();
      await loadStats();
    } catch (err) {
      setToast(getErrorMessage(err, "Không cập nhật được trạng thái báo cáo. Vui lòng thử lại."));
    } finally {
      mutationRunning.current = false;
      setBusy(false);
    }
  }

  function handleRefresh() {
    setToast("");
    setRefresh((value) => value + 1);
  }

  function changeTab(next: RideTab) {
    if (next === tab) return;
    const url = new URL(window.location.href);
    url.searchParams.set("tab", next);
    url.searchParams.delete("status");
    window.history.replaceState(window.history.state, "", url.pathname + url.search + url.hash);
    setTab(next);
    setFilter("OPEN");
    setPage(0);
    setToast("");
  }

  const activeReport = context?.report ?? selectedRow;
  const activePost = context?.post ?? selectedRow?.post ?? null;
  const activeMessages = context?.messages ?? [];
  const canCloseLinkedPost = Boolean(
    activeReport?.post_id && isPostClosable(activePost?.status)
  );
  const filteredTotal = counts[filter];

  return (
    <AdminLayout>
      <div aria-busy={tab === "reports" && loading} className="space-y-5">
        <header className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <h1 className="admin-heading">Ghép xe</h1>
            <p className="mt-1 text-sm leading-6 text-slate-600">
              Quản lý chuyến xe, lượt ghép và báo cáo an toàn của sinh viên.
            </p>
          </div>
          <button
            type="button"
            onClick={handleRefresh}
            disabled={tab === "reports" && loading}
            className="inline-flex min-h-10 items-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 transition disabled:opacity-60"
          >
            <RefreshCw aria-hidden="true" className="h-4 w-4 stroke-[1.75]" />
            <span>Làm mới</span>
          </button>
        </header>

        {/* Stats strip */}
        <section aria-label="Thống kê ghép xe">
          {statsError ? (
            <p role="alert" className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
              {statsError}
            </p>
          ) : (
            <dl className="grid grid-cols-6 divide-x divide-slate-200 rounded-xl border border-slate-200 bg-white lg:grid-cols-5">
              {(
                [
                  ["CS1_QUANG_TRUNG", stats?.open_by_campus.CS1_QUANG_TRUNG],
                  ["CS2_THU_DUC", stats?.open_by_campus.CS2_THU_DUC],
                  ["CS3_TO_KY", stats?.open_by_campus.CS3_TO_KY],
                ] as const
              ).map(([code, count]) => (
                <div key={code} className="col-span-2 border-b border-slate-200 px-2 py-3 sm:px-4 lg:col-span-1 lg:border-b-0">
                  <dt className="text-xs font-medium text-slate-600">
                    <span className="block sm:inline">Chuyến mở<span className="hidden sm:inline"> · </span></span>
                    {campusLabel(code)}
                  </dt>
                  <dd className="mt-1 text-2xl font-semibold tabular-nums text-slate-900">
                    {stats ? count : "—"}
                  </dd>
                </div>
              ))}
              <div className="col-span-3 px-3 py-3 sm:px-4 lg:col-span-1">
                <dt className="text-xs font-medium text-slate-600">
                  Tỉ lệ xác nhận ghép (7 ngày)
                </dt>
                <dd className="mt-1 flex items-baseline gap-2">
                  <span className="text-2xl font-semibold tabular-nums text-slate-900">
                    {stats ? formatMatchRate(stats.matches_7d_confirmed, stats.matches_7d_total) : "—"}
                  </span>
                  {stats && (
                    <span className="text-xs tabular-nums text-slate-600">
                      {stats.matches_7d_confirmed}/{stats.matches_7d_total} lượt
                    </span>
                  )}
                </dd>
              </div>
              <div className="col-span-3 px-3 py-3 sm:px-4 lg:col-span-1">
                <dt className="text-xs font-medium text-slate-600">Báo cáo đang mở</dt>
                <dd
                  className={`mt-1 text-2xl font-semibold tabular-nums ${
                    stats && stats.open_reports > 0 ? "text-amber-800" : "text-slate-900"
                  }`}
                >
                  {stats ? stats.open_reports : "—"}
                </dd>
              </div>
            </dl>
          )}
        </section>

        <RideTabs active={tab} onChange={changeTab} />
        {(tab === "live" || tab === "history" || tab === "cases") && (
          <TrackingDesk key={tab} kind={tab} refresh={refresh} />
        )}
        {(["posts", "matches"] as const).map((kind) => (
          <section key={kind} role="tabpanel" id={`panel-${kind}`} aria-labelledby={`tab-${kind}`} hidden={tab !== kind}>
            {tab === kind && <RideWorklist kind={kind} refresh={refresh} onChanged={loadStats} />}
          </section>
        ))}
        <section role="tabpanel" id="panel-reports" aria-labelledby="tab-reports" hidden={tab !== "reports"} className="space-y-5">
        {!selectedRow && toast && (
          <p role="status" className="rounded-lg border border-teal-200 bg-teal-50 px-4 py-3 text-sm text-teal-900">
            {toast}
          </p>
        )}

        {listError && (
          <p role="alert" className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
            {listError}
          </p>
        )}

        {/* Filter tabs */}
        <div
          role="group"
          aria-label="Lọc trạng thái báo cáo ghép xe"
          className="flex flex-wrap gap-2"
        >
          {FILTER_TABS.map(({ value, label }) => {
            const active = filter === value;
            return (
              <button
                key={value}
                type="button"
                aria-pressed={active}
                onClick={() => selectFilter(value)}
                className={`min-h-10 rounded-lg border px-4 py-2 text-sm font-medium tabular-nums transition ${
                  active
                    ? "border-teal-700 bg-teal-700 text-white"
                    : "border-slate-200 bg-white text-slate-700 hover:bg-slate-50"
                }`}
              >
                {label} ({counts[value]})
              </button>
            );
          })}
        </div>

        <AdminPagination
          ariaLabel="Phân trang báo cáo ghép xe"
          page={page}
          pageSize={PAGE_SIZE}
          totalCount={filteredTotal}
          disabled={loading}
          onPageChange={setPage}
        />

        {/* Mobile stacked list */}
        <div className="space-y-3 md:hidden">
          {loading ? (
            <div className="rounded-xl border border-slate-200 bg-white p-6 text-center text-sm text-slate-600">
              Đang tải báo cáo ghép xe...
            </div>
          ) : reports.length === 0 ? (
            <div className="rounded-xl border border-slate-200 bg-white p-6 text-center text-sm text-slate-600">
              Không có báo cáo nào trong mục này.
            </div>
          ) : (
            reports.map((row) => {
              const reporter = personDisplay(row.reporter?.display_name, row.reporter?.email, row.reporter_id);
              const reported = personDisplay(
                row.reported_user?.display_name,
                row.reported_user?.email,
                row.reported_user_id
              );
              return (
                <article
                  key={row.id}
                  className="space-y-2.5 rounded-xl border border-slate-200 bg-white p-4 text-sm"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className={`inline-block rounded px-2 py-0.5 text-xs font-medium whitespace-nowrap ${REPORT_STATUS_BADGE[row.status]}`}>
                      {reportStatusLabel(row.status)}
                    </span>
                    <span className="text-xs tabular-nums text-slate-600">
                      {formatVietnamTimestamp(row.created_at)}
                    </span>
                  </div>
                  <p className="font-semibold text-slate-900">{reasonLabel(row.reason)}</p>
                  <dl className="space-y-1 text-slate-700">
                    <div className="flex justify-between gap-2">
                      <dt className="text-slate-600">Người báo cáo:</dt>
                      <dd className="text-right font-medium text-slate-900 break-words">{reporter.primary}</dd>
                    </div>
                    <div className="flex justify-between gap-2">
                      <dt className="text-slate-600">Người bị báo cáo:</dt>
                      <dd className="text-right font-medium text-slate-900 break-words">{reported.primary}</dd>
                    </div>
                    <div className="flex justify-between gap-2">
                      <dt className="text-slate-600">Chuyến:</dt>
                      <dd className="text-right break-words">{formatRideTripSummary(row.post)}</dd>
                    </div>
                  </dl>
                  <button
                    type="button"
                    onClick={() => openDrawer(row)}
                    className="min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-800 hover:bg-slate-50 transition"
                  >
                    Xem chi tiết
                  </button>
                </article>
              );
            })
          )}
        </div>

        {/* Desktop table */}
        <div
          tabIndex={0}
          role="region"
          aria-label="Danh sách báo cáo ghép xe"
          className="hidden overflow-x-auto rounded-xl border border-slate-200 bg-white md:block"
        >
          <table className="w-full min-w-[820px] border-collapse text-left text-sm">
            <thead>
              <tr>
                <th scope="col" className="px-4 py-3 whitespace-nowrap">Thời gian</th>
                <th scope="col" className="px-4 py-3">Người báo cáo</th>
                <th scope="col" className="px-4 py-3">Người bị báo cáo</th>
                <th scope="col" className="px-4 py-3">Lý do</th>
                <th scope="col" className="px-4 py-3 whitespace-nowrap">Trạng thái</th>
                <th scope="col" className="px-4 py-3">Chuyến</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200">
              {loading ? (
                <tr>
                  <td colSpan={6} className="p-8 text-center text-slate-600">
                    Đang tải báo cáo ghép xe...
                  </td>
                </tr>
              ) : reports.length === 0 ? (
                <tr>
                  <td colSpan={6} className="p-8 text-center text-slate-600">
                    Không có báo cáo nào trong mục này.
                  </td>
                </tr>
              ) : (
                reports.map((row) => {
                  const reporter = personDisplay(row.reporter?.display_name, row.reporter?.email, row.reporter_id);
                  const reported = personDisplay(
                    row.reported_user?.display_name,
                    row.reported_user?.email,
                    row.reported_user_id
                  );
                  return (
                    <tr
                      key={row.id}
                      className="align-top even:bg-slate-50/50 hover:bg-slate-100/70 transition-colors"
                    >
                      <td className="px-4 py-3.5 whitespace-nowrap tabular-nums text-slate-700">
                        {formatVietnamTimestamp(row.created_at)}
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="font-medium text-slate-900 break-words">{reporter.primary}</div>
                        {reporter.secondary && (
                          <div className="mt-0.5 text-xs text-slate-600 break-all">{reporter.secondary}</div>
                        )}
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="font-medium text-slate-900 break-words">{reported.primary}</div>
                        {reported.secondary && (
                          <div className="mt-0.5 text-xs text-slate-600 break-all">{reported.secondary}</div>
                        )}
                      </td>
                      <td className="px-4 py-3.5 text-slate-900">
                        {reasonLabel(row.reason)}
                      </td>
                      <td className="px-4 py-3.5 whitespace-nowrap">
                        <span className={`inline-block rounded px-2 py-0.5 text-xs font-medium ${REPORT_STATUS_BADGE[row.status]}`}>
                          {reportStatusLabel(row.status)}
                        </span>
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="flex items-start justify-between gap-3">
                          <div className="min-w-0">
                            <p className="text-slate-800 break-words">{formatRideTripSummary(row.post)}</p>
                            {row.post?.status && (
                              <p className="mt-0.5 text-xs text-slate-600">
                                {postStatusLabel(row.post.status)}
                              </p>
                            )}
                          </div>
                          <button
                            type="button"
                            onClick={() => openDrawer(row)}
                            className="shrink-0 min-h-9 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-800 hover:bg-slate-50 transition"
                          >
                            Xem chi tiết
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
        </section>
      </div>

      {/* Report Detail Drawer */}
      {selectedRow && activeReport && (
        <dialog
          ref={drawerRef}
          aria-labelledby="ride-report-drawer-title"
          onCancel={(event) => {
            if (mutationRunning.current) {
              event.preventDefault();
            }
          }}
          onClose={() => {
            if (!mutationRunning.current) {
              resetDrawerState();
            }
          }}
          onPointerDown={(event) => {
            pointerDownOutsideRef.current = isPointOutsideDialog(event, event.currentTarget);
          }}
          onPointerUp={(event) => {
            if (
              !mutationRunning.current &&
              pointerDownOutsideRef.current &&
              isPointOutsideDialog(event, event.currentTarget)
            ) {
              closeDrawer();
            }
            pointerDownOutsideRef.current = false;
          }}
          className="fixed inset-0 sm:left-auto m-0 h-dvh max-h-none w-screen max-w-full sm:w-full sm:max-w-2xl overflow-hidden overscroll-contain border-l border-slate-200 bg-slate-50 p-0 backdrop:bg-slate-900/40"
        >
          <div className="flex h-full w-full min-w-0 flex-col">
            <header className="flex shrink-0 items-start justify-between gap-3 border-b border-slate-200 bg-white px-4 py-4 sm:px-6">
              <div className="min-w-0 flex-1">
                <div className="mb-1 flex flex-wrap items-center gap-2 text-xs text-slate-600">
                  <span className={`inline-block rounded px-2 py-0.5 font-medium ${REPORT_STATUS_BADGE[activeReport.status]}`}>
                    {reportStatusLabel(activeReport.status)}
                  </span>
                  <span className="tabular-nums">{formatVietnamTimestamp(activeReport.created_at)}</span>
                  <span className="tabular-nums text-slate-500">#{shortId(activeReport.id)}</span>
                </div>
                <h2
                  id="ride-report-drawer-title"
                  className="text-base sm:text-lg font-semibold tracking-tight text-slate-900 break-words"
                >
                  {reasonLabel(activeReport.reason)}
                </h2>
              </div>
              <button
                type="button"
                autoFocus
                disabled={busy}
                onClick={closeDrawer}
                aria-label="Đóng chi tiết báo cáo"
                className="inline-flex min-h-10 shrink-0 items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 transition disabled:opacity-50"
              >
                <X aria-hidden="true" className="h-4 w-4 stroke-[1.75]" />
                <span>Đóng</span>
              </button>
            </header>

            <div className="flex-1 min-h-0 space-y-4 overflow-y-auto overscroll-contain p-4 sm:p-6">
              {toast && (
                <p role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-800">
                  {toast}
                </p>
              )}

              {contextError && (
                <p role="alert" className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2.5 text-sm text-amber-900">
                  {contextError}{" "}
                  <button
                    type="button"
                    onClick={() => void loadReportContext(selectedRow.id)}
                    className="font-semibold underline"
                  >
                    Thử lại
                  </button>
                </p>
              )}

              {/* Full report details */}
              <section className="space-y-3 rounded-xl border border-slate-200 bg-white p-4 sm:p-5 text-sm">
                <h3 className="font-semibold text-slate-900">Chi tiết báo cáo</h3>
                <dl className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <div>
                    <dt className="text-xs text-slate-600">Người báo cáo</dt>
                    <dd className="mt-0.5 font-medium text-slate-900 break-words">
                      {context?.report.reporter_name ||
                        selectedRow.reporter?.display_name ||
                        selectedRow.reporter?.email ||
                        shortId(activeReport.reporter_id)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-600">Người bị báo cáo</dt>
                    <dd className="mt-0.5 font-medium text-slate-900 break-words">
                      {context?.report.reported_user_name ||
                        selectedRow.reported_user?.display_name ||
                        selectedRow.reported_user?.email ||
                        shortId(activeReport.reported_user_id)}
                    </dd>
                  </div>
                </dl>
                <div>
                  <h4 className="text-xs text-slate-600">Nội dung mô tả</h4>
                  <p className="mt-1 whitespace-pre-wrap break-words leading-relaxed text-slate-800">
                    {activeReport.details?.trim() || "Người báo cáo không nhập thêm mô tả."}
                  </p>
                </div>
                {activeReport.status !== "OPEN" && (
                  <div className="border-t border-slate-200 pt-3 space-y-1 text-slate-700">
                    <p className="text-xs text-slate-600 tabular-nums">
                      Xử lý lúc: {formatVietnamTimestamp(activeReport.resolved_at)}
                    </p>
                    <p className="whitespace-pre-wrap break-words">
                      Ghi chú quản trị: {activeReport.admin_note?.trim() || "Không có ghi chú."}
                    </p>
                  </div>
                )}
              </section>

              {/* Linked post context */}
              <section className="space-y-3 rounded-xl border border-slate-200 bg-white p-4 sm:p-5 text-sm">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h3 className="font-semibold text-slate-900">Chuyến xe liên quan</h3>
                  {activePost?.status && (
                    <span
                      className={`inline-block rounded px-2 py-0.5 text-xs font-medium ${
                        POST_STATUS_BADGE[activePost.status] ?? "bg-slate-100 text-slate-700 border border-slate-200"
                      }`}
                    >
                      {postStatusLabel(activePost.status)}
                    </span>
                  )}
                </div>
                {!activeReport.post_id ? (
                  <p className="text-slate-600">Báo cáo này không gắn với chuyến xe cụ thể.</p>
                ) : activePost ? (
                  <dl className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                    <div className="sm:col-span-2">
                      <dt className="text-xs text-slate-600">Lộ trình</dt>
                      <dd className="mt-0.5 font-medium text-slate-900 break-words">
                        {formatRideTripSummary(activePost)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-600">Hướng đi</dt>
                      <dd className="mt-0.5 text-slate-800">{directionLabel(activePost.direction)}</dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-600">Vai trò người đăng</dt>
                      <dd className="mt-0.5 text-slate-800">{roleLabel(activePost.role)}</dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-600">Khu vực hiển thị</dt>
                      <dd className="mt-0.5 text-slate-800 break-words">
                        {activePost.area_label?.trim() || "Chưa ghi khu vực"}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-600">Cơ sở</dt>
                      <dd className="mt-0.5 text-slate-800">
                        {activePost.direction === "CAMPUS_TO_CAMPUS"
                          ? `${campusLabel(activePost.origin_campus)} -> ${campusLabel(activePost.destination_campus)}`
                          : campusLabel(activePost.destination_campus || activePost.origin_campus)}
                      </dd>
                    </div>
                    {context?.post && (
                      <>
                        <div>
                          <dt className="text-xs text-slate-600">Người đăng chuyến</dt>
                          <dd className="mt-0.5 text-slate-800 break-words">
                            {context.post.author_name || (context.post.author_id ? shortId(context.post.author_id) : "—")}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-xs text-slate-600">Khởi hành</dt>
                          <dd className="mt-0.5 tabular-nums text-slate-800">
                            {formatVietnamTimestamp(context.post.departure_at)}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-xs text-slate-600">Số chỗ</dt>
                          <dd className="mt-0.5 tabular-nums text-slate-800">
                            {context.post.seats_filled ?? 0}/{context.post.seats_total ?? 1}
                          </dd>
                        </div>
                      </>
                    )}
                  </dl>
                ) : (
                  <p className="text-slate-600">Chuyến xe liên quan không còn tồn tại.</p>
                )}
              </section>

              {/* Last 20 messages */}
              <section className="space-y-3 rounded-xl border border-slate-200 bg-white p-4 sm:p-5 text-sm">
                <h3 className="font-semibold text-slate-900">
                  Tin nhắn gần nhất ({activeMessages.length})
                </h3>
                {!activeReport.match_id ? (
                  <p className="text-slate-600">Báo cáo này không gắn với lượt ghép nào.</p>
                ) : contextLoading ? (
                  <p role="status" className="text-slate-600">Đang tải tin nhắn...</p>
                ) : activeMessages.length === 0 ? (
                  <p className="text-slate-600">Không có tin nhắn nào trong lượt ghép này.</p>
                ) : (
                  <ol className="space-y-2.5">
                    {activeMessages.map((msg) => (
                      <li
                        key={msg.id}
                        className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2.5"
                      >
                        <div className="flex flex-wrap items-baseline justify-between gap-2 text-xs text-slate-600">
                          <span className="font-semibold text-slate-900">
                            {msg.sender_name || shortId(msg.sender_id)}
                          </span>
                          <span className="tabular-nums">{formatVietnamTimestamp(msg.created_at)}</span>
                        </div>
                        <p className="mt-1 whitespace-pre-wrap break-words text-slate-800">
                          {msg.content}
                        </p>
                      </li>
                    ))}
                  </ol>
                )}
              </section>

              {/* Resolution controls */}
              <section className="space-y-3 rounded-xl border border-slate-200 bg-white p-4 sm:p-5 text-sm">
                <h3 className="font-semibold text-slate-900">Xử lý báo cáo</h3>
                <div className="space-y-1.5">
                  <label htmlFor="ride-report-admin-note" className="block text-sm font-medium text-slate-700">
                    Ghi chú quản trị
                  </label>
                  <textarea
                    id="ride-report-admin-note"
                    value={note}
                    onChange={(event) => setNote(event.target.value)}
                    maxLength={1000}
                    rows={3}
                    disabled={busy || contextLoading}
                    placeholder="Ghi ngắn gọn hướng xử lý hoặc căn cứ xác minh..."
                    className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 placeholder:text-slate-500 disabled:bg-slate-100"
                  />
                  <p className="text-right text-xs tabular-nums text-slate-600">
                    {note.length}/1000
                  </p>
                </div>

                <label className="flex items-start gap-2.5 text-sm text-slate-800">
                  <input
                    type="checkbox"
                    checked={canCloseLinkedPost && closePost}
                    onChange={(event) => setClosePost(event.target.checked)}
                    disabled={busy || contextLoading || !canCloseLinkedPost}
                    className="mt-0.5 h-4 w-4 rounded border-slate-300 text-teal-700"
                  />
                  <span>
                    Đóng chuyến liên quan
                    {!canCloseLinkedPost && (
                      <span className="block text-xs text-slate-600">
                        {!activeReport.post_id
                          ? "Không có chuyến gắn với báo cáo này."
                          : "Chuyến hiện đã đóng hoặc hết hạn."}
                      </span>
                    )}
                  </span>
                </label>
              </section>
            </div>

            <footer className="flex shrink-0 flex-wrap items-center justify-end gap-2 border-t border-slate-200 bg-white px-4 py-3.5 sm:px-6">
              <button
                type="button"
                disabled={busy || contextLoading}
                onClick={() => void resolveReport("DISMISSED")}
                className="min-h-11 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-800 hover:bg-slate-50 transition disabled:opacity-50"
              >
                Bỏ qua
              </button>
              <button
                type="button"
                disabled={busy || contextLoading}
                onClick={() => void resolveReport("REVIEWED")}
                className="min-h-11 rounded-lg bg-slate-900 px-4 py-2 text-sm font-medium text-white hover:bg-teal-800 transition disabled:opacity-50"
              >
                {busy ? "Đang xử lý..." : "Đánh dấu đã xử lý"}
              </button>
            </footer>
          </div>
        </dialog>
      )}
    </AdminLayout>
  );
}
