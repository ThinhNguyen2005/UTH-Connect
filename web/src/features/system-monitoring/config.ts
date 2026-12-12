import type { MonitoringDays } from "./model";

export type MonitoringConfig = {
  propertyId: string | null;
  androidStreamId: string | null;
  timezone: string | null;
  wifAudience: string | null;
  serviceAccountEmail: string | null;
  firebaseProjectId: string | null;
};

const validId = (value: string | undefined, pattern: RegExp): value is string =>
  Boolean(value && pattern.test(value));

export function readMonitoringConfig(env: NodeJS.ProcessEnv = process.env): MonitoringConfig {
  const propertyId = env.GA4_PROPERTY_ID;
  const androidStreamId = env.GA4_ANDROID_STREAM_ID;
  const timezone = env.GA4_PROPERTY_TIMEZONE;
  const wifAudience = env.GOOGLE_WIF_AUDIENCE;
  const serviceAccountEmail = env.GOOGLE_SERVICE_ACCOUNT_EMAIL;
  let validTimezone: string | null = null;
  try {
    if (timezone && timezone.length <= 80) {
      new Intl.DateTimeFormat("en-US", { timeZone: timezone }).format(new Date(0));
      validTimezone = timezone;
    }
  } catch { /* an invalid IANA zone disables only GA4 reports */ }
  const firebaseProjectId = env.FIREBASE_PROJECT_ID;
  return {
    propertyId: validId(propertyId, /^\d{4,20}$/) ? propertyId : null,
    androidStreamId: validId(androidStreamId, /^\d{4,24}$/) ? androidStreamId : null,
    timezone: validTimezone,
    wifAudience: validId(wifAudience, /^\/\/iam\.googleapis\.com\/projects\/\d+\/locations\/global\/workloadIdentityPools\/[a-z0-9-]+\/providers\/[a-z0-9-]+$/) ? wifAudience : null,
    serviceAccountEmail: validId(serviceAccountEmail, /^[a-z0-9-]+@[a-z0-9-]+\.iam\.gserviceaccount\.com$/) ? serviceAccountEmail : null,
    firebaseProjectId: validId(firebaseProjectId, /^[a-z][a-z0-9-]{4,28}[a-z0-9]$/) ? firebaseProjectId : null,
  };
}

export function parseMonitoringDays(value: string | null): MonitoringDays | null {
  if (value === "7") return 7;
  if (value === "30") return 30;
  if (value === "90") return 90;
  return null;
}

export function completedDateRange(days: MonitoringDays, timezone: string, now = new Date()) {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone: timezone, year: "numeric", month: "2-digit", day: "2-digit",
  }).formatToParts(now);
  const get = (kind: string) => parts.find(part => part.type === kind)?.value;
  const year = get("year");
  const month = get("month");
  const day = get("day");
  if (!year || !month || !day) throw new Error("INVALID_TIMEZONE");
  const localToday = `${year}-${month}-${day}`;
  const end = new Date(`${localToday}T00:00:00.000Z`);
  end.setUTCDate(end.getUTCDate() - 1);
  const start = new Date(end);
  start.setUTCDate(start.getUTCDate() - (days - 1));
  const endDate = end.toISOString().slice(0, 10);
  return { startDate: start.toISOString().slice(0, 10), endDate, dataThrough: endDate };
}
