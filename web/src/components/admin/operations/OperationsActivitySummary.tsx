import type { OperationsPeriodMetric, OperationsDateRange } from "@/utils/operationsDashboard";
import type { ReactNode } from "react";
import { OperationsMetricInfo } from "./OperationsMetricInfo";

interface OperationsActivitySummaryProps {
  activity: {
    newAccounts: OperationsPeriodMetric;
    activeRegistrations: OperationsPeriodMetric;
    incidentsSubmitted: OperationsPeriodMetric;
  } | null;
  loading: boolean;
  range: OperationsDateRange;
  periodControls: ReactNode;
}

const BUSINESS_TIME_ZONE = "Asia/Ho_Chi_Minh";

function formatDate(value: string): string {
  return new Intl.DateTimeFormat("vi-VN", {
    day: "numeric",
    month: "numeric",
    year: "numeric",
    timeZone: BUSINESS_TIME_ZONE,
  }).format(new Date(`${value}T00:00:00+07:00`));
}

function comparisonText(metric: OperationsPeriodMetric): string {
  if (metric.current.status !== "available" || metric.previous.status !== "available") {
    return "Chưa đủ dữ liệu để so sánh với kỳ trước.";
  }

  const difference = metric.current.value - metric.previous.value;
  if (difference === 0) return `Không đổi · kỳ trước ${metric.previous.value.toLocaleString("vi-VN")}`;

  const direction = difference > 0 ? "Tăng" : "Giảm";
  return `${direction} ${Math.abs(difference).toLocaleString("vi-VN")} · kỳ trước ${metric.previous.value.toLocaleString("vi-VN")}`;
}

function ActivityRow({ label, metric, loading, maximum }: { maximum: number; label: string; metric: OperationsPeriodMetric | null; loading: boolean }) {
  const value = metric?.current.status === "available" ? metric.current.value.toLocaleString("vi-VN") : null;

  return (
    <li className="grid grid-cols-[minmax(0,1fr)_auto] items-start gap-x-4 gap-y-1 border-t border-slate-200 py-3 first:border-t-0 sm:grid-cols-[minmax(0,1fr)_auto]">
      <div className="min-w-0">
        <h3 className="text-sm font-semibold text-slate-900">{label}</h3>
        <p className="mt-1 text-sm text-slate-600" aria-live="polite">
          {metric ? comparisonText(metric) : loading ? "Đang tải…" : "Không tải được số liệu."}
        </p>
      </div>
      <p className="pt-0.5 text-right text-lg font-semibold tabular-nums text-slate-900" aria-label={value === null ? "Số liệu chưa khả dụng" : `${value} trong kỳ`}>
          {value ?? (metric || !loading ? "—" : <span aria-hidden="true" className="inline-block h-5 w-8 rounded bg-slate-100" />)}
      </p>
      {metric?.current.status === "available" && metric.previous.status === "available" && (
        <div aria-hidden="true" className="col-span-2 mt-2 grid gap-1.5">
          {[metric.current.value, metric.previous.value].map((count, index) => (
            <div key={index} className="h-2 rounded-full bg-slate-100">
              <div
                className={index === 0 ? "h-full rounded-full bg-teal-700" : "h-full rounded-full bg-slate-400"}
                style={{ width: `${(count / maximum) * 100}%` }}
              />
            </div>
          ))}
        </div>
      )}
    </li>
  );
}

export function OperationsActivitySummary({ activity, loading, range, periodControls }: OperationsActivitySummaryProps) {
  const rows = [
    { label: "Tài khoản mới", metric: activity?.newAccounts },
    { label: "Đăng ký sự kiện còn hiệu lực", metric: activity?.activeRegistrations },
    { label: "Báo cáo sự cố đã gửi", metric: activity?.incidentsSubmitted },
  ];
  const counts = rows.flatMap(({ metric }) =>
    metric?.current.status === "available" && metric.previous.status === "available"
      ? [metric.current.value, metric.previous.value] : [],
  );
  const maximum = Math.max(1, ...counts);
  const period = `${formatDate(range.from)} – ${formatDate(range.to)}`;

  return (
    <section aria-labelledby="operations-activity-heading" className="rounded-xl bg-white p-4 shadow-subtle sm:p-5">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-3 xl:flex-row xl:items-center xl:justify-between">
        <div>
          <h2 id="operations-activity-heading" className="text-base font-semibold text-slate-900">Hoạt động trong kỳ</h2>
          <p className="mt-1 text-sm text-slate-600">{period} · giờ Việt Nam (UTC+7)</p>
          <p className="text-sm text-slate-600">Số liệu theo ngày ghi nhận.</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {periodControls}
          {loading && <span role="status" className="text-sm text-slate-600">Đang tải…</span>}
        </div>
      </div>
      {counts.length > 0 && (
        <div className="mt-4 flex flex-wrap gap-4 text-xs font-medium text-slate-700">
          <span><span className="mr-2 inline-block h-2 w-5 rounded bg-teal-700" />Kỳ đã chọn</span>
          <span><span className="mr-2 inline-block h-2 w-5 rounded bg-slate-400" />Kỳ liền trước</span>
        </div>
      )}
      <ul className="mt-3 grid grid-cols-1 gap-x-4 sm:grid-cols-2 xl:grid-cols-3">
        {rows.map(({ label, metric }) => (
          <ActivityRow key={label} label={label} metric={metric ?? null} loading={loading} maximum={maximum} />
        ))}
      </ul>
      {activity && (
        <details className="border-t border-slate-200 text-sm text-slate-700">
          <summary className="cursor-pointer py-3 font-medium text-teal-800">Xem bảng số liệu</summary>
          <table className="mb-3 w-full text-right tabular-nums">
            <caption className="sr-only">Hoạt động kỳ {period} và kỳ liền trước</caption>
            <thead>
              <tr>
                <th scope="col" className="text-left">Chỉ số</th>
                <th scope="col">Kỳ đã chọn</th>
                <th scope="col">Kỳ trước</th>
              </tr>
            </thead>
            <tbody>
              {rows.map(({ label, metric }) => (
                <tr key={label} className="border-t border-slate-100">
                  <th scope="row" className="py-2 text-left font-normal">{label}</th>
                  {[metric?.current, metric?.previous].map((item, index) => (
                    <td key={index} className="pl-2">
                      {item?.status === "available" ? item.value.toLocaleString("vi-VN") : "Chưa có số liệu"}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </details>
      )}
      <OperationsMetricInfo label="hoạt động trong kỳ">
        Tài khoản và báo cáo sự cố được tính theo ngày tạo. Đăng ký được tính theo ngày ghi nhận và chỉ gồm trạng thái đã đăng ký. Kỳ trước có cùng số ngày; so sánh này không thể hiện lịch sử chuyển trạng thái.
      </OperationsMetricInfo>
    </section>
  );
}
