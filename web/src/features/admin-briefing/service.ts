import { createHash } from "node:crypto";
import { GoogleGenAI } from "@google/genai";
import type { ModerationTriageConfig } from "@/features/moderation-triage/config";
import { readMonitoringConfig } from "@/features/system-monitoring/config";
import type { MonitoringDays, MonitoringSection } from "@/features/system-monitoring/model";
import { getMonitoringReport } from "@/features/system-monitoring/service";
import {
  loadOperationsDashboardWithClient,
  type OperationsDashboardClient,
  type OperationsDateRange,
} from "@/utils/operationsDashboardCore";
import {
  ALLOWED_ACTION_TARGETS,
  parseAdminBriefingJson,
  type AdminBriefingResult,
  type AdminBriefingScope,
} from "./model";

export const BRIEFING_CACHE_TTL_MS = 5 * 60 * 1000;
export const BRIEFING_TIMEOUT_MS = 15_000;
const MAX_BRIEFING_CACHE_ENTRIES = 50;

export interface BriefingRequest {
  model: string;
  input: string;
  system_instruction: string;
  store: false;
  response_format: {
    type: "text";
    mime_type: "application/json";
    schema: Record<string, unknown>;
  };
  generation_config: {
    temperature: number;
    max_output_tokens: number;
  };
}

export interface BriefingResponse {
  output_text: string | null;
  usage?: {
    total_input_tokens?: number;
    total_output_tokens?: number;
  };
}

interface CacheEntry {
  expiresAtMs: number;
  value: AdminBriefingResult;
}

const briefingCache = new Map<string, CacheEntry>();

export function clearAdminBriefingCache(): void {
  briefingCache.clear();
}

export const BRIEFING_JSON_SCHEMA: Record<string, unknown> = {
  type: "object",
  properties: {
    headline: { type: "string" },
    summary: { type: "string" },
    highlights: {
      type: "array",
      items: { type: "string" },
    },
    next_actions: {
      type: "array",
      items: {
        type: "object",
        properties: {
          priority: { type: "string", enum: ["high", "medium", "low"] },
          title: { type: "string" },
          reason: { type: "string" },
          target_key: {
            type: "string",
            enum: Object.keys(ALLOWED_ACTION_TARGETS),
          },
        },
        required: ["priority", "title", "reason", "target_key"],
        additionalProperties: false,
      },
    },
  },
  required: ["headline", "summary", "highlights", "next_actions"],
  additionalProperties: false,
};

export const BRIEFING_SYSTEM_INSTRUCTION =
  "Bạn là trợ lý điều hành quản trị của UTH Connect. " +
  "Chỉ phân tích các số liệu tổng hợp được cung cấp trong JSON đầu vào, không suy đoán hay bịa đặt số liệu chưa có. " +
  "Nếu một nguồn dữ liệu ở trạng thái error/unavailable/missing_export, hãy nêu rõ nguồn đó chưa sẵn sàng. " +
  "Trả về JSON theo schema bằng tiếng Việt ngắn gọn, trực diện cho quản trị viên: " +
  "`headline` tiêu đề 1 dòng tóm tắt trạng thái chính; " +
  "`summary` đoạn tóm tắt 2-3 câu về bức tranh tổng quan và điểm nghẽn nổi bật; " +
  "`highlights` tối đa 3 gạch đầu dòng ngắn gọn nêu điểm đáng chú ý; " +
  "`next_actions` tối đa 3 hành động cụ thể Admin nên làm tiếp theo, chỉ chọn `target_key` nằm trong danh sách cho phép.";

interface CountQueryClient {
  from(table: string): {
    select(
      columns: string,
      options?: { count?: "exact"; head?: boolean },
    ): PromiseLike<{ count: number | null; data: unknown; error: unknown | null }> & {
      eq(column: string, value: string | boolean): unknown;
      gt(column: string, value: number): unknown;
      in(column: string, values: string[]): unknown;
    };
  };
}

export async function collectOperationsBriefingData(
  client: OperationsDashboardClient & CountQueryClient,
  range: OperationsDateRange,
): Promise<Record<string, unknown>> {
  const snapshot = await loadOperationsDashboardWithClient(range, client);
  let aiHousingTags: Record<string, number> | null = null;

  try {
    const { data, error } = await client
      .from("housing_moderation_triage")
      .select("recommendation");
    if (!error && Array.isArray(data)) {
      const counts = { likely_safe: 0, needs_review: 0, likely_reject: 0 };
      for (const row of data) {
        if (!row || typeof row !== "object") continue;
        const r = row as Record<string, unknown>;
        const rec = r.recommendation;
        if (rec === "likely_safe" || rec === "needs_review" || rec === "likely_reject") {
          counts[rec] += 1;
        }
      }
      aiHousingTags = counts;
    }
  } catch {
    aiHousingTags = null;
  }

  return {
    scope: "operations",
    range: snapshot.range,
    metrics: snapshot.metrics,
    activity: {
      newAccounts: {
        current: snapshot.activity.newAccounts.current,
        previous: snapshot.activity.newAccounts.previous,
      },
      activeRegistrations: {
        current: snapshot.activity.activeRegistrations.current,
        previous: snapshot.activity.activeRegistrations.previous,
      },
      incidentsSubmitted: {
        current: snapshot.activity.incidentsSubmitted.current,
        previous: snapshot.activity.incidentsSubmitted.previous,
      },
    },
    roleDistribution: snapshot.roleDistribution,
    accountVerification: snapshot.accountVerification,
    queues: snapshot.queues,
    eventCapacitySummary:
      snapshot.eventCapacity.status === "available"
        ? snapshot.eventCapacity.events.map((ev) => ({
            title: ev.title,
            capacityStatus: ev.capacityStatus,
            occupancyPercent: ev.occupancyPercent,
            remainingPlaces: ev.remainingPlaces,
          }))
        : { status: snapshot.eventCapacity.status },
    aiHousingTags,
  };
}

function compactMonitoringSection(section: MonitoringSection) {
  return {
    state: section.state,
    dataThrough: section.dataThrough ?? null,
    stale: Boolean(section.stale),
    staleReason: section.staleReason ?? null,
    unavailableReason: section.unavailableReason ?? null,
    limited: Boolean(section.limited),
    metrics: section.metrics,
    groups: section.groups.map((g) => ({
      label: g.label,
      rows: g.rows.slice(0, 5),
    })),
    trendDaysCount: section.trend?.length ?? 0,
  };
}

export async function collectMonitoringBriefingData(
  days: MonitoringDays,
  oidcToken: string | null,
): Promise<Record<string, unknown>> {
  const report = await getMonitoringReport(days, readMonitoringConfig(), oidcToken);
  return {
    scope: "monitoring",
    days: report.days,
    analytics: compactMonitoringSection(report.analytics),
    stability: compactMonitoringSection(report.stability),
    performance: compactMonitoringSection(report.performance),
  };
}

async function safeCount(
  run: () => PromiseLike<{ count: number | null; error: unknown | null }>,
): Promise<number | null> {
  try {
    const { count, error } = await run();
    return !error && typeof count === "number" ? count : null;
  } catch {
    return null;
  }
}

export async function collectReportsBriefingData(
  client: CountQueryClient,
): Promise<Record<string, unknown>> {
  type CountQuery = PromiseLike<{ count: number | null; error: unknown | null }>;
  const [
    totalEvents,
    totalProfiles,
    pendingVerification,
    pendingHousing,
    openHousing,
    reportedHousing,
    totalBooks,
    unresolvedIncidents,
  ] = await Promise.all([
    safeCount(() => client.from("events").select("id", { count: "exact", head: true })),
    safeCount(() => client.from("profiles").select("id", { count: "exact", head: true })),
    safeCount(() =>
      client
        .from("student_verification_requests")
        .select("id", { count: "exact", head: true })
        .eq("status", "PENDING") as unknown as CountQuery,
    ),
    safeCount(() =>
      client
        .from("housing_posts")
        .select("id", { count: "exact", head: true })
        .eq("status", "PENDING") as unknown as CountQuery,
    ),
    safeCount(() =>
      client
        .from("housing_posts")
        .select("id", { count: "exact", head: true })
        .eq("status", "OPEN") as unknown as CountQuery,
    ),
    safeCount(() =>
      client
        .from("housing_posts")
        .select("id", { count: "exact", head: true })
        .gt("report_count", 0) as unknown as CountQuery,
    ),
    safeCount(() => client.from("book_listings").select("id", { count: "exact", head: true })),
    safeCount(() =>
      client
        .from("incident_reports")
        .select("id", { count: "exact", head: true })
        .in("status", ["SUBMITTED", "ACKNOWLEDGED", "IN_PROGRESS", "REOPENED"]) as unknown as CountQuery,
    ),
  ]);

  return {
    scope: "reports",
    counts: {
      totalEvents,
      totalProfiles,
      pendingVerification,
      pendingHousing,
      openHousing,
      reportedHousing,
      totalBooks,
      unresolvedIncidents,
    },
  };
}

export async function generateAdminBriefing(params: {
  scope: AdminBriefingScope;
  cacheKey: string;
  contextData: Record<string, unknown>;
  config: ModerationTriageConfig;
  actorId?: string;
  actorScope?: "admin" | "technical-admin";
  force?: boolean;
  briefingRunner?: (req: BriefingRequest) => Promise<BriefingResponse>;
  now?: () => Date;
}): Promise<AdminBriefingResult> {
  if (!params.config.apiKey) {
    throw new Error("AI_NOT_CONFIGURED");
  }

  const nowDate = params.now ? params.now() : new Date();
  const nowMs = nowDate.getTime();
  const inputFingerprint = createHash("sha256")
    .update(JSON.stringify(params.contextData))
    .digest("hex")
    .slice(0, 16);
  const fullCacheKey = [
    params.scope,
    params.actorScope ?? "admin",
    params.actorId ?? "default-admin",
    params.cacheKey,
    params.config.summaryModel,
    inputFingerprint,
  ].join(":");

  if (!params.force) {
    const cached = briefingCache.get(fullCacheKey);
    if (cached && cached.expiresAtMs > nowMs) {
      return { ...cached.value, cached: true };
    }
  }

  const runner =
    params.briefingRunner ??
    (async (req: BriefingRequest): Promise<BriefingResponse> => {
      const ai = new GoogleGenAI({
        apiKey: params.config.apiKey!,
        httpOptions: { timeout: BRIEFING_TIMEOUT_MS },
      });
      const interaction = await ai.interactions.create({
        model: req.model,
        input: req.input,
        system_instruction: req.system_instruction,
        store: req.store,
        response_format: req.response_format,
        generation_config: req.generation_config,
      });
      return {
        output_text: interaction.output_text ?? null,
        usage: interaction.usage,
      };
    });

  const response = await runner({
    model: params.config.summaryModel,
    input: `Dữ liệu tổng hợp (${params.scope}):\n${JSON.stringify(params.contextData)}`,
    system_instruction: BRIEFING_SYSTEM_INSTRUCTION,
    store: false,
    response_format: {
      type: "text",
      mime_type: "application/json",
      schema: BRIEFING_JSON_SCHEMA,
    },
    generation_config: {
      temperature: 0.2,
      max_output_tokens: 450,
    },
  });

  const parsed = parseAdminBriefingJson(response.output_text, {
    scope: params.scope,
    model: params.config.summaryModel,
    inputTokens:
      typeof response.usage?.total_input_tokens === "number"
        ? response.usage.total_input_tokens
        : null,
    outputTokens:
      typeof response.usage?.total_output_tokens === "number"
        ? response.usage.total_output_tokens
        : null,
    now: nowDate,
  });

  if (!parsed) {
    throw new Error("INVALID_BRIEFING_RESPONSE");
  }

  if (briefingCache.has(fullCacheKey)) {
    briefingCache.delete(fullCacheKey);
  } else if (briefingCache.size >= MAX_BRIEFING_CACHE_ENTRIES) {
    const oldest = briefingCache.keys().next().value;
    if (typeof oldest === "string") {
      briefingCache.delete(oldest);
    }
  }
  briefingCache.set(fullCacheKey, {
    expiresAtMs: nowMs + BRIEFING_CACHE_TTL_MS,
    value: parsed,
  });

  return parsed;
}
