import { useState } from "react";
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
  const percent = metric.previous.value > 0
    ? " (" + (Math.abs(difference) / metric.previous.value).toLocaleString("vi-VN", { style: "percent", maximumFractionDigits: 1 }) + ")" : "";
  return `${direction} ${Math.abs(difference).toLocaleString("vi-VN")}${percent} · kỳ trước ${metric.previous.value.toLocaleString("vi-VN")}`;
}

const tones = ["#0f766e", "#0f5fc2", "#b45309"];

function line(values: number[], top: number) {
  return values.map((v, i) => `${1000 * i / Math.max(1, values.length - 1)},${200 - v / top * 200}`).join(" ");
}

function Trend({ rows, range }: {
  rows: { label: string; metric?: OperationsPeriodMetric }[];
  range: OperationsDateRange;
}) {
  const [step, setStep] = useState(1);
  const [cursor, setCursor] = useState<number | null>(null);
  const days = 1 + (Date.parse(range.to) - Date.parse(range.from)) / 86400000;
  const series = rows.flatMap(({ label, metric }, index) => {
    const daily = metric?.current.daily;
    if (!daily || daily.length !== days) return [];
    const values = Array<number>(Math.ceil(days / step)).fill(0);
    daily.forEach((v, i) => { values[Math.floor(i / step)] += v; });
    return [{ label, values, color: tones[index] }];
  });
  if (!series.length) return <p className="my-4 text-sm text-slate-600">Chưa đủ dữ liệu theo ngày để vẽ xu hướng.</p>;
  const n = series[0].values.length;
  const top = Math.max(2, Math.ceil(Math.max(...series.flatMap(s => s.values)) / 2) * 2);
  const date = (day: number) => new Date(Date.parse(range.from) + day * 86400000).toLocaleDateString("vi-VN", { timeZone: "UTC" });
  const at = cursor === null ? null : Math.min(cursor, n - 1);
  const x = at === null ? 0 : 100 * at / Math.max(1, n - 1);
  return (
    <div className="my-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap gap-4 text-sm font-medium text-slate-700">
          {series.map(s => <span key={s.label}><span className="mr-2 inline-block h-3 w-3 rounded-full" style={{ background: s.color }} />{s.label}</span>)}
        </div>
        <select aria-label="Gộp số liệu" className="rounded-lg border px-3 py-2 text-sm" value={step}
          onChange={e => { setStep(Number(e.target.value)); setCursor(null); }}>
          <option value={1}>Theo ngày</option>
          <option value={7}>Mỗi 7 ngày</option>
          <option value={30}>Mỗi 30 ngày</option>
        </select>
      </div>
      {series.length < rows.length && <p className="mt-2 text-sm text-amber-800">Chỉ vẽ các chỉ số có đủ dữ liệu từng ngày.</p>}
      {n === 1 ? <p className="mt-4 text-sm">Chọn khoảng dài hơn hoặc nhóm nhỏ hơn để xem xu hướng.</p> : (
        <>
          <div className="relative focus-within:ring-2 focus-within:ring-teal-700 ml-10 mr-2 mt-7 h-48 sm:h-64">
            {[top, top / 2, 0].map(v => (
              <div key={v} className="absolute w-full border-t border-dashed border-slate-200" style={{ bottom: 100 * v / top + "%" }}>
                <span className="absolute right-full -translate-y-1/2 pr-2 text-xs text-slate-500">{v}</span>
              </div>
            ))}
            <svg aria-hidden="true" viewBox="0 0 1000 200" preserveAspectRatio="none" className="absolute h-full w-full overflow-visible">
              {series.map(s => <polyline key={s.label} points={line(s.values, top)} fill="none" stroke={s.color} strokeLinejoin="round" strokeWidth="3" vectorEffect="non-scaling-stroke" />)}
            </svg>
            {at !== null && (
              <div className="pointer-events-none absolute inset-y-0 border-l border-slate-400" style={{ left: x + "%" }}>
                {series.map(s => <span key={s.label} className="absolute -left-1.5 h-3 w-3 translate-y-1/2 rounded-full border-2 border-white" style={{ bottom: 100 * s.values[at] / top + "%", background: s.color }} />)}
              </div>
            )}
            {at !== null && (
              <div className="pointer-events-none absolute top-1 z-10 w-48 max-w-full rounded-xl bg-slate-950 p-3 text-xs text-white shadow-lg"
                style={x > 50 ? { right: Math.min(100 - x, 15) + "%" } : { left: Math.min(x, 15) + "%" }}>
                <strong>{date(at * step)}{step > 1 && " – " + date(Math.min(days, (at + 1) * step) - 1)}</strong>
                {series.map(s => <p className="mt-2" key={s.label}>{s.label} · {s.values[at]}</p>)}
              </div>
            )}
            <input type="range" min={0} max={n - 1} value={at ?? n - 1}
              aria-label="Xem số liệu theo mốc thời gian"
              aria-valuetext={[date((at ?? n - 1) * step), ...series.map(s => s.label + " " + s.values[at ?? n - 1])].join(", ")}
              onChange={e => setCursor(Number(e.target.value))}
              onPointerMove={e => {
                const rect = e.currentTarget.getBoundingClientRect();
                setCursor(Math.max(0, Math.round((e.clientX - rect.left) / rect.width * (n - 1))));
              }}
              onFocus={() => setCursor(n - 1)} onBlur={() => setCursor(null)}
              onPointerLeave={() => setCursor(null)}
              className="absolute inset-0 h-full w-full cursor-crosshair opacity-0" />
          </div>
          <div className="ml-10 mt-3 flex justify-between text-xs text-slate-500">
            <span>{date(0)}</span>{days > 3 && <span className="hidden sm:block">{date(Math.floor(days / 2))}</span>}<span>{date(days - 1)}</span>
          </div>
        </>
      )}
    </div>
  );
}

function ActivityRow({ label, metric, loading, maximum }: { maximum: number; label: string; metric: OperationsPeriodMetric | null; loading: boolean }) {
  const value = metric?.current.status === "available" ? metric.current.value.toLocaleString("vi-VN") : null;

  return (
    <li className="grid grid-cols-[minmax(0,1fr)_auto] items-start gap-x-4 gap-y-1 rounded-lg border border-slate-200/80 bg-slate-50/70 p-4 sm:grid-cols-[minmax(0,1fr)_auto]">
      <div className="min-w-0">
        <h3 className="text-sm font-semibold text-slate-900">{label}</h3>
        <p className="mt-1 text-sm text-slate-600" aria-live="polite">
          {metric ? comparisonText(metric) : loading ? "Đang tải…" : "Không tải được số liệu."}
        </p>
      </div>
      <p className="pt-0.5 text-right text-2xl font-bold tabular-nums text-slate-900" aria-label={value === null ? "Số liệu chưa khả dụng" : `${value} trong kỳ`}>
          {value ?? (metric || !loading ? "—" : <span aria-hidden="true" className="inline-block h-5 w-8 rounded bg-slate-100" />)}
      </p>
      {metric?.current.daily && metric.current.daily.length > 1 && (
        <svg aria-hidden="true" className="col-span-2 my-2 h-8 w-full overflow-visible" viewBox="0 0 1000 200" preserveAspectRatio="none">
          <polyline points={line(metric.current.daily, Math.max(1, ...metric.current.daily))} stroke="#0f766e" fill="none" strokeWidth="2" vectorEffect="non-scaling-stroke" />
        </svg>
      )}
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
    <section aria-labelledby="operations-activity-heading" className="rounded-xl border border-slate-200 bg-white p-4 shadow-subtle sm:p-5">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-3 xl:flex-row xl:items-center xl:justify-between">
        <div>
          <h2 id="operations-activity-heading" className="text-lg font-bold text-slate-900">Hoạt động trong kỳ</h2>
          <p className="mt-1 text-sm text-slate-600">{period} · giờ Việt Nam (UTC+7)</p>
          <p className="text-sm text-slate-600">Số liệu theo ngày ghi nhận.</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {periodControls}
          {loading && <span role="status" className="text-sm text-slate-600">Đang tải…</span>}
        </div>
      </div>
      {activity && <Trend key={period} rows={rows} range={range} />}
      {counts.length > 0 && (
        <div className="mt-4 flex flex-wrap gap-4 text-xs font-medium text-slate-700">
          <span><span className="mr-2 inline-block h-2 w-5 rounded bg-teal-700" />Kỳ đã chọn</span>
          <span><span className="mr-2 inline-block h-2 w-5 rounded bg-slate-400" />Kỳ liền trước</span>
        </div>
      )}
      <ul className="mt-3 grid grid-cols-1 gap-3 md:grid-cols-3">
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
