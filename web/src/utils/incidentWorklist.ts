import { normalizeEventCampus } from "./eventAdmin";
import {
  INCIDENT_CATEGORY_LABEL,
  INCIDENT_OPEN_STATUSES,
  INCIDENT_SEVERITY_META,
  INCIDENT_SEVERITY_ORDER,
  INCIDENT_SELECT_COLUMNS,
  type IncidentFilterCriteria,
  type IncidentRecord,
  type IncidentSeverity,
  type IncidentStatusGroup,
} from "./incidentAdmin";

export const INCIDENT_WORKLIST_PAGE_SIZE = 25;

export function incidentStatusGroupFromQuery(value: string | string[] | null): IncidentStatusGroup {
  if (Array.isArray(value) && value.length !== 1) return "ALL";
  const status = Array.isArray(value) ? value[0] : value;
  switch (status) {
    case "ALL": return "ALL";
    case "OPEN": return "OPEN";
    case "SUBMITTED": return "SUBMITTED";
    case "PROCESSING": return "PROCESSING";
    case "RESOLVED": return "RESOLVED";
    case "CLOSED_OTHER": return "CLOSED_OTHER";
    default: return "ALL";
  }
}

export interface IncidentWorklistPage {
  items: IncidentRecord[];
  page: number;
  pageSize: number;
  totalCount: number;
  severityCounts: Record<IncidentSeverity, number>;
  statusCounts: Record<IncidentStatusGroup, number>;
}

const STATUS_GROUPS: IncidentStatusGroup[] = [
  "ALL", "OPEN", "SUBMITTED", "PROCESSING", "RESOLVED", "CLOSED_OTHER",
];

const CLOSED_STATUSES = ["RESOLVED", "CLOSED", "REJECTED", "DUPLICATE", "CANCELLED"];
const EMPTY_ID = "00000000-0000-0000-0000-000000000000";

type IncidentFilters = IncidentFilterCriteria & {
  statuses?: string[];
  searchIsImpossible?: boolean;
};

interface IncidentQueryResult<T> {
  data: T | null;
  count?: number | null;
  error: { message?: string } | null;
}

interface IncidentQuery<T> extends PromiseLike<IncidentQueryResult<T>> {
  eq(column: string, value: unknown): IncidentQuery<T>;
  in(column: string, values: string[]): IncidentQuery<T>;
  regexIMatch(column: string, pattern: string): IncidentQuery<T>;
  or(filters: string): IncidentQuery<T>;
  order(column: string, options?: { ascending?: boolean }): IncidentQuery<T>;
  range(from: number, to: number): IncidentQuery<T>;
  returns<U>(): IncidentQuery<U>;
}

interface IncidentWorklistClient {
  from(table: "incident_reports"): {
    select(columns: string, options?: { count?: "exact"; head?: boolean }): unknown;
  };
}

function statusesForGroup(group: IncidentStatusGroup): string[] | null {
  switch (group) {
    case "ALL":
      return null;
    case "OPEN":
      return INCIDENT_OPEN_STATUSES;
    case "SUBMITTED":
      return ["SUBMITTED"];
    case "PROCESSING":
      return ["ACKNOWLEDGED", "IN_PROGRESS", "REOPENED"];
    case "RESOLVED":
      return ["RESOLVED", "CLOSED"];
    case "CLOSED_OTHER":
      return ["REJECTED", "DUPLICATE", "CANCELLED"];
  }
}

export function sanitizeIncidentSearchTerm(value: string): string {
  return value.trim().replace(/[\\%_(),*]/g, " ").replace(/\s+/g, " ").trim().slice(0, 100);
}

function campusPattern(rawValue: string): string | null {
  const value = rawValue.trim();
  const canonical = normalizeEventCampus(value);
  if (!canonical) return null;
  const number = canonical.slice(-1);
  // These prefixes preserve normalizeEventCampus behavior for persisted campus names with building details.
  return `^((cs[ _-]*${number}|${number}|cơ\\s*sở\\s*${number}|co\\s*so\\s*${number}|ca\\s*${number}|campus\\s*${number}))($|[-\\s_(,.:/]).*`;
}

function searchExpression(term: string): { expression: string | null; impossible: boolean } {
  if (!term) return { expression: null, impossible: true };
  const pattern = `%${term}%`;
  const parts = [
    `code.ilike.${pattern}`,
    `campus.ilike.${pattern}`,
    `room_code.ilike.${pattern}`,
    `location_detail.ilike.${pattern}`,
    `title.ilike.${pattern}`,
  ];
  for (const [category, label] of Object.entries(INCIDENT_CATEGORY_LABEL)) {
    if (label.toLocaleLowerCase("vi").includes(term.toLocaleLowerCase("vi"))) {
      parts.push(`category.eq.${category}`);
    }
  }
  for (const severity of INCIDENT_SEVERITY_ORDER) {
    const label = INCIDENT_SEVERITY_META[severity].label;
    if (label?.toLocaleLowerCase("vi").includes(term.toLocaleLowerCase("vi"))) {
      parts.push(`severity.eq.${severity}`);
    }
  }
  return { expression: parts.join(","), impossible: false };
}

function applyFilters(query: IncidentQuery<unknown>, filters: IncidentFilters): IncidentQuery<unknown> {
  if (filters.searchIsImpossible) return query.eq("id", EMPTY_ID);
  if (filters.severity !== "ALL") query.eq("severity", filters.severity);
  const groupedStatuses = statusesForGroup(filters.statusGroup);
  const statuses = filters.statuses && groupedStatuses
    ? filters.statuses.filter(status => groupedStatuses.includes(status))
    : filters.statuses ?? groupedStatuses;
  if (statuses) query.in("status", statuses);
  if (filters.campus && filters.campus !== "ALL") {
    const campus = campusPattern(filters.campus);
    if (campus) query.regexIMatch("campus", campus);
    else query.eq("campus", filters.campus.trim());
  }
  const { expression } = searchExpression(sanitizeIncidentSearchTerm(filters.search));
  if (expression) query.or(expression);
  return query;
}

function makeFilters(criteria: IncidentFilterCriteria): IncidentFilters {
  const search = sanitizeIncidentSearchTerm(criteria.search);
  return { ...criteria, search, searchIsImpossible: criteria.search.trim().length > 0 && !search };
}

async function countRows(client: IncidentWorklistClient, filters: IncidentFilters): Promise<number> {
  const query = applyFilters(
    client.from("incident_reports").select("id", { count: "exact", head: true }) as IncidentQuery<unknown>,
    filters,
  );
  const { count, error } = await query;
  if (error) throw error;
  if (typeof count !== "number") throw new Error("Incident count was not returned");
  return count;
}

function priorityBuckets(criteria: IncidentFilters): Array<{ severity: IncidentSeverity | "ALL"; statuses: string[] }> {
  const openStatuses = statusesForGroup(criteria.statusGroup);
  const openAllowed = openStatuses === null || openStatuses.some(status => INCIDENT_OPEN_STATUSES.includes(status as never));
  const closedAllowed = openStatuses === null || openStatuses.some(status => CLOSED_STATUSES.includes(status));
  const severities = criteria.severity === "ALL" ? INCIDENT_SEVERITY_ORDER : [criteria.severity];
  const buckets: Array<{ severity: IncidentSeverity | "ALL"; statuses: string[] }> = [];

  if (openAllowed) {
    for (const severity of severities) {
      buckets.push({ severity, statuses: INCIDENT_OPEN_STATUSES });
    }
  }
  if (closedAllowed) buckets.push({ severity: criteria.severity, statuses: CLOSED_STATUSES });
  return buckets;
}

async function loadBucket(
  client: IncidentWorklistClient,
  criteria: IncidentFilters,
  bucket: { severity: IncidentSeverity | "ALL"; statuses: string[] },
  from: number,
  to: number,
): Promise<IncidentRecord[]> {
  const filters: IncidentFilters = { ...criteria, statuses: bucket.statuses };
  filters.severity = bucket.severity;
  const query = applyFilters(
    client.from("incident_reports").select(INCIDENT_SELECT_COLUMNS) as IncidentQuery<unknown>,
    filters,
  );
  const { data, error } = await query
    .order("created_at", { ascending: false })
    .order("id", { ascending: true })
    .range(from, to)
    .returns<IncidentRecord[]>();
  if (error) throw error;
  return (data as IncidentRecord[] | null) ?? [];
}

export async function loadIncidentWorklistPage(
  client: IncidentWorklistClient,
  criteria: IncidentFilterCriteria,
  requestedPage: number,
): Promise<IncidentWorklistPage> {
  const pageSize = INCIDENT_WORKLIST_PAGE_SIZE;
  const page = Math.max(0, Math.floor(requestedPage));
  const filters = makeFilters(criteria);
  const buckets = priorityBuckets(filters);
  const bucketCounts = await Promise.all(buckets.map(bucket => countRows(client, {
    ...filters,
    severity: bucket.severity,
    statuses: bucket.statuses,
  })));
  const totalCount = bucketCounts.reduce((sum, count) => sum + count, 0);

  const [severityEntries, statusEntries] = await Promise.all([
    Promise.all(INCIDENT_SEVERITY_ORDER.map(async severity => [
      severity,
      await countRows(client, { ...filters, severity }),
    ] as const)),
    Promise.all(STATUS_GROUPS.map(async statusGroup => [
      statusGroup,
      await countRows(client, { ...filters, severity: criteria.severity, statusGroup }),
    ] as const)),
  ]);
  const severityCounts = Object.fromEntries(severityEntries) as Record<IncidentSeverity, number>;
  const statusCounts = Object.fromEntries(statusEntries) as Record<IncidentStatusGroup, number>;

  let offset = page * pageSize;
  const items: IncidentRecord[] = [];
  for (let index = 0; index < buckets.length && items.length < pageSize; index += 1) {
    const count = bucketCounts[index];
    if (offset >= count) {
      offset -= count;
      continue;
    }
    const amount = Math.min(pageSize - items.length, count - offset);
    items.push(...await loadBucket(client, filters, buckets[index], offset, offset + amount - 1));
    offset = 0;
  }

  return { items, page, pageSize, totalCount, severityCounts, statusCounts };
}
