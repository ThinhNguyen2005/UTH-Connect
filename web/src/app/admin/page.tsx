"use client";

import { useEffect, useRef, useState } from "react";
import { RefreshCw } from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { OperationsActivitySummary } from "@/components/admin/operations/OperationsActivitySummary";
import { OperationsAccountAnalytics } from "@/components/admin/operations/OperationsAccountAnalytics";
import { OperationsMetricCard } from "@/components/admin/operations/OperationsMetricCard";
import { OperationsWorkQueue } from "@/components/admin/operations/OperationsWorkQueue";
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
  const accessDenied = snapshot?.authorization === "denied";
  const authorizationUnavailable = snapshot?.authorization === "unavailable";
  const metricError = snapshot
    ? Object.values(snapshot.metrics).some(hasMetricError) ||
      Object.values(snapshot.activity).some((metric) => hasMetricError(metric.current) || hasMetricError(metric.previous)) ||
      Object.values(snapshot.roleDistribution).some(hasMetricError) ||
      hasMetricError(snapshot.accountVerification.eligibleStudents) ||
      hasMetricError(snapshot.accountVerification.verifiedStudents) ||
      snapshot.accountVerification.oldestPendingAt.status === "error" ||
      snapshot.queues.some((queue) => queue.status === "error")
    : false;

  return (
    <AdminLayout>
      <div className="space-y-6">
        <header className="flex flex-col gap-4 border-b border-slate-200 pb-5 lg:flex-row lg:items-end lg:justify-between">
          <div>
            <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Tổng quan điều hành</h1>
            <p className="mt-1 max-w-2xl text-sm leading-5 text-slate-600">
              Theo dõi các mục đang chờ xử lý và hoạt động gần đây của UTH Connect.
            </p>
            <div className="mt-2 space-y-1 text-sm text-slate-600" aria-live="polite">
              <p>{timestamp ? `Cập nhật đầy đủ gần nhất: ${timestamp} (UTC+7)` : loading ? "Đang tải dữ liệu điều hành…" : "Chưa có lần tải đầy đủ thành công."}</p>
              {attemptedTimestamp && snapshot?.attemptedAt !== lastSuccessfulAt && <p>Lần thử tải gần nhất: {attemptedTimestamp} (UTC+7)</p>}
            </div>
          </div>
          <button
            type="button"
            onClick={() => setReloadVersion((version) => version + 1)}
            disabled={loading}
            aria-busy={loading}
            className="inline-flex min-h-11 shrink-0 items-center justify-center gap-2 rounded-md bg-slate-900 px-4 text-sm font-semibold text-white hover:bg-slate-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 disabled:cursor-wait disabled:opacity-70"
          >
            <RefreshCw aria-hidden="true" className="h-4 w-4" />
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

        <section aria-labelledby="operations-snapshot-heading">
          <div className="mb-3 flex flex-wrap items-baseline justify-between gap-2">
            <h2 id="operations-snapshot-heading" className="text-base font-semibold text-slate-900">Tình hình hiện tại</h2>
            <p className="text-sm text-slate-600">Ảnh chụp hiện tại · không phụ thuộc khoảng ngày</p>
          </div>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <OperationsMetricCard label="Tài khoản" description="Tổng hồ sơ tài khoản hiện có." href="/admin/users" metric={snapshot?.metrics.accounts ?? null} />
            <OperationsMetricCard label="Chờ xác thực MSSV" description="Yêu cầu xác thực đang chờ xử lý." href="/admin/users" metric={snapshot?.metrics.pendingVerification ?? null} />
            <OperationsMetricCard label="Sự kiện sắp diễn ra" description="Sự kiện đã xuất bản, chưa đến thời điểm bắt đầu." href="/admin/events" metric={snapshot?.metrics.upcomingEvents ?? null} />
            <OperationsMetricCard label="Sự cố chưa xử lý" description="Sự cố đang ở trạng thái tiếp nhận hoặc xử lý." href="/admin/incidents" metric={snapshot?.metrics.unresolvedIncidents ?? null} />
          </div>
        </section>

        <section aria-labelledby="operations-period-heading" className="rounded-xl bg-white p-4 shadow-subtle sm:p-5">
          <div className="flex flex-col gap-4 lg:flex-row lg:items-end lg:justify-between">
            <div>
              <h2 id="operations-period-heading" className="text-base font-semibold text-slate-900">Khoảng thời gian hoạt động</h2>
              <p className="mt-1 text-sm leading-5 text-slate-600">Các chỉ số bên dưới được tính riêng theo ngày tạo; không làm thay đổi số liệu hiện tại.</p>
            </div>
            <fieldset>
              <legend className="mb-2 text-sm font-medium text-slate-700">Chọn khoảng thời gian</legend>
              <div className="flex flex-wrap gap-2" aria-label="Khoảng thời gian hoạt động">
                {(["7", "30", "90"] as const).map((days) => (
                  <button
                    key={days}
                    type="button"
                    aria-pressed={preset === days}
                    onClick={() => setPresetRange(days)}
                    className={`min-h-11 rounded-md border px-3 text-sm font-medium focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 ${preset === days ? "border-slate-900 bg-slate-900 text-white" : "border-slate-300 bg-white text-slate-700 hover:bg-slate-50"}`}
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
                  className={`min-h-11 rounded-md border px-3 text-sm font-medium focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 ${preset === "custom" ? "border-slate-900 bg-slate-900 text-white" : "border-slate-300 bg-white text-slate-700 hover:bg-slate-50"}`}
                >
                  Tùy chỉnh
                </button>
              </div>
            </fieldset>
          </div>
          {customOpen && (
            <div className="mt-4 flex flex-col gap-3 border-t border-slate-200 pt-4 sm:flex-row sm:items-end">
              <div>
                <label htmlFor="operations-date-from" className="mb-1 block text-sm font-medium text-slate-700">Từ ngày</label>
                <input id="operations-date-from" type="date" value={draftFrom} max={draftTo || undefined} onChange={(event) => setDraftFrom(event.target.value)} className="min-h-11 w-full rounded-md border border-slate-400 bg-white px-3 text-sm text-slate-900 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-slate-700 sm:w-auto" />
              </div>
              <div>
                <label htmlFor="operations-date-to" className="mb-1 block text-sm font-medium text-slate-700">Đến ngày</label>
                <input id="operations-date-to" type="date" value={draftTo} min={draftFrom || undefined} max={getBusinessCalendarDate()} onChange={(event) => setDraftTo(event.target.value)} className="min-h-11 w-full rounded-md border border-slate-400 bg-white px-3 text-sm text-slate-900 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-slate-700 sm:w-auto" />
              </div>
              <button type="button" onClick={applyCustomRange} disabled={!isValidOperationsDateRange(draftFrom, draftTo) || draftTo > getBusinessCalendarDate()} className="min-h-11 rounded-md bg-slate-900 px-4 text-sm font-semibold text-white hover:bg-slate-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 disabled:cursor-not-allowed disabled:opacity-50">Áp dụng khoảng ngày</button>
              {isValidOperationsDateRange(draftFrom, draftTo) && draftTo > getBusinessCalendarDate() && <p className="text-sm text-red-700" role="alert">Ngày kết thúc không được ở tương lai.</p>}
            </div>
          )}
        </section>

        <div className="grid grid-cols-1 items-start gap-4 xl:grid-cols-[minmax(0,1.35fr)_minmax(20rem,1fr)]">
          <OperationsActivitySummary activity={snapshot?.activity ?? null} loading={loading} range={snapshot?.range ?? range} />
          <OperationsAccountAnalytics
            totalAccounts={snapshot?.metrics.accounts ?? null}
            roleDistribution={snapshot?.roleDistribution ?? null}
            accountVerification={snapshot?.accountVerification ?? null}
          />
        </div>
        <OperationsWorkQueue
          queues={snapshot?.queues ?? null}
          oldestPendingAt={snapshot?.accountVerification.oldestPendingAt ?? null}
        />
      </div>
    </AdminLayout>
  );
}
