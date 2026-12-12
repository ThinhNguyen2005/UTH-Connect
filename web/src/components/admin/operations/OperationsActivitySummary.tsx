import type { OperationsPeriodMetric, OperationsDateRange } from "@/utils/operationsDashboard";

interface OperationsActivitySummaryProps {
  activity: {
    newAccounts: OperationsPeriodMetric;
    activeRegistrations: OperationsPeriodMetric;
    incidentsSubmitted: OperationsPeriodMetric;
  } | null;
  loading: boolean;
  range: OperationsDateRange;
}

const BUSINESS_TIME_ZONE = "Asia/Ho_Chi_Minh";

function formatDate(value: string): string {
  return new Intl.DateTimeFormat("vi-VN", {
    day: "numeric",
    month: "numeric",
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

function ActivityRow({ label, note, metric }: { label: string; note: string; metric: OperationsPeriodMetric | null }) {
  const value = metric?.current.status === "available" ? metric.current.value.toLocaleString("vi-VN") : null;

  return (
    <li className="grid grid-cols-[minmax(0,1fr)_auto] items-start gap-x-4 gap-y-1 border-t border-slate-200 py-3 first:border-t-0 sm:grid-cols-[minmax(0,1fr)_auto]">
      <div className="min-w-0">
        <h3 className="text-sm font-semibold text-slate-900">{label}</h3>
        <p className="mt-1 text-sm leading-5 text-slate-600">{note}</p>
        <p className="mt-1 text-sm text-slate-600" aria-live="polite">
          {metric ? comparisonText(metric) : "Đang tải số liệu kỳ trước…"}
        </p>
      </div>
      <p className="pt-0.5 text-right text-lg font-semibold tabular-nums text-slate-900" aria-label={value === null ? "Số liệu chưa khả dụng" : `${value} trong kỳ`}>
          {value ?? (metric ? "—" : <span aria-hidden="true" className="inline-block h-5 w-8 rounded bg-slate-100" />)}
      </p>
    </li>
  );
}

export function OperationsActivitySummary({ activity, loading, range }: OperationsActivitySummaryProps) {
  const displayActivity = loading && activity === null ? null : activity;
  const period = `${formatDate(range.from)} – ${formatDate(range.to)}`;

  return (
    <section aria-labelledby="operations-activity-heading" className="rounded-xl bg-white p-4 shadow-subtle sm:p-5">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h2 id="operations-activity-heading" className="text-base font-semibold text-slate-900">Hoạt động trong kỳ</h2>
          <p className="mt-1 text-sm text-slate-600">{period} · giờ Việt Nam (UTC+7)</p>
        </div>
        {loading && <span role="status" className="text-sm text-slate-600">Đang tải hoạt động…</span>}
      </div>
      <ul className="mt-4">
        <ActivityRow label="Tài khoản mới" note="Hồ sơ tạo trong khoảng thời gian đã chọn." metric={displayActivity?.newAccounts ?? null} />
        <ActivityRow label="Đăng ký sự kiện còn hiệu lực" note="Đăng ký có ngày ghi nhận trong kỳ và hiện vẫn ở trạng thái đã đăng ký." metric={displayActivity?.activeRegistrations ?? null} />
        <ActivityRow label="Báo cáo sự cố đã gửi" note="Báo cáo được tạo trong kỳ, gồm cả mục đã xử lý." metric={displayActivity?.incidentsSubmitted ?? null} />
      </ul>
      <p className="mt-2 text-sm leading-5 text-slate-600">So sánh với khoảng thời gian liền trước có cùng số ngày. Các số liệu này không phải biểu đồ lịch sử trạng thái.</p>
    </section>
  );
}
