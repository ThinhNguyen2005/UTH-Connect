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

export interface OperationsCapacityEvent {
  title: string;
  startAt: string;
  registered: number | null;
  capacity: number | null;
  capacityStatus: "finite" | "unlimited" | "unknown";
  occupancyPercent: number | null;
  remainingPlaces: number | null;
}

export type OperationsCapacityResult =
  | { status: "available"; events: OperationsCapacityEvent[] }
  | { status: "error" };

export interface OperationsPeriodMetric {
  current: OperationsMetricResult & { daily?: number[] };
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
  eventCapacity: OperationsCapacityResult;
  queues: OperationsQueue[];
}

interface QueryResponse {
  count: number | null;
  data: unknown;
  error: unknown | null;
}

interface Query extends PromiseLike<QueryResponse> {
  select(column: string, options?: { count: "exact"; head: boolean }): Query;
  eq(column: string, value: string | boolean): Query;
  gte(column: string, value: string): Query;
  gt(column: string, value: number): Query;
  lt(column: string, value: string): Query;
  in(column: string, values: string[]): Query;
  order(column: string, options: { ascending: boolean }): Query;
  limit(count: number): Query;
}

interface TableQuery {
  select(column: string, options?: { count: "exact"; head: boolean }): Query;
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
const ERROR_CAPACITY: OperationsCapacityResult = { status: "error" };

async function countExact(run: () => PromiseLike<QueryResponse>): Promise<OperationsMetricResult> {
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
    if (error || !Array.isArray(data)) return ERROR_TIMESTAMP;
    if (data.length === 0) return { status: "available", value: null };
    const oldest = data[0] as { created_at?: unknown } | null;
    if (!oldest || typeof oldest.created_at !== "string") return ERROR_TIMESTAMP;
    return { status: "available", value: oldest.created_at };
  } catch {
    return ERROR_TIMESTAMP;
  }
}

function parseCapacityEvents(data: unknown): OperationsCapacityEvent[] | null {
  if (!Array.isArray(data)) return null;
  const rows: OperationsCapacityEvent[] = [];
  for (const value of data) {
    if (!value || typeof value !== "object") return null;
    const row = value as Record<string, unknown>;
    if (typeof row.title !== "string" || typeof row.start_at !== "string") return null;

    const registered = typeof row.current_registered === "number" &&
      Number.isFinite(row.current_registered) && row.current_registered >= 0
      ? row.current_registered
      : null;
    const capacity = typeof row.max_participants === "number" &&
      Number.isFinite(row.max_participants) && row.max_participants >= 0
      ? row.max_participants
      : null;
    const capacityStatus = registered === null || capacity === null
      ? "unknown"
      : capacity === 0 ? "unlimited" : "finite";
    rows.push({
      title: row.title,
      startAt: row.start_at,
      registered,
      capacity,
      capacityStatus,
      occupancyPercent: capacityStatus === "finite" ? ((registered ?? 0) / (capacity ?? 1)) * 100 : null,
      remainingPlaces: capacityStatus === "finite" ? (capacity ?? 0) - (registered ?? 0) : null,
    });
  }
  return rows;
}

async function loadUpcomingEventCapacity(
  client: OperationsDashboardClient,
  now: string,
): Promise<OperationsCapacityResult> {
  try {
    const { data, error } = await client.from("events")
      .select("title,start_at,current_registered,max_participants")
      .eq("status", "PUBLISHED")
      .gte("start_at", now)
      .order("start_at", { ascending: true })
      .order("id", { ascending: true })
      .limit(8);
    if (error) return ERROR_CAPACITY;
    const events = parseCapacityEvents(data);
    return events ? { status: "available", events } : ERROR_CAPACITY;
  } catch {
    return ERROR_CAPACITY;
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

async function countPendingHousing(client: OperationsDashboardClient): Promise<OperationsMetricResult> {
  return countExact(() => client.from("housing_posts")
    .select("id", { count: "exact", head: true })
    .eq("status", "PENDING"));
}

async function countReportedHousing(client: OperationsDashboardClient): Promise<OperationsMetricResult> {
  return countExact(() => client.from("housing_posts")
    .select("id", { count: "exact", head: true })
    .gt("report_count", 0));
}

// Fetch only timestamps. A truncated PostgREST response still has an exact
// total, but must never be plotted as a complete time series.
async function currentActivity(
  client: OperationsDashboardClient,
  table: "profiles" | "registrations" | "incident_reports",
  column: "created_at" | "registered_at",
  window: DateWindow,
): Promise<OperationsPeriodMetric["current"]> {
  try {
    let query = client.from(table).select(column, { count: "exact", head: false })
      .gte(column, window.from).lt(column, window.toExclusive).limit(1000);
    if (table === "registrations") query = query.eq("status", "REGISTERED");
    const { data, count, error } = await query;
    if (error || count === null || !Number.isSafeInteger(count) || count < 0) return ERROR_RESULT;
    const total = { status: "available" as const, value: count };
    const start = Date.parse(window.from);
    const days = (Date.parse(window.toExclusive) - start) / 86400000;
    if (!Array.isArray(data) || data.length !== count || days > 3660) return total;
    const daily = Array<number>(days).fill(0);
    for (const row of data) {
      const timestamp = row?.[column];
      if (typeof timestamp !== "string") return total;
      const day = Math.floor((Date.parse(timestamp) - start) / 86400000);
      if (!Number.isInteger(day) || day < 0 || day >= days) return total;
      daily[day]++;
    }
    return { ...total, daily };
  } catch {
    return ERROR_RESULT;
  }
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
      eventCapacity: ERROR_CAPACITY,
      queues: [
        queue("verification", "Xác thực MSSV", "/admin/users?verification=PENDING", ERROR_RESULT),
        queue("incidents", "Báo cáo sự cố", "/admin/incidents?status=OPEN", ERROR_RESULT),
        queue("housing-moderation", "Kiểm duyệt tin trọ", "/admin/moderation?tab=pending", ERROR_RESULT),
        queue("housing-reports", "Tin trọ có báo cáo", "/admin/moderation?tab=reported", ERROR_RESULT),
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
    eventCapacity,
  ] = await Promise.all([
    countProfiles(client),
    countPendingVerification(client),
    countUpcomingEvents(client, now),
    countUnresolvedIncidents(client),
    countPendingHousing(client),
    countReportedHousing(client),
    currentActivity(client, "profiles", "created_at", windows.current),
    countInWindow(client, "profiles", "created_at", windows.previous),
    currentActivity(client, "registrations", "registered_at", windows.current),
    countInWindow(client, "registrations", "registered_at", windows.previous),
    currentActivity(client, "incident_reports", "created_at", windows.current),
    countInWindow(client, "incident_reports", "created_at", windows.previous),
    countProfileRole(client, "student"),
    countProfileRole(client, "organizer"),
    countProfileRole(client, "lecturer"),
    countProfileRole(client, "admin"),
    countVerifiedStudents(client),
    getOldestPendingAt(client),
    loadUpcomingEventCapacity(client, now),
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
    eventCapacity,
    queues: [
      queue("verification", "Xác thực MSSV", "/admin/users?verification=PENDING", pendingVerification),
      queue("incidents", "Báo cáo sự cố", "/admin/incidents?status=OPEN", unresolvedIncidents),
      queue("housing-moderation", "Kiểm duyệt tin trọ", "/admin/moderation?tab=pending", pendingHousing),
      queue("housing-reports", "Tin trọ có báo cáo", "/admin/moderation?tab=reported", reportedHousing),
    ],
  };
}
