import type { MonitoringConfig } from "./config";
import { completedDateRange } from "./config";
import type { MonitoringDays, MonitoringGroup, MonitoringSection } from "./model";
import { ProviderError, googleJson } from "./transport";

const eventNames = [
  "auth_login_success", "auth_signup_submit", "auth_email_verified", "auth_password_reset_request",
  "event_registered", "event_checkin_success", "event_checkin_duplicate", "event_checkin_failed",
  "housing_listing_viewed", "housing_listing_created", "book_listing_created", "incident_submitted",
  "notification_opened", "uth_verification_submitted", "uth_verification_activated", "ticket_qr_issued",
  "lostfound_posted",
];
const screenNames = [
  "auth_restoring", "auth_identifier", "auth_password", "auth_first_time_setup", "auth_reset_password",
  "auth_verify_email", "auth_pending_verification", "home", "reels", "schedule", "utilities",
  "utilities_tuition", "utilities_training_point", "utilities_campuses", "settings", "profile",
  "publish_announcement", "campus_announcements", "attendance", "tickets", "ticket_qr", "scanner",
  "events", "event_detail", "notification", "announcement_detail", "lost_found", "lost_found_detail",
  "books", "housing", "housing_detail", "housing_create", "housing_location_picker", "housing_my_listings", "incidents",
];
type Report = {
  rows?: { dimensionValues?: { value?: string }[]; metricValues?: { value?: string }[] }[];
  metadata?: { subjectToThresholding?: boolean; dataLossFromOtherRow?: boolean; samplingMetadatas?: unknown[] };
};
const baseUrl = "https://analyticsdata.googleapis.com/v1beta/properties/";

function filter(fieldName: string, values?: string[]) {
  return { filter: { fieldName, inListFilter: { values: values ?? [] } } };
}

async function runReport(
  config: MonitoringConfig,
  token: string,
  body: Record<string, unknown>,
): Promise<Report> {
  const stream = { filter: { fieldName: "streamId", stringFilter: { matchType: "EXACT", value: config.androidStreamId } } };
  const request = {
    ...body,
    dimensionFilter: body.dimensionFilter
      ? { andGroup: { expressions: [stream, body.dimensionFilter] } }
      : stream,
  };
  return googleJson<Report>(`${baseUrl}${config.propertyId}:runReport`, token, request);
}

function count(value: string | undefined) {
  if (!value || !/^\d+$/.test(value)) return null;
  const number = Number(value);
  return Number.isSafeInteger(number) && number >= 0 ? number : null;
}

function boundedGroups(rows: Report["rows"], label: string, allowed?: Set<string>) {
  const mapped: MonitoringGroup["rows"] = [];
  for (const row of rows ?? []) {
    const name = row.dimensionValues?.[0]?.value;
    if (!name || (allowed && !allowed.has(name))) continue;
    if (label === "App versions" && !/^(?:\d+\.){2}\d+(?:[-+][A-Za-z0-9.-]{1,20})?$/.test(name)) continue;
    const value = count(row.metricValues?.[0]?.value);
    if (value === null) continue;
    mapped.push({ label: name.slice(0, 48), value });
    if (mapped.length === 20) break;
  }
  return { label, rows: mapped };
}

export async function loadAnalyticsSection(
  days: MonitoringDays,
  config: MonitoringConfig,
  token: string,
  now = new Date(),
): Promise<MonitoringSection> {
  if (!config.propertyId || !config.androidStreamId || !config.timezone) {
    return { state: "unavailable", fetchedAt: null, metrics: [], groups: [] };
  }
  const range = completedDateRange(days, config.timezone, now);
  try {
    const [summary, versions, screens, events] = await Promise.all([
      runReport(config, token, {
        dateRanges: [{ startDate: range.startDate, endDate: range.endDate }],
        metrics: [{ name: "activeUsers" }, { name: "engagementRate" }, { name: "averageSessionDuration" }],
      }),
      runReport(config, token, {
        dateRanges: [{ startDate: range.startDate, endDate: range.endDate }], dimensions: [{ name: "appVersion" }],
        metrics: [{ name: "activeUsers" }], limit: "20", orderBys: [{ metric: { metricName: "activeUsers" }, desc: true }],
      }),
      runReport(config, token, {
        dateRanges: [{ startDate: range.startDate, endDate: range.endDate }], dimensions: [{ name: "unifiedScreenName" }],
        metrics: [{ name: "screenPageViews" }], limit: "100",
        orderBys: [{ metric: { metricName: "screenPageViews" }, desc: true }],
        dimensionFilter: filter("unifiedScreenName", screenNames),
      }),
      runReport(config, token, {
        dateRanges: [{ startDate: range.startDate, endDate: range.endDate }], dimensions: [{ name: "eventName" }],
        metrics: [{ name: "eventCount" }], limit: "100",
        orderBys: [{ metric: { metricName: "eventCount" }, desc: true }],
        dimensionFilter: filter("eventName", eventNames),
      }),
    ]);
    const metrics = summary.rows?.[0]?.metricValues ?? [];
    const activeUsers = count(metrics[0]?.value);
    const engagement = countFloat(metrics[1]?.value);
    const duration = countFloat(metrics[2]?.value);
    if (engagement !== null && engagement > 1) throw new ProviderError("error");
    const limited = [summary, versions, screens, events].some(report =>
      report.metadata?.subjectToThresholding || report.metadata?.dataLossFromOtherRow || Boolean(report.metadata?.samplingMetadatas?.length));
    const groups = [
      boundedGroups(versions.rows, "App versions"),
      boundedGroups(screens.rows, "Screens", new Set(screenNames)),
      boundedGroups(events.rows, "Custom events", new Set(eventNames)),
    ];
    const hasData = [activeUsers, engagement, duration].some(value => value !== null) || groups.some(group => group.rows.length > 0);
    return {
      state: hasData ? "ready" : "empty", fetchedAt: now.toISOString(), dataThrough: null,
      timezone: config.timezone, limited,
      metrics: [
        { label: "Người dùng hoạt động", value: activeUsers, unit: "count" },
        { label: "Tỷ lệ tương tác", value: engagement === null ? null : Number((engagement * 100).toFixed(1)), unit: "percent" },
        { label: "Thời lượng phiên trung bình", value: duration === null ? null : Number(duration.toFixed(1)), unit: "seconds" },
      ],
      groups,
    };
  } catch (error) {
    return {
      state: error instanceof ProviderError ? error.state : "unavailable",
      fetchedAt: now.toISOString(), dataThrough: range.dataThrough, timezone: config.timezone,
      metrics: [], groups: [],
    };
  }
}

function countFloat(value: string | undefined) {
  if (!value || !/^\d+(?:\.\d+)?$/.test(value)) return null;
  const number = Number(value);
  return Number.isFinite(number) && number >= 0 ? number : null;
}
