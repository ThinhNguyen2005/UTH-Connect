import "server-only";

import type { MonitoringDays, MonitoringMetric, MonitoringSection, MonitoringTrend } from "./model";

const API_ROOT = "https://bigquery.googleapis.com/bigquery/v2";
const STABILITY_TIME_ZONE = "UTC";
const PERFORMANCE_TIME_ZONE = "America/Los_Angeles";
const MAXIMUM_BYTES_BILLED = "1000000000";
const REQUEST_TIMEOUT_MS = 12_000;
const JOB_TIMEOUT_MS = "10000";
type BqRow = { f?: { v?: unknown }[] };
type QueryResponse = {
  jobComplete?: boolean;
  jobReference?: { jobId?: string; location?: string };
  schema?: { fields?: { name?: string }[] };
  rows?: BqRow[];
  totalRows?: string;
  pageToken?: string;
  errors?: { reason?: string }[];
  error?: { errors?: { reason?: string }[] };
};

type ViewConfig = { project: string; dataset: string; view: string; location: string };
type ParsedResult = {
  complete: boolean;
  dataThrough: string | null;
  metrics: MonitoringMetric[];
  trend: MonitoringTrend[];
};
type DailyMetricRow = { date: string; complete: boolean; fatal: number | null; anrs: number | null; sums: number[] | null };

function average(sum: number | undefined, count: number | undefined, divisor: number): number | null {
  return sum !== undefined && count !== undefined && count > 0 ? sum / count / divisor : null;
}

let queryInFlight = false;
let unfinishedJob: { jobId: string; location: string } | null = null;

function makeSection(state: MonitoringSection["state"], fetchedAt: string | null): MonitoringSection {
  return { state, fetchedAt, metrics: [], groups: [] };
}

function configuredView(env: NodeJS.ProcessEnv, name: string): ViewConfig | null {
  const project = env.OBSERVABILITY_BQ_PROJECT;
  const location = env.OBSERVABILITY_BQ_LOCATION;
  const qualifiedView = env[name];
  if (!project || !location || !qualifiedView) return null;
  if (!/^[a-z][a-z0-9-]{4,28}[a-z0-9]$/.test(project)) return null;
  if (!/^[A-Za-z0-9-]{1,32}$/.test(location)) return null;
  const parts = qualifiedView.split(".");
  if (parts.length !== 3 || parts[0] !== project) return null;
  if (!/^[A-Za-z0-9_]{1,1024}$/.test(parts[1]) || !/^[A-Za-z0-9_]{1,1024}$/.test(parts[2])) return null;
  return { project, dataset: parts[1], view: parts[2], location };
}

function dayInTimeZone(date: Date, timeZone: string): string {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(date);
  const value = (kind: string) => parts.find(part => part.type === kind)?.value;
  const year = value("year");
  const month = value("month");
  const day = value("day");
  if (!year || !month || !day) throw new Error("Could not determine the monitoring date range.");
  return `${year}-${month}-${day}`;
}

function dateRange(days: MonitoringDays, now: Date, timeZone: string): { start: string; end: string } {
  const today = dayInTimeZone(now, timeZone);
  const [year, month, day] = today.split("-").map(Number);
  const endDate = new Date(Date.UTC(year, month - 1, day - 1));
  const startDate = new Date(Date.UTC(year, month - 1, day - days));
  return {
    start: startDate.toISOString().slice(0, 10),
    end: endDate.toISOString().slice(0, 10),
  };
}

function queryFor(view: ViewConfig, kind: "stability" | "performance"): string {
  const relation = `\`${view.project}.${view.dataset}.${view.view}\``;
  const metrics = kind === "stability"
    ? "fatal_crash_count, anr_count"
    : "startup_sample_count, startup_duration_us_sum, network_response_sample_count, network_response_duration_us_sum, network_response_code_count, network_success_response_count";
  return `SELECT report_date, source_complete, ${metrics}
    FROM ${relation}
    WHERE report_date BETWEEN @start_date AND @end_date
    ORDER BY report_date ASC
    LIMIT 91`;
}

function integer(value: unknown): number | null {
  if (typeof value === "number") return Number.isSafeInteger(value) && value >= 0 ? value : null;
  if (typeof value !== "string" || !/^\d+$/.test(value)) return null;
  const parsed = Number(value);
  return Number.isSafeInteger(parsed) ? parsed : null;
}

function nullableInteger(value: unknown): number | null | undefined {
  if (value === null || value === undefined) return null;
  return integer(value) ?? undefined;
}

function dateValue(value: unknown): string | null {
  if (typeof value !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return null;
  const parsed = new Date(`${value}T00:00:00Z`);
  return Number.isNaN(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== value ? null : value;
}

function fields(row: BqRow, schema: QueryResponse["schema"]): Record<string, unknown> | null {
  const names = schema?.fields?.map(field => field.name);
  if (!names || !row.f || names.length !== row.f.length || names.some(name => !name)) return null;
  return Object.fromEntries(names.map((name, index) => [name, row.f?.[index]?.v]));
}

function parseResult(
  response: QueryResponse,
  days: MonitoringDays,
  kind: "stability" | "performance",
  startDate: string,
  endDate: string,
): ParsedResult | null {
  const rowCount = response.rows?.length ?? 0;
  if (response.jobComplete !== true || !response.schema?.fields || rowCount > days || response.pageToken) return null;
  if (response.totalRows !== undefined && response.totalRows !== String(rowCount)) return null;
  const records = (response.rows ?? []).map(row => fields(row, response.schema));
  const validRecords = records.filter((row): row is Record<string, unknown> => row !== null);
  if (validRecords.length !== records.length) return null;
  const daily = validRecords.map((row): DailyMetricRow | null => {
    const date = dateValue(row.report_date);
    const complete = row.source_complete === true || row.source_complete === "true";
    if (!date || date < startDate || date > endDate) return null;
    if (kind === "stability") {
      if (!complete) return { date, complete, fatal: null, anrs: null, sums: null };
      const fatal = nullableInteger(row.fatal_crash_count);
      const anrs = nullableInteger(row.anr_count);
      if (fatal === undefined || anrs === undefined || fatal === null || anrs === null) return null;
      return { date, complete, fatal, anrs, sums: null };
    }
    if (!complete) return { date, complete, fatal: null, anrs: null, sums: null };
    const values = ["startup_sample_count", "startup_duration_us_sum", "network_response_sample_count", "network_response_duration_us_sum", "network_response_code_count", "network_success_response_count"].map(key => nullableInteger(row[key]));
    if (values.some(value => value === undefined)) return null;
    if (values.some(value => value === null)) return null;
    const sums = values.map(value => value ?? 0);
    if (sums[5] > sums[4]) return null;
    return { date, complete, fatal: null, anrs: null, sums };
  });
  const validDaily = daily.filter((row): row is DailyMetricRow => row !== null);
  if (validDaily.length !== daily.length) return null;
  if (new Set(validDaily.map(row => row.date)).size !== validDaily.length) return null;
  const byDate = new Map(validDaily.map(row => [row.date, row]));
  const completeRows = validDaily.filter(row => row.complete);
  const latest = completeRows.at(-1)?.date ?? null;
  const complete = validDaily.length === days && completeRows.length === days;
  const trend: MonitoringTrend[] = [];
  const date = new Date(`${startDate}T00:00:00Z`);
  const end = new Date(`${endDate}T00:00:00Z`);
  while (date <= end) {
    const key = date.toISOString().slice(0, 10);
    const point = byDate.get(key);
    if (kind === "stability") {
      trend.push({ date: key, metrics: [
        { label: "Sự cố dừng ứng dụng", value: point?.complete ? point.fatal : null, unit: "count" },
        { label: "ANR", value: point?.complete ? point.anrs : null, unit: "count" },
      ] });
    } else {
      const values = point?.complete ? point.sums : null;
      trend.push({ date: key, metrics: [
        { label: "Thời gian khởi động TB", value: average(values?.[1], values?.[0], 1_000_000), unit: "seconds" },
        { label: "Độ trễ mạng TB", value: average(values?.[3], values?.[2], 1_000), unit: "ms" },
        { label: "Phản hồi thành công", value: average(values?.[5], values?.[4], 0.01), unit: "percent" },
      ] });
    }
    date.setUTCDate(date.getUTCDate() + 1);
  }
  if (kind === "stability") {
    const fatal = completeRows.reduce((total, row) => total + (row.fatal ?? 0), 0);
    const anrs = completeRows.reduce((total, row) => total + (row.anrs ?? 0), 0);
    return { complete, dataThrough: latest, trend, metrics: [
      { label: "Sự cố dừng ứng dụng", value: completeRows.length ? fatal : null, unit: "count" },
      { label: "ANR", value: completeRows.length ? anrs : null, unit: "count" },
    ] };
  }
  const totals = [0, 0, 0, 0, 0, 0];
  for (const row of completeRows) row.sums?.forEach((value, index) => { totals[index] += value; });
  return { complete, dataThrough: latest, trend, metrics: [
    { label: "Thời gian khởi động TB", value: average(totals[1], totals[0], 1_000_000), unit: "seconds" },
    { label: "Độ trễ mạng TB", value: average(totals[3], totals[2], 1_000), unit: "ms" },
    { label: "Phản hồi thành công", value: average(totals[5], totals[4], 0.01), unit: "percent" },
    { label: "Mẫu yêu cầu có thời lượng", value: totals[2], unit: "count" },
  ] };
}

function reasons(response: QueryResponse): string[] {
  return [...(response.errors ?? []), ...(response.error?.errors ?? [])]
    .map(error => error.reason ?? "");
}

async function fetchJson(url: string, init: RequestInit): Promise<Response> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
  try {
    return await fetch(url, { ...init, cache: "no-store", redirect: "error", signal: controller.signal });
  } finally {
    clearTimeout(timeout);
  }
}

async function clearFinishedJob(project: string, token: string): Promise<boolean> {
  if (!unfinishedJob) return true;
  try {
    const url = `${API_ROOT}/projects/${encodeURIComponent(project)}/jobs/${encodeURIComponent(unfinishedJob.jobId)}?location=${encodeURIComponent(unfinishedJob.location)}`;
    const response = await fetchJson(url, { headers: { Authorization: `Bearer ${token}` } });
    if (!response.ok) return false;
    const job = await response.json() as { status?: { state?: string } };
    if (job.status?.state === "DONE") unfinishedJob = null;
  } catch {
    return false;
  }
  return unfinishedJob === null;
}

async function cancelJob(project: string, job: { jobId: string; location: string }, token: string): Promise<void> {
  unfinishedJob = job;
  const url = `${API_ROOT}/projects/${encodeURIComponent(project)}/jobs/${encodeURIComponent(job.jobId)}/cancel?location=${encodeURIComponent(job.location)}`;
  try {
    const response = await fetchJson(url, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
    });
    if (response.ok) {
      const result = await response.json() as { job?: { status?: { state?: string } }; status?: { state?: string } };
      if ((result.job?.status?.state ?? result.status?.state) === "DONE") unfinishedJob = null;
    }
  } catch {
    // Keep the job reference and block further work until its state can be checked.
  }
}

async function runQuery(
  view: ViewConfig,
  kind: "stability" | "performance",
  days: MonitoringDays,
  token: string,
): Promise<{ status: "ok"; result: ParsedResult } | { status: "quota" | "error" | "missing_export" }> {
  if (queryInFlight) return { status: "quota" };
  queryInFlight = true;
  try {
    if (!(await clearFinishedJob(view.project, token))) return { status: "quota" };
    const timeZone = kind === "stability" ? STABILITY_TIME_ZONE : PERFORMANCE_TIME_ZONE;
    const range = dateRange(days, new Date(), timeZone);
    const url = `${API_ROOT}/projects/${encodeURIComponent(view.project)}/queries`;
    const response = await fetchJson(url, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        query: queryFor(view, kind),
        useLegacySql: false,
        parameterMode: "NAMED",
        queryParameters: [
          { name: "start_date", parameterType: { type: "DATE" }, parameterValue: { value: range.start } },
          { name: "end_date", parameterType: { type: "DATE" }, parameterValue: { value: range.end } },
        ],
        location: view.location,
        useQueryCache: true,
        maxResults: 91,
        maximumBytesBilled: MAXIMUM_BYTES_BILLED,
        timeoutMs: 10_000,
        jobTimeoutMs: JOB_TIMEOUT_MS,
        jobCreationMode: "JOB_CREATION_OPTIONAL",
      }),
    });
    const body = await response.json() as QueryResponse;
    if (!response.ok) {
      const errorReasons = reasons(body);
    if (errorReasons.some(reason => /notFound|tableNotFound/i.test(reason))) return { status: "missing_export" };
      return { status: errorReasons.some(reason => /quota|billingTierLimitExceeded/i.test(reason)) ? "quota" : "error" };
    }
    if (body.jobComplete !== true) {
      const jobId = body.jobReference?.jobId;
      if (jobId) await cancelJob(view.project, { jobId, location: body.jobReference?.location ?? view.location }, token);
      return { status: "quota" };
    }
    if ((body.rows?.length ?? 0) > days) return { status: "error" };
    const result = parseResult(body, days, kind, range.start, range.end);
    return result ? { status: "ok", result } : { status: "error" };
  } catch {
    return { status: "error" };
  } finally {
    queryInFlight = false;
  }
}

function sectionFrom(
  outcome: Awaited<ReturnType<typeof runQuery>>,
  fetchedAt: string,
  kind: "stability" | "performance",
): MonitoringSection {
  if (outcome.status !== "ok") {
    const section = makeSection(outcome.status === "missing_export" ? "unavailable" : outcome.status, fetchedAt);
    if (outcome.status === "missing_export") section.unavailableReason = "missing_export";
    return section;
  }
  const { result } = outcome;
  if (!result.dataThrough) return makeSection("unavailable", fetchedAt);
  const hasObservedMetrics = result.metrics.some(metric => metric.value !== null &&
    (metric.label !== "Mẫu yêu cầu có thời lượng" || metric.value > 0));
  const section: MonitoringSection = {
    state: result.complete && !hasObservedMetrics ? "empty" : "ready",
    fetchedAt,
    dataThrough: result.dataThrough,
    timezone: kind === "stability" ? STABILITY_TIME_ZONE : PERFORMANCE_TIME_ZONE,
    limited: !result.complete || kind === "performance",
    metrics: result.metrics,
    trend: result.trend,
    groups: [],
  };
  return section;
}

export async function loadBigQuerySections(
  days: MonitoringDays,
  getAccessToken: () => Promise<string>,
): Promise<{ stability: MonitoringSection; performance: MonitoringSection }> {
  const now = new Date().toISOString();
  const stabilityView = configuredView(process.env, "OBSERVABILITY_BQ_STABILITY_VIEW");
  const performanceView = configuredView(process.env, "OBSERVABILITY_BQ_PERFORMANCE_VIEW");
  if (!stabilityView && !performanceView) {
    return {
      stability: { ...makeSection("unavailable", null), unavailableReason: "not_configured" },
      performance: { ...makeSection("unavailable", null), unavailableReason: "not_configured" },
    };
  }

  let token: string;
  try {
    token = await getAccessToken();
  } catch {
    return { stability: makeSection("error", now), performance: makeSection("error", now) };
  }
  if (typeof token !== "string" || token.trim().length < 10) {
    return { stability: makeSection("error", now), performance: makeSection("error", now) };
  }

  const stability = stabilityView
    ? sectionFrom(await runQuery(stabilityView, "stability", days, token), now, "stability")
    : { ...makeSection("unavailable", null), unavailableReason: "not_configured" as const };
  const performance = performanceView
    ? sectionFrom(await runQuery(performanceView, "performance", days, token), now, "performance")
    : { ...makeSection("unavailable", null), unavailableReason: "not_configured" as const };
  return { stability, performance };
}
