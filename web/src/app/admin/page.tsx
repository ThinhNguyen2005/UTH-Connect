"use client";

import { useEffect, useRef, useState } from "react";
import { RefreshCw } from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { OperationsActivitySummary } from "@/components/admin/operations/OperationsActivitySummary";
import { OperationsAccountAnalytics } from "@/components/admin/operations/OperationsAccountAnalytics";
import { OperationsMetricCard } from "@/components/admin/operations/OperationsMetricCard";
import { OperationsWorkQueue } from "@/components/admin/operations/OperationsWorkQueue";
import { OperationsEventCapacityList } from "@/components/admin/operations/OperationsEventCapacityList";
import { AdminBriefingCard } from "@/features/admin-briefing/components/AdminBriefingCard";
import {
  loadOperationsDashboard,
  type OperationsDashboardSnapshot,
  type OperationsDateRange,
  type OperationsMetricResult,
} from "@/utils/operationsDashboard";
import {
  formatBusinessTimestamp,
  getBusinessCalendarDate,
  isValidOperationsDateRange,
  operationsRangeForDays,
} from "@/utils/operationsDateRange";

type PeriodPreset = "7" | "30" | "90" | "custom";

function hasMetricError(metric: OperationsMetricResult): boolean {
  return metric.status === "error";
}

function metricSignaturePart(metric: OperationsMetricResult): string {
  return metric.status === "available" ? String(metric.value) : metric.status;
}

function isCompleteSnapshot(snapshot: OperationsDashboardSnapshot): boolean {
  return snapshot.authorization === "admin" &&
    Object.values(snapshot.metrics).every((metric) => metric.status === "available") &&
    Object.values(snapshot.activity).every(
      (metric) => metric.current.status === "available" && metric.previous.status === "available",
    ) &&
    Object.values(snapshot.roleDistribution).every((metric) => metric.status === "available") &&
    snapshot.accountVerification.eligibleStudents.status === "available" &&
    snapshot.accountVerification.verifiedStudents.status === "available" &&
    snapshot.accountVerification.oldestPendingAt.status === "available" &&
    snapshot.eventCapacity.status === "available" &&
    snapshot.queues.every((queue) => queue.status === "available" && queue.count !== null);
}

export default function AdminDashboardPage() {
  const [preset, setPreset] = useState<PeriodPreset>("30");
  const [range, setRange] = useState<OperationsDateRange>(() => operationsRangeForDays(30));
  const [customOpen, setCustomOpen] = useState(false);
  const [draftFrom, setDraftFrom] = useState(range.from);
  const [draftTo, setDraftTo] = useState(range.to);
  const [snapshot, setSnapshot] = useState<OperationsDashboardSnapshot | null>(null);
  const [lastSuccessfulAt, setLastSuccessfulAt] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(false);
  const [reloadVersion, setReloadVersion] = useState(0);
  const requestVersion = useRef(0);

  useEffect(() => {
    const requestId = ++requestVersion.current;
    setLoading(true);
    setLoadError(false);

    void loadOperationsDashboard(range)
      .then((result) => {
        if (requestId === requestVersion.current) {
          setSnapshot(result);
          if (isCompleteSnapshot(result)) setLastSuccessfulAt(result.attemptedAt);
        }
      })
      .catch(() => {
        if (requestId === requestVersion.current) setLoadError(true);
      })
      .finally(() => {
        if (requestId === requestVersion.current) setLoading(false);
      });

    return () => {
      requestVersion.current += 1;
    };
  }, [range, reloadVersion]);

  const setPresetRange = (next: Exclude<PeriodPreset, "custom">) => {
    setPreset(next);
    setCustomOpen(false);
    setRange(operationsRangeForDays(Number(next)));
  };

  const applyCustomRange = () => {
    if (!isValidOperationsDateRange(draftFrom, draftTo)) return;
    setPreset("custom");
    setCustomOpen(false);
    setRange({ from: draftFrom, to: draftTo });
  };

  const timestamp = lastSuccessfulAt ? formatBusinessTimestamp(lastSuccessfulAt) : null;
  const attemptedTimestamp = snapshot ? formatBusinessTimestamp(snapshot.attemptedAt) : null;
  const initialLoadFailed = loadError && snapshot === null;
  const metricUnavailable = { status: "error" as const };
  const accessDenied = snapshot?.authorization === "denied";
  const authorizationUnavailable = snapshot?.authorization === "unavailable";
  const metricError = snapshot
    ? Object.values(snapshot.metrics).some(hasMetricError) ||
      Object.values(snapshot.activity).some((metric) => hasMetricError(metric.current) || hasMetricError(metric.previous)) ||
      Object.values(snapshot.roleDistribution).some(hasMetricError) ||
      hasMetricError(snapshot.accountVerification.eligibleStudents) ||
      hasMetricError(snapshot.accountVerification.verifiedStudents) ||
      snapshot.accountVerification.oldestPendingAt.status === "error" ||
      snapshot.eventCapacity.status === "error" ||
      snapshot.queues.some((queue) => queue.status === "error")
    : false;

  const periodControls = (
    <fieldset className="min-w-0">
      <legend className="sr-only">Khoảng thời gian hoạt động</legend>
      <div className="flex flex-wrap gap-1.5">
        {(["7", "30", "90"] as const).map((days) => (
          <button
            key={days}
            type="button"
            aria-pressed={preset === days}
            onClick={() => setPresetRange(days)}
            className={`min-h-11 rounded-md border px-3 text-sm font-medium focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 ${preset === days ? "border-teal-700 bg-teal-700 text-white" : "border-slate-300 bg-white text-slate-700 hover:bg-slate-50"}`}
          >
            {days} ngày
          </button>
        ))}
        <button
          type="button"
          aria-pressed={preset === "custom"}
          aria-expanded={customOpen}
          onClick={() => {
            setDraftFrom(range.from);
            setDraftTo(range.to);
            setCustomOpen((open) => !open);
          }}
          className={`min-h-11 rounded-md border px-3 text-sm font-medium focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 ${preset === "custom" ? "border-teal-700 bg-teal-700 text-white" : "border-slate-300 bg-white text-slate-700 hover:bg-slate-50"}`}
        >
          Tùy chỉnh
        </button>
      </div>
      {customOpen && (
        <div className="mt-3 flex flex-col gap-3 border-t border-slate-200 pt-3 sm:flex-row sm:items-end">
          <div>
            <label htmlFor="operations-date-from" className="mb-1 block text-sm font-medium text-slate-700">Từ ngày</label>
            <input id="operations-date-from" type="date" value={draftFrom} max={draftTo || undefined} onChange={(event) => setDraftFrom(event.target.value)} className="min-h-11 w-full rounded-md border border-slate-400 bg-white px-3 text-sm text-slate-900 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-slate-700 sm:w-auto" />
          </div>
          <div>
            <label htmlFor="operations-date-to" className="mb-1 block text-sm font-medium text-slate-700">Đến ngày</label>
            <input id="operations-date-to" type="date" value={draftTo} min={draftFrom || undefined} max={getBusinessCalendarDate()} onChange={(event) => setDraftTo(event.target.value)} className="min-h-11 w-full rounded-md border border-slate-400 bg-white px-3 text-sm text-slate-900 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-slate-700 sm:w-auto" />
          </div>
          <button type="button" onClick={applyCustomRange} disabled={!isValidOperationsDateRange(draftFrom, draftTo) || draftTo > getBusinessCalendarDate()} className="min-h-11 rounded-lg bg-slate-900 px-4 text-sm font-semibold text-white hover:bg-slate-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:cursor-not-allowed disabled:opacity-50">Áp dụng</button>
          {isValidOperationsDateRange(draftFrom, draftTo) && draftTo > getBusinessCalendarDate() && <p className="text-sm text-red-700" role="alert">Ngày kết thúc không được ở tương lai.</p>}
        </div>
      )}
    </fieldset>
  );

  return (
    <AdminLayout>
      <div className="space-y-6">
        <header className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="min-w-0">
            <h1 className="admin-heading">Tổng quan điều hành</h1>
            <div className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-slate-600" aria-live="polite">
              <p>{timestamp ? `Cập nhật đầy đủ ${timestamp} (UTC+7)` : loading ? "Đang tải dữ liệu…" : "Chưa có lần tải đầy đủ thành công."}</p>
              {attemptedTimestamp && snapshot?.attemptedAt !== lastSuccessfulAt && <p>Thử gần nhất {attemptedTimestamp} (UTC+7)</p>}
            </div>
          </div>
          <button
            type="button"
            onClick={() => setReloadVersion((version) => version + 1)}
            disabled={loading}
            aria-busy={loading}
            className="inline-flex min-h-11 shrink-0 items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 text-sm font-medium text-slate-700 shadow-subtle hover:bg-slate-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:cursor-wait disabled:opacity-70"
          >
            <RefreshCw aria-hidden="true" className={`h-4 w-4 ${loading ? "animate-spin" : ""}`} />
            {loading ? "Đang tải…" : "Làm mới"}
          </button>
        </header>

        {(loadError || metricError || accessDenied || authorizationUnavailable) && (
          <div role="status" className="rounded-lg border border-amber-300 bg-amber-50 px-4 py-3 text-sm leading-5 text-amber-950">
            {accessDenied
              ? "Tài khoản hiện tại không được phép xem dữ liệu điều hành."
              : authorizationUnavailable
                ? "Không thể xác minh quyền truy cập. Dữ liệu điều hành chưa được hiển thị."
                : loadError
              ? "Không thể tải dữ liệu điều hành. Các số liệu cũ (nếu có) được giữ nguyên; hãy thử làm mới."
              : "Một số nguồn dữ liệu chưa tải được. Các mục này hiển thị là chưa có số liệu, không được tính là 0."}
          </div>
        )}

        <AdminBriefingCard
          scope="operations"
          range={snapshot?.range ?? range}
          dataSignature={
            snapshot
              ? [
                  snapshot.range.from,
                  snapshot.range.to,
                  metricSignaturePart(snapshot.metrics.accounts),
                  metricSignaturePart(snapshot.metrics.pendingVerification),
                  metricSignaturePart(snapshot.metrics.upcomingEvents),
                  metricSignaturePart(snapshot.metrics.unresolvedIncidents),
                  snapshot.queues.map((q) => `${q.label}:${q.count ?? "na"}`).join(","),
                ].join("|")
              : undefined
          }
          disabled={loading || accessDenied || authorizationUnavailable}
        />

        <section aria-labelledby="operations-snapshot-heading">
          <div className="mb-3 flex flex-wrap items-baseline justify-between gap-2">
            <h2 id="operations-snapshot-heading" className="text-base font-semibold text-slate-900">Hiện tại</h2>
            <p className="text-sm text-slate-600">Không phụ thuộc khoảng ngày</p>
          </div>
          <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
            <OperationsMetricCard label="Tài khoản" description="Tổng số hồ sơ tài khoản hiện có." href="/admin/users" actionLabel="Quản lý tài khoản" metric={snapshot?.metrics.accounts ?? (initialLoadFailed ? metricUnavailable : null)} />
            <OperationsMetricCard label="Chờ xác thực MSSV" description="Yêu cầu xác thực đang ở trạng thái chờ." href="/admin/users?verification=PENDING" actionLabel="Duyệt yêu cầu" metric={snapshot?.metrics.pendingVerification ?? (initialLoadFailed ? metricUnavailable : null)} />
            <OperationsMetricCard label="Sự kiện sắp diễn ra" description="Sự kiện đã xuất bản và chưa bắt đầu." href="/admin/events" actionLabel="Xem sự kiện" metric={snapshot?.metrics.upcomingEvents ?? (initialLoadFailed ? metricUnavailable : null)} />
            <OperationsMetricCard label="Sự cố chưa xử lý" description="Sự cố đang được tiếp nhận hoặc xử lý." href="/admin/incidents?status=OPEN" actionLabel="Xem sự cố" metric={snapshot?.metrics.unresolvedIncidents ?? (initialLoadFailed ? metricUnavailable : null)} />
          </div>
        </section>

          <OperationsActivitySummary activity={snapshot?.activity ?? null} loading={loading && !initialLoadFailed} range={snapshot?.range ?? range} periodControls={periodControls} />
        <div className="grid min-w-0 gap-5 lg:grid-cols-2">
        <OperationsWorkQueue
          queues={snapshot?.queues ?? null}
          oldestPendingAt={snapshot?.accountVerification.oldestPendingAt ?? null}
          loadFailed={initialLoadFailed}
        />

          <OperationsAccountAnalytics
            totalAccounts={snapshot?.metrics.accounts ?? null}
            roleDistribution={snapshot?.roleDistribution ?? null}
            accountVerification={snapshot?.accountVerification ?? null}
          />
        </div>
        <OperationsEventCapacityList result={snapshot?.eventCapacity ?? (initialLoadFailed ? { status: "error" } : null)} />
      </div>
    </AdminLayout>
  );
}
