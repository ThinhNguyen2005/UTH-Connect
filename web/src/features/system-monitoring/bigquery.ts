import "server-only";

import type { MonitoringDays, MonitoringMetric, MonitoringSection } from "./model";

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
  errors?: { reason?: string }[];
  error?: { errors?: { reason?: string }[] };
};

type ViewConfig = { project: string; dataset: string; view: string; location: string };
type ParsedResult = {
  complete: boolean;
  dataThrough: string | null;
  metrics: MonitoringMetric[];
};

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
  const aggregates = kind === "stability"
    ? `
      SUM(IF(source_complete, fatal_crash_count, NULL)) AS fatal_crash_count,
      SUM(IF(source_complete, anr_count, NULL)) AS anr_count`
    : `
      SUM(IF(source_complete, startup_sample_count, NULL)) AS startup_sample_count,
      SUM(IF(source_complete, startup_duration_us_sum, NULL)) AS startup_duration_us_sum,
      SUM(IF(source_complete, network_response_sample_count, NULL)) AS network_response_sample_count,
      SUM(IF(source_complete, network_response_duration_us_sum, NULL)) AS network_response_duration_us_sum,
      SUM(IF(source_complete, network_response_code_count, NULL)) AS network_response_code_count,
      SUM(IF(source_complete, network_success_response_count, NULL)) AS network_success_response_count`;
  return `SELECT
    COUNT(*) AS daily_rows,
    COUNT(DISTINCT report_date) AS distinct_days,
    COUNTIF(source_complete) AS complete_days,
    MAX(IF(source_complete, report_date, NULL)) AS data_through,${aggregates}
  FROM ${relation}
  WHERE report_date BETWEEN @start_date AND @end_date`;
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
): ParsedResult | null {
  if (response.jobComplete !== true || !response.schema?.fields || response.rows?.length !== 1) return null;
  const row = fields(response.rows[0], response.schema);
  if (!row) return null;
  const rowCount = integer(row.daily_rows);
  const distinctDays = integer(row.distinct_days);
  const completeDays = integer(row.complete_days);
  const dataThrough = dateValue(row.data_through);
  if (rowCount === null || distinctDays === null || completeDays === null) return null;
  if (distinctDays !== rowCount || rowCount > days || completeDays > distinctDays) return null;
  if ((completeDays === 0) !== (dataThrough === null)) return null;
  const complete = rowCount === days && distinctDays === days && completeDays === days;

  if (kind === "stability") {
    const fatal = nullableInteger(row.fatal_crash_count);
    const anrs = nullableInteger(row.anr_count);
    if (fatal === undefined || anrs === undefined) return null;
    if (completeDays === 0 && (fatal !== null || anrs !== null)) return null;
    if (completeDays > 0 && (fatal === null || anrs === null)) return null;
    return {
      complete,
      dataThrough,
      metrics: [
        { label: "Sự cố dừng ứng dụng", value: fatal, unit: "count" },
        { label: "ANR", value: anrs, unit: "count" },
      ],
    };
  }

  const startupCount = nullableInteger(row.startup_sample_count);
  const startupSum = nullableInteger(row.startup_duration_us_sum);
  const networkCount = nullableInteger(row.network_response_sample_count);
  const networkSum = nullableInteger(row.network_response_duration_us_sum);
  const codeCount = nullableInteger(row.network_response_code_count);
  const successCount = nullableInteger(row.network_success_response_count);
  if ([startupCount, startupSum, networkCount, networkSum, codeCount, successCount].some(value => value === undefined)) return null;
  const sums = [startupCount, startupSum, networkCount, networkSum, codeCount, successCount];
  if (completeDays === 0 && sums.some(value => value !== null)) return null;
  if (completeDays > 0 && sums.some(value => value === null)) return null;
  if (completeDays === 0) {
    return {
      complete,
      dataThrough,
      metrics: [
        { label: "Thời gian khởi động TB", value: null, unit: "seconds" },
        { label: "Độ trễ mạng TB", value: null, unit: "ms" },
        { label: "Phản hồi thành công", value: null, unit: "percent" },
        { label: "Mẫu yêu cầu có thời lượng", value: null, unit: "count" },
      ],
    };
  }
  if (successCount! > codeCount!) return null;
  return {
    complete,
    dataThrough,
    metrics: [
      {
        label: "Thời gian khởi động TB",
        value: startupCount === 0 ? null : startupSum! / startupCount! / 1_000_000,
        unit: "seconds",
      },
      {
        label: "Độ trễ mạng TB",
        value: networkCount === 0 ? null : networkSum! / networkCount! / 1_000,
        unit: "ms",
      },
      {
        label: "Phản hồi thành công",
        value: codeCount === 0 ? null : successCount! / codeCount! * 100,
        unit: "percent",
      },
      { label: "Mẫu yêu cầu có thời lượng", value: networkCount!, unit: "count" },
    ],
  };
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
): Promise<{ status: "ok"; result: ParsedResult } | { status: "quota" | "error" }> {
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
        maxResults: 1,
        maximumBytesBilled: MAXIMUM_BYTES_BILLED,
        timeoutMs: 10_000,
        jobTimeoutMs: JOB_TIMEOUT_MS,
        jobCreationMode: "JOB_CREATION_OPTIONAL",
      }),
    });
    const body = await response.json() as QueryResponse;
    if (!response.ok) {
      const errorReasons = reasons(body);
      return { status: errorReasons.some(reason => /quota|billingTierLimitExceeded/i.test(reason)) ? "quota" : "error" };
    }
    if (body.jobComplete !== true) {
      const jobId = body.jobReference?.jobId;
      if (jobId) await cancelJob(view.project, { jobId, location: body.jobReference?.location ?? view.location }, token);
      return { status: "quota" };
    }
    const result = parseResult(body, days, kind);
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
  if (outcome.status !== "ok") return makeSection(outcome.status, fetchedAt);
  const { result } = outcome;
  if (!result.dataThrough) return makeSection("unavailable", fetchedAt);
  const hasObservedMetrics = result.metrics.some(metric => metric.value !== null);
  const section: MonitoringSection = {
    state: result.complete && !hasObservedMetrics ? "empty" : "ready",
    fetchedAt,
    dataThrough: result.dataThrough,
    timezone: kind === "stability" ? STABILITY_TIME_ZONE : PERFORMANCE_TIME_ZONE,
    limited: !result.complete || kind === "performance",
    metrics: result.metrics,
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
    return { stability: makeSection("unavailable", null), performance: makeSection("unavailable", null) };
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
    : makeSection("unavailable", null);
  const performance = performanceView
    ? sectionFrom(await runQuery(performanceView, "performance", days, token), now, "performance")
    : makeSection("unavailable", null);
  return { stability, performance };
}
