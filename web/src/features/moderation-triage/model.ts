export type TriageFlagId =
  | "scam_or_broker"
  | "sensitive_document_exposure"
  | "insufficient_or_unclear_info"
  | "image_text_mismatch"
  | "inappropriate_or_off_topic";

export type TriageFlagSeverity = "high" | "medium" | "ok";

export type ModerationRecommendation = "likely_safe" | "needs_review" | "likely_reject";

export type TriageStorageBackend = "supabase" | "memory_fallback";

export interface ModerationTriageFlag {
  id: TriageFlagId;
  label: string;
  severity: TriageFlagSeverity;
  probability: number;
  confidence: number;
  rejectionClause: string;
}

export interface ModerationTriageResult {
  listingId: string;
  listingUpdatedAt: string;
  model: string;
  summaryModel: string | null;
  recommendation: ModerationRecommendation;
  riskScore: number;
  riskConfidence: number;
  flags: ModerationTriageFlag[];
  summary: string | null;
  reviewPoints: string[];
  suggestedRejectionReason: string | null;
  analyzedImageCount: number;
  totalImageCount: number;
  skippedImageCount: number;
  reportsAnalyzedCount: number;
  inputTokens: number | null;
  summaryInputTokens: number | null;
  summaryOutputTokens: number | null;
  evaluatedAt: string;
  cached: boolean;
  storage: TriageStorageBackend;
}

export interface RawNoulAnswer {
  type: "noul";
  noul: number;
  confidence: number;
}

export interface RawScoreAnswer {
  type: "score";
  score: number;
  confidence: number;
  probabilities?: Record<string, number>;
}

export type RawDecisionAnswers = Record<string, unknown>;

export interface TriageDbRow {
  listing_id: string;
  listing_updated_at: string;
  decision_model: string;
  summary_model: string | null;
  recommendation: ModerationRecommendation;
  risk_score: number;
  risk_confidence: number;
  flags: ModerationTriageFlag[];
  summary_text: string | null;
  review_points: string[];
  suggested_rejection_reason: string | null;
  analyzed_image_count: number;
  total_image_count: number;
  skipped_image_count: number;
  reports_analyzed_count: number;
  decision_input_tokens: number | null;
  summary_input_tokens: number | null;
  summary_output_tokens: number | null;
  evaluated_at: string;
  updated_at: string;
}

interface FlagMetadataEntry {
  label: string;
  rejectionClause: string;
  critical: boolean;
}

export const FLAG_ORDER: readonly TriageFlagId[] = [
  "scam_or_broker",
  "sensitive_document_exposure",
  "insufficient_or_unclear_info",
  "image_text_mismatch",
  "inappropriate_or_off_topic",
] as const;

export const FLAG_METADATA: Readonly<Record<TriageFlagId, FlagMetadataEntry>> = {
  scam_or_broker: {
    label: "Nghi vấn môi giới / lừa đảo",
    rejectionClause:
      "Thông tin giá hoặc mô tả có dấu hiệu bất thường, cần xác thực rõ tính chính chủ",
    critical: true,
  },
  sensitive_document_exposure: {
    label: "Lộ giấy tờ / thông tin nhạy cảm",
    rejectionClause:
      "Nội dung hoặc hình ảnh có dấu hiệu để lộ giấy tờ cá nhân nhạy cảm (CCCD, thẻ sinh viên)",
    critical: true,
  },
  insufficient_or_unclear_info: {
    label: "Thiếu thông tin phòng / chi phí",
    rejectionClause:
      "Thiếu thông tin cơ bản về phòng trọ, địa chỉ hoặc chi phí điện nước chưa rõ ràng",
    critical: false,
  },
  image_text_mismatch: {
    label: "Ảnh chưa khớp mô tả",
    rejectionClause:
      "Hình ảnh đính kèm chưa khớp với mô tả phòng hoặc chưa thể hiện rõ thực tế phòng",
    critical: false,
  },
  inappropriate_or_off_topic: {
    label: "Nội dung không phù hợp / sai mục",
    rejectionClause:
      "Nội dung tin đăng không phù hợp với quy định mục Ghép trọ dành cho sinh viên UTH",
    critical: true,
  },
};

const VALID_RECOMMENDATIONS = new Set<string>(["likely_safe", "needs_review", "likely_reject"]);
const VALID_FLAG_IDS = new Set<string>(FLAG_ORDER);
const VALID_SEVERITIES = new Set<string>(["high", "medium", "ok"]);

function clampUnit(value: number): number {
  if (!Number.isFinite(value)) throw new Error("INVALID_DECISION_RESPONSE");
  return Math.min(1, Math.max(0, value));
}

function readNoulAnswer(answers: Record<string, unknown>, key: TriageFlagId): RawNoulAnswer {
  const raw = answers[key];
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
    throw new Error("INVALID_DECISION_RESPONSE");
  }
  const obj = raw as Record<string, unknown>;
  if (obj.type !== "noul" || typeof obj.noul !== "number" || typeof obj.confidence !== "number") {
    throw new Error("INVALID_DECISION_RESPONSE");
  }
  return {
    type: "noul",
    noul: clampUnit(obj.noul),
    confidence: clampUnit(obj.confidence),
  };
}

function readScoreAnswer(answers: Record<string, unknown>, key: string): RawScoreAnswer {
  const raw = answers[key];
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
    throw new Error("INVALID_DECISION_RESPONSE");
  }
  const obj = raw as Record<string, unknown>;
  if (
    obj.type !== "score" ||
    typeof obj.score !== "number" ||
    !Number.isFinite(obj.score) ||
    typeof obj.confidence !== "number"
  ) {
    throw new Error("INVALID_DECISION_RESPONSE");
  }
  return {
    type: "score",
    score: Math.min(2, Math.max(0, obj.score)),
    confidence: clampUnit(obj.confidence),
  };
}

function classifySeverity(probability: number, critical: boolean): TriageFlagSeverity {
  if (critical) {
    if (probability >= 0.65) return "high";
    if (probability >= 0.35) return "medium";
    return "ok";
  }
  if (probability >= 0.70) return "high";
  if (probability >= 0.40) return "medium";
  return "ok";
}

const SEVERITY_RANK: Readonly<Record<TriageFlagSeverity, number>> = {
  high: 0,
  medium: 1,
  ok: 2,
};

export function buildModerationTriageResult(params: {
  listingId: string;
  listingUpdatedAt?: string;
  model: string;
  answers: Record<string, unknown>;
  analyzedImageCount: number;
  totalImageCount: number;
  skippedImageCount: number;
  reportsAnalyzedCount: number;
  inputTokens: number | null;
  cached?: boolean;
  storage?: TriageStorageBackend;
  now?: Date;
}): ModerationTriageResult {
  const overallRisk = readScoreAnswer(params.answers, "overall_risk");
  const riskScore = Math.round(clampUnit(overallRisk.score / 2) * 100);
  const riskConfidence = overallRisk.confidence;

  const flags: ModerationTriageFlag[] = FLAG_ORDER.map((id) => {
    const meta = FLAG_METADATA[id];
    const ans = readNoulAnswer(params.answers, id);
    return {
      id,
      label: meta.label,
      severity: classifySeverity(ans.noul, meta.critical),
      probability: ans.noul,
      confidence: ans.confidence,
      rejectionClause: meta.rejectionClause,
    };
  });

  flags.sort((a, b) => {
    const rankDiff = SEVERITY_RANK[a.severity] - SEVERITY_RANK[b.severity];
    if (rankDiff !== 0) return rankDiff;
    return b.probability - a.probability;
  });

  const highFlags = flags.filter((f) => f.severity === "high");
  const mediumFlags = flags.filter((f) => f.severity === "medium");
  const hasCriticalHigh = highFlags.some((f) => FLAG_METADATA[f.id].critical);

  let recommendation: ModerationRecommendation;
  if (hasCriticalHigh || riskScore >= 70 || highFlags.length >= 2) {
    recommendation = "likely_reject";
  } else if (
    highFlags.length > 0 ||
    mediumFlags.length > 0 ||
    riskScore >= 35 ||
    riskConfidence < 0.60
  ) {
    recommendation = "needs_review";
  } else {
    recommendation = "likely_safe";
  }

  const actionableFlags =
    highFlags.length > 0
      ? highFlags
      : recommendation !== "likely_safe"
        ? mediumFlags
        : [];

  const suggestedRejectionReason =
    recommendation === "likely_safe" || actionableFlags.length === 0
      ? null
      : `Tin chưa đạt yêu cầu kiểm duyệt: ${actionableFlags
          .slice(0, 3)
          .map((f) => f.rejectionClause)
          .join("; ")}.`;

  const evaluatedAt = (params.now ?? new Date()).toISOString();

  return {
    listingId: params.listingId,
    listingUpdatedAt: params.listingUpdatedAt ?? evaluatedAt,
    model: params.model,
    summaryModel: null,
    recommendation,
    riskScore,
    riskConfidence,
    flags,
    summary: null,
    reviewPoints: [],
    suggestedRejectionReason,
    analyzedImageCount: params.analyzedImageCount,
    totalImageCount: params.totalImageCount,
    skippedImageCount: params.skippedImageCount,
    reportsAnalyzedCount: params.reportsAnalyzedCount,
    inputTokens: params.inputTokens,
    summaryInputTokens: null,
    summaryOutputTokens: null,
    evaluatedAt,
    cached: params.cached ?? false,
    storage: params.storage ?? "memory_fallback",
  };
}

export function isTriageCacheFresh(
  cachedUpdatedAt: string | null | undefined,
  listingUpdatedAt: string | null | undefined,
): boolean {
  if (typeof cachedUpdatedAt !== "string" || typeof listingUpdatedAt !== "string") {
    return false;
  }
  const a = cachedUpdatedAt.trim();
  const b = listingUpdatedAt.trim();
  if (!a || !b) return false;
  const parsedA = Date.parse(a);
  const parsedB = Date.parse(b);
  if (Number.isFinite(parsedA) && Number.isFinite(parsedB)) {
    return parsedA === parsedB;
  }
  return a === b;
}

export function toTriageDbRow(result: ModerationTriageResult): TriageDbRow {
  return {
    listing_id: result.listingId,
    listing_updated_at: result.listingUpdatedAt,
    decision_model: result.model,
    summary_model: null,
    recommendation: result.recommendation,
    risk_score: result.riskScore,
    risk_confidence: result.riskConfidence,
    flags: result.flags,
    summary_text: null,
    review_points: [],
    suggested_rejection_reason: result.suggestedRejectionReason,
    analyzed_image_count: result.analyzedImageCount,
    total_image_count: result.totalImageCount,
    skipped_image_count: result.skippedImageCount,
    reports_analyzed_count: result.reportsAnalyzedCount,
    decision_input_tokens: result.inputTokens,
    summary_input_tokens: null,
    summary_output_tokens: null,
    evaluated_at: result.evaluatedAt,
    updated_at: result.evaluatedAt,
  };
}

export function fromTriageDbRow(
  row: unknown,
  storage: TriageStorageBackend = "supabase",
): ModerationTriageResult | null {
  if (!row || typeof row !== "object" || Array.isArray(row)) return null;
  const r = row as Record<string, unknown>;
  if (
    typeof r.listing_id !== "string" ||
    typeof r.listing_updated_at !== "string" ||
    typeof r.decision_model !== "string" ||
    typeof r.recommendation !== "string" ||
    !VALID_RECOMMENDATIONS.has(r.recommendation) ||
    typeof r.risk_score !== "number" ||
    !Number.isFinite(r.risk_score) ||
    typeof r.risk_confidence !== "number" ||
    !Number.isFinite(r.risk_confidence) ||
    !Array.isArray(r.flags)
  ) {
    return null;
  }

  const flags: ModerationTriageFlag[] = [];
  for (const item of r.flags) {
    if (!item || typeof item !== "object" || Array.isArray(item)) return null;
    const f = item as Record<string, unknown>;
    if (
      typeof f.id !== "string" ||
      !VALID_FLAG_IDS.has(f.id) ||
      typeof f.label !== "string" ||
      typeof f.severity !== "string" ||
      !VALID_SEVERITIES.has(f.severity) ||
      typeof f.probability !== "number" ||
      !Number.isFinite(f.probability) ||
      typeof f.confidence !== "number" ||
      !Number.isFinite(f.confidence) ||
      typeof f.rejectionClause !== "string"
    ) {
      return null;
    }
    flags.push({
      id: f.id as TriageFlagId,
      label: f.label,
      severity: f.severity as TriageFlagSeverity,
      probability: f.probability,
      confidence: f.confidence,
      rejectionClause: f.rejectionClause,
    });
  }

  return {
    listingId: r.listing_id,
    listingUpdatedAt: r.listing_updated_at,
    model: r.decision_model,
    summaryModel: null,
    recommendation: r.recommendation as ModerationRecommendation,
    riskScore: Math.round(Math.min(100, Math.max(0, r.risk_score))),
    riskConfidence: Math.min(1, Math.max(0, r.risk_confidence)),
    flags,
    summary: null,
    reviewPoints: [],
    suggestedRejectionReason:
      typeof r.suggested_rejection_reason === "string" && r.suggested_rejection_reason.trim()
        ? r.suggested_rejection_reason
        : null,
    analyzedImageCount: typeof r.analyzed_image_count === "number" ? r.analyzed_image_count : 0,
    totalImageCount: typeof r.total_image_count === "number" ? r.total_image_count : 0,
    skippedImageCount: typeof r.skipped_image_count === "number" ? r.skipped_image_count : 0,
    reportsAnalyzedCount: typeof r.reports_analyzed_count === "number" ? r.reports_analyzed_count : 0,
    inputTokens: typeof r.decision_input_tokens === "number" ? r.decision_input_tokens : null,
    summaryInputTokens: null,
    summaryOutputTokens: null,
    evaluatedAt: typeof r.evaluated_at === "string" ? r.evaluated_at : r.listing_updated_at,
    cached: true,
    storage,
  };
}
