export interface OperationsDateRange {
  from: string;
  to: string;
}

export type OperationsMetricResult =
  | { status: "available"; value: number }
  | { status: "error" };

export type OperationsTimestampResult =
  | { status: "available"; value: string | null }
  | { status: "error" };

export interface OperationsPeriodMetric {
  current: OperationsMetricResult;
  previous: OperationsMetricResult;
}

export type OperationsQueueId =
  | "verification"
  | "incidents"
  | "housing-moderation"
  | "housing-reports";

export interface OperationsQueue {
  id: OperationsQueueId;
  label: string;
  count: number | null;
  href: string;
  status: "available" | "error";
  note?: string;
}

export interface OperationsDashboardSnapshot {
  /** Completion time for this load attempt, including total failures. */
  attemptedAt: string;
  authorization: "admin" | "denied" | "unavailable";
  range: OperationsDateRange;
  metrics: {
    accounts: OperationsMetricResult;
    pendingVerification: OperationsMetricResult;
    upcomingEvents: OperationsMetricResult;
    unresolvedIncidents: OperationsMetricResult;
  };
  activity: {
    newAccounts: OperationsPeriodMetric;
    activeRegistrations: OperationsPeriodMetric;
    incidentsSubmitted: OperationsPeriodMetric;
  };
  roleDistribution: {
    student: OperationsMetricResult;
    organizer: OperationsMetricResult;
    lecturer: OperationsMetricResult;
    admin: OperationsMetricResult;
  };
  accountVerification: {
    eligibleStudents: OperationsMetricResult;
    verifiedStudents: OperationsMetricResult;
    oldestPendingAt: OperationsTimestampResult;
  };
  queues: OperationsQueue[];
}

type CountResponse = { count: number | null; error: unknown | null };

interface CountQuery extends PromiseLike<CountResponse> {
  select(column: string, options: { count: "exact"; head: true }): CountQuery;
  eq(column: string, value: string | boolean): CountQuery;
  gte(column: string, value: string): CountQuery;
  lt(column: string, value: string): CountQuery;
  in(column: string, values: string[]): CountQuery;
}

interface TimestampQuery extends PromiseLike<{
  data: Array<{ created_at: string }> | null;
  error: unknown | null;
}> {
  eq(column: string, value: string | boolean): TimestampQuery;
  order(column: string, options: { ascending: boolean }): TimestampQuery;
  limit(count: number): TimestampQuery;
}

interface TableQuery {
  select(column: string, options: { count: "exact"; head: true }): CountQuery;
  select(column: string): TimestampQuery;
}

export interface OperationsDashboardClient {
  rpc(name: "is_admin"): PromiseLike<{ data: boolean | null; error: unknown | null }>;
  from(table: "profiles" | "student_verification_requests" | "events" | "incident_reports" | "housing_posts" | "registrations"): TableQuery;
}

interface DateWindow {
  from: string;
  toExclusive: string;
}

interface PeriodWindows {
  current: DateWindow;
  previous: DateWindow;
}

const ERROR_RESULT: OperationsMetricResult = { status: "error" };
const ERROR_TIMESTAMP: OperationsTimestampResult = { status: "error" };
const FILTER_NOTE = "Mở danh sách quản lý; bộ lọc chưa được chuyển qua URL.";

async function countExact(run: () => PromiseLike<CountResponse>): Promise<OperationsMetricResult> {
  try {
    const { count, error } = await run();
    return error || count === null ? ERROR_RESULT : { status: "available", value: count };
  } catch {
    return ERROR_RESULT;
  }
}

function parseLocalDate(value: string): number {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    throw new RangeError("Date range must use YYYY-MM-DD local dates.");
  }

  const [year, month, day] = value.split("-").map(Number);
  const utcMidnight = Date.UTC(year, month - 1, day);
  const parsed = new Date(utcMidnight);
  if (
    parsed.getUTCFullYear() !== year ||
    parsed.getUTCMonth() !== month - 1 ||
    parsed.getUTCDate() !== day
  ) {
    throw new RangeError("Date range contains an invalid calendar date.");
  }
  return utcMidnight;
}

function toLocalDate(value: number): string {
  return new Date(value).toISOString().slice(0, 10);
}

function localDateStartIso(value: string): string {
  // Ho Chi Minh business dates are UTC+07:00; convert each boundary to UTC.
  return new Date(`${value}T00:00:00+07:00`).toISOString();
}

export function getOperationsPeriodWindows(range: OperationsDateRange): PeriodWindows {
  const fromDay = parseLocalDate(range.from);
  const toDay = parseLocalDate(range.to);
  if (toDay < fromDay) {
    throw new RangeError("Date range end must not precede its start.");
  }

  const dayMs = 24 * 60 * 60 * 1000;
  const dayCount = Math.floor((toDay - fromDay) / dayMs) + 1;
  const previousTo = fromDay - dayMs;
  const previousFrom = previousTo - (dayCount - 1) * dayMs;

  return {
    current: {
      from: localDateStartIso(range.from),
      toExclusive: localDateStartIso(toLocalDate(toDay + dayMs)),
    },
    previous: {
      from: localDateStartIso(toLocalDate(previousFrom)),
      toExclusive: localDateStartIso(toLocalDate(fromDay)),
    },
  };
}

async function countProfiles(client: OperationsDashboardClient): Promise<OperationsMetricResult> {
  return countExact(() => client.from("profiles")
    .select("id", { count: "exact", head: true }));
}

async function countProfileRole(
  client: OperationsDashboardClient,
  role: "student" | "organizer" | "lecturer" | "admin",
): Promise<OperationsMetricResult> {
  return countExact(() => client.from("profiles")
    .select("id", { count: "exact", head: true })
    .eq("role", role));
}

async function countVerifiedStudents(client: OperationsDashboardClient): Promise<OperationsMetricResult> {
  return countExact(() => client.from("profiles")
    .select("id", { count: "exact", head: true })
    .eq("role", "student")
    .eq("student_id_verified", true));
}

async function getOldestPendingAt(client: OperationsDashboardClient): Promise<OperationsTimestampResult> {
  try {
    const { data, error } = await client.from("student_verification_requests")
      .select("created_at")
      .eq("status", "PENDING")
      .order("created_at", { ascending: true })
      .limit(1);
    if (error) return ERROR_TIMESTAMP;
    return { status: "available", value: data?.[0]?.created_at ?? null };
  } catch {
    return ERROR_TIMESTAMP;
  }
}

async function countPendingVerification(client: OperationsDashboardClient): Promise<OperationsMetricResult> {
  return countExact(() => client.from("student_verification_requests")
    .select("id", { count: "exact", head: true })
    .eq("status", "PENDING"));
}

async function countUpcomingEvents(client: OperationsDashboardClient, now: string): Promise<OperationsMetricResult> {
  return countExact(() => client.from("events")
    .select("id", { count: "exact", head: true })
    .eq("status", "PUBLISHED")
    .gte("start_at", now));
}

async function countUnresolvedIncidents(client: OperationsDashboardClient): Promise<OperationsMetricResult> {
  return countExact(() => client.from("incident_reports")
    .select("id", { count: "exact", head: true })
    .in("status", ["SUBMITTED", "ACKNOWLEDGED", "IN_PROGRESS", "REOPENED"]));
}

async function countHousingStatus(
  client: OperationsDashboardClient,
  status: "PENDING" | "HIDDEN_BY_REPORTS",
): Promise<OperationsMetricResult> {
  return countExact(() => client.from("housing_posts")
    .select("id", { count: "exact", head: true })
    .eq("status", status));
}

async function countInWindow(
  client: OperationsDashboardClient,
  table: "profiles" | "registrations" | "incident_reports",
  column: "created_at" | "registered_at",
  window: DateWindow,
): Promise<OperationsMetricResult> {
  const projection = table === "registrations" ? "event_id" : "id";
  return countExact(() => {
    let query = client.from(table)
      .select(projection, { count: "exact", head: true })
      .gte(column, window.from)
      .lt(column, window.toExclusive);

    if (table === "registrations") {
      query = query.eq("status", "REGISTERED");
    }

    return query;
  });
}

function periodMetric(
  current: OperationsMetricResult,
  previous: OperationsMetricResult,
): OperationsPeriodMetric {
  return { current, previous };
}

function queue(
  id: OperationsQueueId,
  label: string,
  href: string,
  result: OperationsMetricResult,
): OperationsQueue {
  return {
    id,
    label,
    count: result.status === "available" ? result.value : null,
    href,
    status: result.status,
    note: FILTER_NOTE,
  };
}

export async function loadOperationsDashboardWithClient(
  range: OperationsDateRange,
  client: OperationsDashboardClient,
): Promise<OperationsDashboardSnapshot> {
  const windows = getOperationsPeriodWindows(range);
  const now = new Date().toISOString();

  let authorization: OperationsDashboardSnapshot["authorization"];
  try {
    const { data, error } = await client.rpc("is_admin");
    authorization = error || data === null ? "unavailable" : data ? "admin" : "denied";
  } catch {
    authorization = "unavailable";
  }

  if (authorization !== "admin") {
    const failedPeriod = periodMetric(ERROR_RESULT, ERROR_RESULT);
    return {
      attemptedAt: new Date().toISOString(),
      authorization,
      range,
      metrics: {
        accounts: ERROR_RESULT,
        pendingVerification: ERROR_RESULT,
        upcomingEvents: ERROR_RESULT,
        unresolvedIncidents: ERROR_RESULT,
      },
      activity: {
        newAccounts: failedPeriod,
        activeRegistrations: failedPeriod,
        incidentsSubmitted: failedPeriod,
      },
      roleDistribution: {
        student: ERROR_RESULT,
        organizer: ERROR_RESULT,
        lecturer: ERROR_RESULT,
        admin: ERROR_RESULT,
      },
      accountVerification: {
        eligibleStudents: ERROR_RESULT,
        verifiedStudents: ERROR_RESULT,
        oldestPendingAt: ERROR_TIMESTAMP,
      },
      queues: [
        queue("verification", "Xác thực MSSV", "/admin/users", ERROR_RESULT),
        queue("incidents", "Báo cáo sự cố", "/admin/incidents", ERROR_RESULT),
        queue("housing-moderation", "Kiểm duyệt tin trọ", "/admin/moderation", ERROR_RESULT),
        queue("housing-reports", "Tin trọ bị báo cáo", "/admin/moderation", ERROR_RESULT),
      ],
    };
  }

  const [
    accounts,
    pendingVerification,
    upcomingEvents,
    unresolvedIncidents,
    pendingHousing,
    reportedHousing,
    newAccounts,
    previousAccounts,
    activeRegistrations,
    previousRegistrations,
    incidentsSubmitted,
    previousIncidents,
    studentRole,
    organizerRole,
    lecturerRole,
    adminRole,
    verifiedStudents,
    oldestPendingAt,
  ] = await Promise.all([
    countProfiles(client),
    countPendingVerification(client),
    countUpcomingEvents(client, now),
    countUnresolvedIncidents(client),
    countHousingStatus(client, "PENDING"),
    countHousingStatus(client, "HIDDEN_BY_REPORTS"),
    countInWindow(client, "profiles", "created_at", windows.current),
    countInWindow(client, "profiles", "created_at", windows.previous),
    countInWindow(client, "registrations", "registered_at", windows.current),
    countInWindow(client, "registrations", "registered_at", windows.previous),
    countInWindow(client, "incident_reports", "created_at", windows.current),
    countInWindow(client, "incident_reports", "created_at", windows.previous),
    countProfileRole(client, "student"),
    countProfileRole(client, "organizer"),
    countProfileRole(client, "lecturer"),
    countProfileRole(client, "admin"),
    countVerifiedStudents(client),
    getOldestPendingAt(client),
  ]);

  return {
    attemptedAt: new Date().toISOString(),
    authorization,
    range,
    metrics: { accounts, pendingVerification, upcomingEvents, unresolvedIncidents },
    activity: {
      newAccounts: periodMetric(newAccounts, previousAccounts),
      activeRegistrations: periodMetric(activeRegistrations, previousRegistrations),
      incidentsSubmitted: periodMetric(incidentsSubmitted, previousIncidents),
    },
    roleDistribution: {
      student: studentRole,
      organizer: organizerRole,
      lecturer: lecturerRole,
      admin: adminRole,
    },
    accountVerification: {
      eligibleStudents: studentRole,
      verifiedStudents,
      oldestPendingAt,
    },
    queues: [
      queue("verification", "Xác thực MSSV", "/admin/users", pendingVerification),
      queue("incidents", "Báo cáo sự cố", "/admin/incidents", unresolvedIncidents),
      queue("housing-moderation", "Kiểm duyệt tin trọ", "/admin/moderation", pendingHousing),
      queue("housing-reports", "Tin trọ bị báo cáo", "/admin/moderation", reportedHousing),
    ],
  };
}
