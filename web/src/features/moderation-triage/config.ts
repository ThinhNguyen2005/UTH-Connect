export const DEFAULT_TRIAGE_MODEL = "gemini-decision-2" as const;
export const DEFAULT_SUMMARY_MODEL = "gemini-3.5-flash-lite" as const;

export const ALLOWED_TRIAGE_MODELS = [
  "gemini-decision-2",
  "gemini-decision-1",
] as const;

export const ALLOWED_SUMMARY_MODELS = [
  "gemini-3.5-flash-lite",
  "gemini-4-hydrogen",
] as const;

export type ModerationTriageModel = (typeof ALLOWED_TRIAGE_MODELS)[number];
export type ModerationSummaryModel = (typeof ALLOWED_SUMMARY_MODELS)[number];

export interface ModerationTriageConfig {
  apiKey: string | null;
  model: ModerationTriageModel;
  summaryModel: ModerationSummaryModel;
  supabaseUrl: string | null;
}

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function readModerationTriageConfig(
  env: NodeJS.ProcessEnv = process.env,
): ModerationTriageConfig {
  const rawKey = env.GEMINI_API_KEY?.trim() ?? "";
  const apiKey = rawKey.length >= 16 && !/\s/.test(rawKey) ? rawKey : null;

  const rawModel = env.GEMINI_TRIAGE_MODEL?.trim() ?? "";
  const model = (ALLOWED_TRIAGE_MODELS as readonly string[]).includes(rawModel)
    ? (rawModel as ModerationTriageModel)
    : DEFAULT_TRIAGE_MODEL;

  const rawSummaryModel = env.GEMINI_SUMMARY_MODEL?.trim() ?? "";
  const summaryModel = (ALLOWED_SUMMARY_MODELS as readonly string[]).includes(rawSummaryModel)
    ? (rawSummaryModel as ModerationSummaryModel)
    : DEFAULT_SUMMARY_MODEL;

  const supabaseUrl = env.NEXT_PUBLIC_SUPABASE_URL?.trim() || null;

  return { apiKey, model, summaryModel, supabaseUrl };
}

export function isValidListingId(value: unknown): value is string {
  return typeof value === "string" && UUID_PATTERN.test(value);
}
