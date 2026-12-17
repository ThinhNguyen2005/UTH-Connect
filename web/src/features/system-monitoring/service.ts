import "server-only";
import { loadAnalyticsSection } from "./analytics";
import { getGoogleAccessToken, getBigQueryAccessToken } from "./auth";
import type { MonitoringConfig } from "./config";
import { completedDateRange } from "./config";
import { loadBigQuerySections } from "./bigquery";
import type { MonitoringDays, MonitoringReport, MonitoringSection } from "./model";

const CACHE_TTL_MS = 300_000;
const MAX_STALE_MS = 900_000;
const MAX_CACHE_ENTRIES = 3;
const sectionNames = ["analytics", "stability", "performance"] as const;
type SectionName = typeof sectionNames[number];
type Entry = {
  report: MonitoringReport;
  sectionStoredAt: Record<SectionName, number>;
  checkedAt: Record<SectionName, number>;
  failures: Partial<Record<SectionName, MonitoringSection>>;
};
const cache = new Map<string, Entry>();
const pending = new Map<string, Promise<MonitoringReport>>();

function emptySection(state: MonitoringSection["state"], now: string | null = null): MonitoringSection {
  return { state, fetchedAt: now, metrics: [], groups: [] };
}

export function unavailableMonitoringReport(days: MonitoringDays, firebaseProjectId?: string | null): MonitoringReport {
  return {
    days,
    analytics: emptySection("unavailable"),
    stability: emptySection("unavailable"),
    performance: emptySection("unavailable"),
    firebaseConsoleUrl: firebaseProjectId ? `https://console.firebase.google.com/project/${firebaseProjectId}/overview` : null,
  };
}

async function refresh(
  days: MonitoringDays,
  config: MonitoringConfig,
  oidcToken: string | null,
): Promise<MonitoringReport> {
  const fetchedAt = new Date().toISOString();
  const analyticsTask = config.propertyId && config.androidStreamId && config.timezone
    ? getGoogleAccessToken(oidcToken, config)
      .then(token => loadAnalyticsSection(days, config, token))
      .catch(() => emptySection("unavailable", fetchedAt))
    : Promise.resolve(emptySection("unavailable"));
  const bigQueryTask = loadBigQuerySections(days, () => getBigQueryAccessToken(oidcToken, config))
    .catch(() => ({ stability: emptySection("unavailable", fetchedAt), performance: emptySection("unavailable", fetchedAt) }));
  const [analytics, bigQuery] = await Promise.all([analyticsTask, bigQueryTask]);
  return {
    days, analytics, stability: bigQuery.stability, performance: bigQuery.performance,
    firebaseConsoleUrl: config.firebaseProjectId
      ? `https://console.firebase.google.com/project/${config.firebaseProjectId}/overview`
      : null,
  };
}

function cacheKey(days: MonitoringDays, config: MonitoringConfig, now: number) {
  const dateKey = config.timezone
    ? completedDateRange(days, config.timezone, new Date(now)).dataThrough
    : new Date(now).toISOString().slice(0, 10);
  return [
    config.propertyId, config.androidStreamId, config.timezone, config.wifAudience, config.serviceAccountEmail,
    process.env.OBSERVABILITY_BQ_PROJECT, process.env.OBSERVABILITY_BQ_STABILITY_VIEW,
    process.env.OBSERVABILITY_BQ_PERFORMANCE_VIEW, process.env.OBSERVABILITY_BQ_LOCATION,
    config.firebaseProjectId, days, dateKey,
  ].join(":");
}

function isFailure(section: MonitoringSection) {
  return section.state === "error" || section.state === "quota" || section.state === "unavailable";
}

export function getMonitoringReport(
  days: MonitoringDays,
  config: MonitoringConfig,
  oidcToken: string | null,
  now = Date.now(),
): Promise<MonitoringReport> {
  const key = cacheKey(days, config, now);
  const previous = cache.get(key);
  if (previous) {
    const report = { ...previous.report };
    let needsRefresh = false;
    for (const name of sectionNames) {
      if (now - previous.checkedAt[name] >= CACHE_TTL_MS) {
        needsRefresh = true;
        continue;
      }
      if (report[name].stale && now - previous.sectionStoredAt[name] > MAX_STALE_MS) {
        report[name] = previous.failures[name] ?? emptySection("unavailable");
      }
    }
    if (!needsRefresh) return Promise.resolve(report);
  }
  const inflight = pending.get(key);
  if (inflight) return inflight;
  const task = refresh(days, config, oidcToken).then(fresh => {
    const report = { ...fresh };
    const sectionStoredAt = { ...(previous?.sectionStoredAt ?? { analytics: 0, stability: 0, performance: 0 }) };
    const checkedAt = { ...(previous?.checkedAt ?? { analytics: 0, stability: 0, performance: 0 }) };
    const failures = { ...(previous?.failures ?? {}) };
    for (const name of sectionNames) {
      const newSection = fresh[name];
      const oldSection = previous?.report[name];
      const oldAge = previous ? now - previous.sectionStoredAt[name] : Number.POSITIVE_INFINITY;
      if (isFailure(newSection) && oldSection && oldAge <= MAX_STALE_MS && !isFailure(oldSection)) {
        report[name] = { ...oldSection, stale: true, staleReason: newSection.state as "error" | "quota" | "unavailable" };
        failures[name] = newSection;
      } else {
        report[name] = newSection;
        sectionStoredAt[name] = now;
        delete failures[name];
      }
      checkedAt[name] = now;
    }
    cache.delete(key);
    cache.set(key, { report, sectionStoredAt, checkedAt, failures });
    while (cache.size > MAX_CACHE_ENTRIES) cache.delete(cache.keys().next().value as string);
    return report;
  }).finally(() => pending.delete(key));
  pending.set(key, task);
  return task;
}

export function clearMonitoringCacheForTests() {
  cache.clear();
  pending.clear();
}
