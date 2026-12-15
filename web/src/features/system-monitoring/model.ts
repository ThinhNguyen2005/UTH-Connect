export type MonitoringDays = 7 | 30 | 90;

export type MonitoringMetric = {
  label: string;
  value: number | null;
  unit: "count" | "seconds" | "ms" | "percent";
};

export type MonitoringGroup = {
  label: string;
  rows: { label: string; value: number }[];
};

export type MonitoringSection = {
  state: "ready" | "empty" | "unavailable" | "error" | "quota";
  fetchedAt: string | null;
  dataThrough?: string | null;
  timezone?: string;
  stale?: boolean;
  staleReason?: "error" | "quota" | "unavailable";
  limited?: boolean;
  metrics: MonitoringMetric[];
  groups: MonitoringGroup[];
};

export type MonitoringReport = {
  days: MonitoringDays;
  analytics: MonitoringSection;
  stability: MonitoringSection;
  performance: MonitoringSection;
  firebaseConsoleUrl: string | null;
};
