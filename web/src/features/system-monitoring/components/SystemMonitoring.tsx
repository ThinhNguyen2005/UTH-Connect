"use client";

import { useCallback, useEffect, useState } from "react";
import { useGetIdentity } from "@refinedev/core";
import { AlertCircle, CheckCircle2, Clock3, ExternalLink, RefreshCw } from "lucide-react";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { AdminBriefingCard } from "@/features/admin-briefing/components/AdminBriefingCard";
import type {
  MonitoringDays,
  MonitoringMetric,
  MonitoringReport,
  MonitoringSection,
} from "@/features/system-monitoring/model";

type LoadState = "loading" | "ready" | "forbidden" | "quota" | "error";

const periods: MonitoringDays[] = [7, 30, 90];
const sources = {
  analytics: "Google Analytics 4",
  stability: "Firebase Crashlytics",
  performance: "Firebase Performance Monitoring",
} as const;

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

function isMetric(value: unknown): value is MonitoringMetric {
  return isRecord(value) && typeof value.label === "string" &&
    (typeof value.value === "number" || value.value === null) &&
    ["count", "seconds", "ms", "percent"].includes(String(value.unit));
}

function isSection(value: unknown): value is MonitoringSection {
  if (!isRecord(value)) return false;
  const states = ["ready", "empty", "unavailable", "error", "quota"];
  return states.includes(String(value.state)) &&
    (typeof value.fetchedAt === "string" || value.fetchedAt === null) &&
    (value.dataThrough === undefined || typeof value.dataThrough === "string" || value.dataThrough === null) &&
    (value.timezone === undefined || typeof value.timezone === "string") &&
    (value.stale === undefined || typeof value.stale === "boolean") &&
    (value.staleReason === undefined || ["error", "quota", "unavailable"].includes(String(value.staleReason))) &&
    (value.unavailableReason === undefined || ["not_configured", "missing_export"].includes(String(value.unavailableReason))) &&
    (value.trend === undefined || (Array.isArray(value.trend) && value.trend.length <= 90 && value.trend.every(point =>
      isRecord(point) && typeof point.date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(point.date) &&
      Array.isArray(point.metrics) && point.metrics.every(isMetric)
    ))) &&
    (value.limited === undefined || typeof value.limited === "boolean") &&
    Array.isArray(value.metrics) && value.metrics.every(isMetric) &&
    Array.isArray(value.groups) && value.groups.every((group) =>
      isRecord(group) && typeof group.label === "string" && Array.isArray(group.rows) &&
      group.rows.every((row) => isRecord(row) && typeof row.label === "string" && typeof row.value === "number")
    );
}

function isReport(value: unknown, days: MonitoringDays): value is MonitoringReport {
  return isRecord(value) && value.days === days && isSection(value.analytics) &&
    isSection(value.stability) && isSection(value.performance) &&
    (typeof value.firebaseConsoleUrl === "string" || value.firebaseConsoleUrl === null);
}

function safeConsoleUrl(value: string | null) {
  if (!value) return null;
  try {
    const url = new URL(value);
    return url.protocol === "https:" && !url.username && !url.password && !url.port &&
      ["console.firebase.google.com", "analytics.google.com", "console.cloud.google.com"].includes(url.hostname)
      ? url.toString()
      : null;
  } catch {
    return null;
  }
}

function formatMetric(metric: MonitoringMetric) {
  if (metric.value === null) return "Chưa có dữ liệu";
  const value = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 }).format(metric.value);
  if (metric.unit === "percent") return `${value}%`;
  if (metric.unit === "seconds") return `${value} giây`;
  if (metric.unit === "ms") return `${value} ms`;
  return value;
}

function formatDate(value: string | null, timezone?: string) {
  if (!value) return "Chưa có thời điểm cập nhật";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "Thời điểm cập nhật không hợp lệ";
  try {
    return new Intl.DateTimeFormat("vi-VN", {
      dateStyle: "medium",
      timeStyle: "short",
      ...(timezone ? { timeZone: timezone } : {}),
    }).format(date);
  } catch {
    return "Múi giờ nguồn không hợp lệ";
  }
}

function formatCutoff(value: string | null, timezone?: string) {
  if (!value) return "Chưa có mốc dữ liệu";
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return formatDate(value, timezone);
  const date = new Date(`${value}T00:00:00Z`);
  if (Number.isNaN(date.getTime())) return "Mốc dữ liệu không hợp lệ";
  return new Intl.DateTimeFormat("vi-VN", { dateStyle: "medium", timeZone: "UTC" }).format(date);
}

function sectionStatus(section: MonitoringSection) {
  if (section.stale) {
    if (section.staleReason === "quota") return "Dữ liệu cũ · nguồn chạm hạn mức";
    if (section.staleReason === "unavailable") return "Dữ liệu cũ · nguồn chưa khả dụng";
    if (section.staleReason === "error") return "Dữ liệu cũ · nguồn gặp lỗi";
    return "Dữ liệu đã cũ";
  }
  switch (section.state) {
    case "ready": return "Đã có dữ liệu";
    case "empty": return "Chưa có dữ liệu trong khoảng này";
    case "unavailable": return "Nguồn dữ liệu chưa khả dụng";
    case "error": return "Không tải được dữ liệu nguồn";
    case "quota": return "Nguồn dữ liệu đã chạm hạn mức";
  }
}

function MetricRows({ metrics }: { metrics: MonitoringMetric[] }) {
  if (metrics.length === 0) {
    return <p className="py-4 text-sm text-slate-600">Nguồn chưa cung cấp chỉ số nào trong báo cáo này.</p>;
  }
  return (
    <dl className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
      {metrics.map((metric) => (
        <div key={metric.label} className="rounded-lg bg-slate-50 p-4">
          <dt className="text-sm text-slate-700">{metric.label}</dt>
          <dd className="mt-2 break-words text-xl font-semibold tabular-nums text-slate-900">
            {formatMetric(metric)}
          </dd>
        </div>
      ))}
    </dl>
  );
}

function TrendView({ trend }: { trend: NonNullable<MonitoringSection["trend"]> }) {
  if (trend.length === 0) return null;
  const labels = trend.flatMap(point => point.metrics.map(metric => metric.label))
    .filter((label, index, all) => all.indexOf(label) === index);
  const firstDate = formatCutoff(trend[0].date);
  const lastDate = formatCutoff(trend[trend.length - 1].date);

  return (
    <div className="mt-5 space-y-3" aria-label="Xu hướng theo ngày">
      <h3 className="text-sm font-semibold text-slate-800">
        Xu hướng theo ngày · {firstDate} – {lastDate}
      </h3>
      <p className="text-xs text-slate-600">Cột xám = chưa có dữ liệu; vạch teal = 0; cột cao hơn = giá trị lớn hơn.</p>
      <div className="space-y-3" aria-hidden="true">
        {labels.map(label => {
          const metrics = trend.map(point => point.metrics.find(metric => metric.label === label));
          const max = Math.max(0, ...metrics.flatMap(metric =>
            metric?.value !== null && metric?.value !== undefined ? [metric.value] : [],
          ));

          return (
            <div key={label}>
              <p className="mb-1 text-xs font-medium text-slate-700">{label}</p>
              <div className="flex h-8 items-end gap-px rounded bg-slate-50 px-1 py-1">
                {metrics.map((metric, index) => {
                  const value = metric?.value;
                  const height = value === 0 ? "1px" : value !== null && value !== undefined && max > 0
                    ? `${(value / max) * 100}%`
                    : undefined;
                  return (
                    <span
                      key={trend[index].date}
                      title={`${formatCutoff(trend[index].date)}: ${metric ? formatMetric(metric) : "Chưa có dữ liệu"}`}
                      className={`min-w-0 flex-1 rounded-t ${value === null || value === undefined ? "h-px bg-slate-200" : "bg-teal-700"}`}
                      style={height ? { height } : undefined}
                    />
                  );
                })}
              </div>
            </div>
          );
        })}
      </div>
      <details className="group rounded-md border border-slate-200">
        <summary className="flex min-h-11 cursor-pointer items-center px-3 py-2 text-sm font-semibold text-slate-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700">
          Xem giá trị từng ngày
        </summary>
        <div className="overflow-x-auto border-t border-slate-200">
          <table className="w-full min-w-max text-left text-sm">
            <caption className="sr-only">Giá trị theo ngày từ {firstDate} đến {lastDate}</caption>
            <thead className="bg-slate-50 text-slate-700">
              <tr>
                <th scope="col" className="px-3 py-2 font-semibold">Ngày</th>
                {labels.map(label => <th key={label} scope="col" className="px-3 py-2 font-semibold">{label}</th>)}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200">
              {trend.map(point => (
                <tr key={point.date}>
                  <th scope="row" className="whitespace-nowrap px-3 py-2 font-medium text-slate-800">{formatCutoff(point.date)}</th>
                  {labels.map(label => (
                    <td key={label} className="whitespace-nowrap px-3 py-2 tabular-nums text-slate-800">
                      {formatMetric(point.metrics.find(metric => metric.label === label) ?? { label, value: null, unit: "count" })}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </div>
  );
}

function MonitoringSectionView({
  id,
  title,
  source,
  section,
}: {
  id: string;
  title: string;
  source: string;
  section: MonitoringSection;
}) {
  const isProblem = section.state === "error" || section.state === "quota" || section.stale;
  const canDisplayMetrics = section.state === "ready" || section.stale === true;
  const showSuccess = section.state === "ready" && !section.stale;
  return (
    <section id={id} aria-labelledby={`${id}-title`} className="scroll-mt-24 rounded-xl border border-slate-200 bg-white p-4 sm:p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 id={`${id}-title`} className="text-base font-semibold text-slate-900">{title}</h2>
          <p className="mt-1 text-sm text-slate-600">{source}</p>
        </div>
        <span className={`inline-flex min-h-8 items-center gap-1.5 rounded-md px-2.5 text-sm font-medium ${isProblem ? "bg-amber-50 text-amber-900" : showSuccess ? "bg-teal-50 text-teal-900" : "bg-slate-100 text-slate-700"}`}>
          {isProblem ? <AlertCircle aria-hidden="true" className="h-4 w-4" /> : showSuccess ? <CheckCircle2 aria-hidden="true" className="h-4 w-4" /> : <Clock3 aria-hidden="true" className="h-4 w-4" />}
          {sectionStatus(section)}
        </span>
      </div>

      {section.state === "unavailable" && !section.stale && (
        <p className="mt-3 text-sm text-slate-600">
          {section.unavailableReason === "missing_export"
            ? "Không tìm thấy tài nguyên báo cáo BigQuery ở cấu hình hiện tại. Kiểm tra tên tài nguyên, vị trí và quyền truy cập."
            : section.unavailableReason === "not_configured"
              ? "Nguồn chưa được cấu hình cho môi trường này."
              : id === "monitoring-analytics"
            ? "Kiểm tra luồng Android, kết nối Google Cloud và quyền đọc GA4."
            : "Kiểm tra lịch xuất Firebase, dữ liệu tổng hợp và quyền đọc BigQuery."}
        </p>
      )}
      {section.limited && <p className="mt-3 text-sm text-amber-900">Nguồn có thể áp dụng lấy mẫu hoặc chưa xuất đủ dữ liệu.</p>}
      {section.state === "ready" && section.metrics.length === 0 && section.groups.length === 0 && (
        <p className="mt-3 text-sm text-slate-600">Nguồn không trả về chỉ số cho khoảng thời gian này.</p>
      )}

      {canDisplayMetrics && section.metrics.length > 0 && <div className="mt-3"><MetricRows metrics={section.metrics} /></div>}
      {canDisplayMetrics && section.trend && <TrendView trend={section.trend} />}

      {canDisplayMetrics && section.groups.map((group) => (
        <div key={group.label} className="mt-5">
          <h3 className="mb-2 text-sm font-semibold text-slate-800">{group.label}</h3>
          {group.rows.length === 0 ? (
            <p className="text-sm text-slate-600">Không có mục nào trong khoảng này.</p>
          ) : (
            <div className="rounded-md border border-slate-200">
              <table className="w-full table-fixed text-left text-sm">
                <thead className="bg-slate-50 text-slate-700">
                  <tr><th scope="col" className="w-3/4 px-3 py-2 font-semibold">Mục</th><th scope="col" className="w-1/4 px-3 py-2 text-right font-semibold">Số lượng</th></tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {group.rows.map((row) => (
                    <tr key={row.label}>
                      <th scope="row" className="break-words px-3 py-2.5 font-medium text-slate-800">{row.label}</th>
                      <td className="whitespace-nowrap px-3 py-2.5 text-right tabular-nums text-slate-800">{new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 }).format(row.value)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      ))}

      {(section.fetchedAt || section.dataThrough || section.timezone) && <dl className="mt-4 grid gap-x-6 gap-y-3 border-t border-slate-200 pt-3 text-sm sm:grid-cols-3">
        <div><dt className="text-slate-600">{section.state === "unavailable" || section.state === "error" || section.state === "quota" ? "Lần thử gần nhất" : "Cập nhật"}</dt><dd className="mt-0.5 text-slate-800"><Clock3 aria-hidden="true" className="mr-1 inline h-3.5 w-3.5" />{formatDate(section.fetchedAt, section.timezone)}</dd></div>
        <div><dt className="text-slate-600">Dữ liệu đến</dt><dd className="mt-0.5 text-slate-800">{formatCutoff(section.dataThrough ?? null, section.timezone)}</dd></div>
        <div><dt className="text-slate-600">Múi giờ nguồn</dt><dd className="mt-0.5 text-slate-800">{section.timezone || "Nguồn chưa cung cấp"}</dd></div>
      </dl>}
    </section>
  );
}

export function SystemMonitoring() {
  const { data: identity } = useGetIdentity<AppUserIdentity>();
  const authKey = `${identity?.id ?? ""}:${identity?.role ?? ""}`;
  const [days, setDays] = useState<MonitoringDays>(30);
  const [report, setReport] = useState<MonitoringReport | null>(null);
  const [reportContext, setReportContext] = useState<{ authKey: string; days: MonitoringDays } | null>(null);
  const [state, setState] = useState<LoadState>("loading");
  const [reload, setReload] = useState(0);

  const load = useCallback(async (signal: AbortSignal) => {
    setReport(null);
    setState("loading");
    try {
      const response = await fetch(`/api/admin/system-monitoring?days=${days}`, {
        method: "GET",
        cache: "no-store",
        headers: { Accept: "application/json" },
        signal,
      });
      if (response.status === 401 || response.status === 403) {
        setState("forbidden");
        return;
      }
      if (response.status === 429) {
        setState("quota");
        return;
      }
      if (!response.ok) {
        setState("error");
        return;
      }
      const payload: unknown = await response.json();
      if (!isReport(payload, days)) {
        setState("error");
        return;
      }
      setReport(payload);
      setReportContext({ authKey, days });
      setState("ready");
    } catch (error) {
      if (error instanceof DOMException && error.name === "AbortError") return;
      setState("error");
    }
  }, [authKey, days]);

  const refresh = () => {
    setReport(null);
    setState("loading");
    setReload((value) => value + 1);
  };

  useEffect(() => {
    const controller = new AbortController();
    void load(controller.signal);
    return () => controller.abort();
  }, [authKey, load, reload]);

  const currentReport = reportContext?.authKey === authKey && reportContext.days === days ? report : null;
  const visibleState = state === "ready" && !currentReport ? "loading" : state;
  const firebaseUrl = safeConsoleUrl(currentReport?.firebaseConsoleUrl ?? null);
  const sections = currentReport ? [currentReport.analytics, currentReport.stability, currentReport.performance] : [];
  const availableCount = sections.filter(section =>
    !section.stale && (section.state === "ready" || section.state === "empty")
  ).length;

  return (
    <div className="space-y-5">
      <header className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="admin-heading">Giám sát hệ thống</h1>
          <p className="mt-1 max-w-2xl text-sm leading-6 text-slate-600">Theo dõi ứng dụng Android. GA4 chỉ tính các ngày đã kết thúc.</p>
        </div>
        <div className="flex flex-wrap items-end gap-2">
          <fieldset>
            <legend className="mb-1 text-sm font-medium text-slate-700">Khoảng thời gian</legend>
            <div className="flex rounded-lg bg-slate-100 p-1" aria-label="Chọn khoảng thời gian">
              {periods.map((period) => (
                <button
                  key={period}
                  type="button"
                  aria-pressed={days === period}
                  onClick={() => {
                    if (period === days) return;
                    setReport(null);
                    setReportContext(null);
                    setState("loading");
                    setDays(period);
                  }}
                  className={`min-h-11 min-w-14 rounded-md px-3 text-sm font-semibold focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 ${days === period ? "bg-teal-700 text-white" : "text-slate-700 hover:bg-white/70"}`}
                >{period} ngày</button>
              ))}
            </div>
          </fieldset>
          <button type="button" onClick={refresh} disabled={state === "loading"} className="inline-flex min-h-11 items-center gap-2 rounded-lg border border-slate-300 bg-white px-3 text-sm font-semibold text-slate-800 hover:bg-slate-50 disabled:cursor-wait disabled:opacity-60 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700">
            <RefreshCw aria-hidden="true" className={`h-4 w-4 ${state === "loading" ? "animate-spin motion-reduce:animate-none" : ""}`} />
            Làm mới
          </button>
        </div>
      </header>

      {visibleState === "loading" && <p role="status" className="rounded-lg bg-slate-100 px-4 py-3 text-sm text-slate-700">Đang tải báo cáo…</p>}
      {visibleState === "forbidden" && <div role="alert" className="rounded-lg bg-amber-50 px-4 py-4 text-sm text-amber-950"><h2 className="font-semibold">Bạn chưa được cấp quyền xem dữ liệu giám sát.</h2><p className="mt-1">Không có số liệu nào được hiển thị.</p></div>}
      {visibleState === "quota" && <div role="alert" className="rounded-lg bg-amber-50 px-4 py-4 text-sm text-amber-950"><h2 className="font-semibold">Nguồn dữ liệu đang giới hạn yêu cầu.</h2><p className="mt-1">Hãy thử lại sau. Báo cáo cũ đã được xóa khỏi màn hình.</p></div>}
      {visibleState === "error" && <div role="alert" className="rounded-lg bg-red-50 px-4 py-4 text-sm text-red-900"><h2 className="font-semibold">Không tải được báo cáo giám sát.</h2><p className="mt-1">Kiểm tra kết nối hoặc quyền truy cập rồi thử lại.</p><button type="button" onClick={refresh} className="mt-2 min-h-11 rounded-md font-semibold underline underline-offset-2 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-900">Thử lại</button></div>}

      {visibleState === "ready" && currentReport && (
        <>
          <AdminBriefingCard
            scope="monitoring"
            days={currentReport.days}
            dataSignature={[
              currentReport.days,
              currentReport.analytics.state,
              currentReport.analytics.fetchedAt ?? "",
              currentReport.stability.state,
              currentReport.stability.fetchedAt ?? "",
              currentReport.performance.state,
              currentReport.performance.fetchedAt ?? "",
            ].join("|")}
          />
          <section id="monitoring-overview" aria-labelledby="monitoring-overview-title" className="scroll-mt-24 rounded-xl border border-slate-200 bg-white p-4 sm:p-5">
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <div>
                <h2 id="monitoring-overview-title" className="text-base font-semibold text-slate-900">Trạng thái kết nối</h2>
                <p className="mt-1 text-sm text-slate-600">{availableCount} trên 3 nguồn trả về báo cáo cho kỳ này.</p>
              </div>
              <p className="text-sm text-slate-600">Kỳ báo cáo · {currentReport.days} ngày</p>
            </div>
            <nav aria-label="Các phần giám sát" className="mt-4 grid gap-x-5 gap-y-1 border-t border-slate-200 pt-3 md:grid-cols-3">

              {(["analytics", "stability", "performance"] as const).map(key => (
                <a key={key} href={`#monitoring-${key}`} className="min-w-0 rounded-lg py-3 text-sm hover:bg-slate-50">
                  <span className="block font-semibold text-teal-800">{sources[key]}</span>
                  <span className="mt-1 block text-slate-600">{sectionStatus(currentReport[key])}</span>
                </a>
              ))}
            </nav>
          </section>

          <div className="space-y-4">
            <MonitoringSectionView id="monitoring-analytics" title="Phân tích sử dụng" source={sources.analytics} section={currentReport.analytics} />
            <MonitoringSectionView id="monitoring-stability" title="Độ ổn định ứng dụng" source={sources.stability} section={currentReport.stability} />
            <MonitoringSectionView id="monitoring-performance" title="Hiệu năng" source={sources.performance} section={currentReport.performance} />
          </div>

          <a href="#monitoring-overview" className="inline-flex min-h-11 items-center text-sm font-semibold text-teal-800">Về tổng quan nguồn</a>
          <footer className="flex flex-col justify-between gap-3 border-t border-slate-200 pt-3 sm:flex-row sm:items-center">
            <p className="text-sm text-slate-600">Mốc dữ liệu có thể khác nhau giữa các nguồn.</p>
            {firebaseUrl && <a href={firebaseUrl} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-11 items-center gap-2 text-sm font-semibold text-slate-900 underline underline-offset-4 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700">Mở Firebase Console <ExternalLink aria-hidden="true" className="h-4 w-4" /></a>}
          </footer>
        </>
      )}
    </div>
  );
}
