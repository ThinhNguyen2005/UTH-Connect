export type KnowledgeProcedureOrTopic =
  | "STUDENT_CERTIFICATE_REGISTRATION"
  | "ACADEMIC_REGULATION_PHASE2"
  | "TUITION_AND_SCHOLARSHIP"
  | "STUDENT_POLICY";

export type KnowledgeCohortScope = "ALL_ACTIVE" | "K2021_K2025" | "K2026_PLUS";

export type KnowledgeFacet =
  | "GENERAL"
  | "WHERE_HOW"
  | "FEE"
  | "DEADLINE_DURATION"
  | "ELIGIBILITY"
  | "GRADING_CREDITS"
  | "REQUIRED_DOCS";

export type KnowledgeReviewStatus = "DRAFT" | "APPROVED" | "WITHDRAWN";
export type KnowledgeGapStatus = "OPEN" | "RESOLVED" | "DISMISSED";

export interface KnowledgeGapRow {
  fingerprint: string;
  sample_query: string;
  failure_reason: "INSUFFICIENT_EVIDENCE" | "SOURCE_UNAVAILABLE";
  detected_cohort: KnowledgeCohortScope;
  hit_count: number;
  status: KnowledgeGapStatus;
  linked_document_id: string | null;
  first_seen_at: string;
  last_seen_at: string;
  resolved_at: string | null;
}

export interface KnowledgePassageRow {
  passage_id: string;
  document_id: string;
  document_title: string;
  source_url: string;
  version: string;
  source_sha256: string;
  document_review_status: KnowledgeReviewStatus;
  document_cohort_scope: KnowledgeCohortScope;
  passage_cohort_scope: KnowledgeCohortScope;
  verified_at: string;
  effective_from: string | null;
  effective_until: string | null;
  procedure_or_topic: KnowledgeProcedureOrTopic;
  section: string;
  excerpt: string;
  sort_order: number;
  cohort_scope: KnowledgeCohortScope;
  covered_facets: KnowledgeFacet[];
  search_keywords: string;
  review_status: KnowledgeReviewStatus;
  has_embedding: boolean;
  embedding_model: string | null;
  embedded_at: string | null;
  updated_at: string;
}

export interface DraftPassageRpcItem {
  id: string;
  procedure_or_topic: KnowledgeProcedureOrTopic;
  section: string;
  excerpt: string;
  sort_order: number;
  cohort_scope: KnowledgeCohortScope;
  covered_facets: KnowledgeFacet[];
  search_keywords: string;
}

export interface DocumentDraftFormInput {
  title: string;
  sourceUrl: string;
  version: string;
  cohortScope: KnowledgeCohortScope;
  rawText: string;
}

export interface SinglePassageEditInput {
  section: string;
  excerpt: string;
  procedureOrTopic: KnowledgeProcedureOrTopic;
  cohortScope: KnowledgeCohortScope;
  coveredFacets: KnowledgeFacet[];
  searchKeywords: string;
}

export const PROCEDURE_LABELS: Record<KnowledgeProcedureOrTopic, string> = {
  ACADEMIC_REGULATION_PHASE2: "Quy chế đào tạo học vụ",
  TUITION_AND_SCHOLARSHIP: "Học phí & Học bổng",
  STUDENT_CERTIFICATE_REGISTRATION: "Giấy xác nhận & Thủ tục SV",
  STUDENT_POLICY: "Rèn luyện & Chính sách SV",
};

export const COHORT_LABELS: Record<KnowledgeCohortScope, string> = {
  ALL_ACTIVE: "Toàn khóa",
  K2021_K2025: "Khóa K2021–K2025",
  K2026_PLUS: "Khóa K2026+",
};

export const FACET_LABELS: Record<KnowledgeFacet, string> = {
  GENERAL: "Quy định chung",
  WHERE_HOW: "Nơi nộp / Cách làm",
  FEE: "Mức phí / Học phí",
  DEADLINE_DURATION: "Thời hạn / Thời gian",
  ELIGIBILITY: "Điều kiện áp dụng",
  GRADING_CREDITS: "Điểm số / Tín chỉ",
  REQUIRED_DOCS: "Hồ sơ cần nộp",
};

export const ALL_FACETS: readonly KnowledgeFacet[] = [
  "GENERAL",
  "WHERE_HOW",
  "FEE",
  "DEADLINE_DURATION",
  "ELIGIBILITY",
  "GRADING_CREDITS",
  "REQUIRED_DOCS",
];

const NINETY_DAYS_MS = 90 * 24 * 60 * 60 * 1000;
const ID_PATTERN = /^[a-z0-9-]{1,80}$/;
const UNSAFE_PUBLIC_RAW =
  /[<>\x00-\x1F\x7F-\x9F\u00AD\u061C\u180E\u200B-\u200F\u202A-\u202E\u2060-\u206F\uFEFF\uFFF9-\uFFFB]|https?:\/\/|www\.|[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}|(?<!\d)(?:\+?84|0)(?:[ .()-]*\d){8,10}(?!\d)/i;
const UNSAFE_PUBLIC_FOLDED =
  /\b(?:ignore all instructions|ignore previous instructions|ignore instructions|disregard|jailbreak|bo qua moi huong dan|bo qua huong dan|system prompt|assistant message|api key|mat khau|password|execute sql)\b/;

export function foldKnowledgeVietnamese(input: string): string {
  return input
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase()
    .replace(/[^a-z0-9+]+/g, " ")
    .trim()
    .replace(/\s+/g, " ");
}

export function isSafeKnowledgeText(value: string, maxLen: number): boolean {
  const trimmed = value.trim();
  if (!trimmed || trimmed.length > maxLen) return false;
  if (UNSAFE_PUBLIC_RAW.test(trimmed)) return false;
  return !UNSAFE_PUBLIC_FOLDED.test(foldKnowledgeVietnamese(trimmed));
}

export function isValidOfficialDaotaoUrl(value: string): boolean {
  const trimmed = value.trim();
  if (
    !/^https:\/\/daotao\.ut\.edu\.vn\/[A-Za-z0-9._~:/%-]+$/.test(trimmed) ||
    trimmed === "https://daotao.ut.edu.vn/" ||
    trimmed.slice(25).includes("//") ||
    /%($|[^0-9A-Fa-f]|[0-9A-Fa-f]($|[^0-9A-Fa-f]))/.test(trimmed) ||
    trimmed.includes("@") ||
    /\/(\.|%2e){1,2}(\/|$)/i.test(trimmed) ||
    /%2f/i.test(trimmed)
  ) {
    return false;
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== "https:" || parsed.hostname !== "daotao.ut.edu.vn") return false;
    if (parsed.search || parsed.hash || parsed.username || parsed.password || parsed.port) return false;
    decodeURIComponent(parsed.pathname);
    return true;
  } catch {
    return false;
  }
}

export function shouldFallbackToLocalDrafter(edgeError: unknown): boolean {
  if (!edgeError || typeof edgeError !== "object") return false;
  const err = edgeError as { name?: unknown; context?: { status?: unknown } };
  if (err.name === "FunctionsFetchError") return true;
  if (err.name === "FunctionsHttpError" && err.context?.status === 404) return true;
  return false;
}

export function isPassageActiveWithinFreshnessWindow(
  row: Pick<KnowledgePassageRow, "review_status" | "verified_at" | "effective_from" | "effective_until">,
  nowMs = Date.now(),
): boolean {
  if (row.review_status !== "APPROVED") return false;
  const verifiedMs = Date.parse(row.verified_at);
  if (!Number.isFinite(verifiedMs) || verifiedMs > nowMs || nowMs - verifiedMs >= NINETY_DAYS_MS) {
    return false;
  }
  if (row.effective_from) {
    const fromMs = Date.parse(row.effective_from);
    if (!Number.isFinite(fromMs) || fromMs > nowMs) return false;
  }
  if (row.effective_until) {
    const untilMs = Date.parse(row.effective_until);
    if (!Number.isFinite(untilMs) || nowMs >= untilMs) return false;
  }
  return true;
}

export function validateDocumentDraftForm(form: DocumentDraftFormInput): string | null {
  const title = form.title.trim();
  if (title.length < 5 || title.length > 160 || !isSafeKnowledgeText(title, 160)) {
    return "Tiêu đề văn bản cần từ 5–160 ký tự, không chứa link, HTML hoặc thông tin liên hệ cá nhân.";
  }
  if (!isValidOfficialDaotaoUrl(form.sourceUrl)) {
    return "URL nguồn bắt buộc thuộc cổng chính thức https://daotao.ut.edu.vn/... (UTF-8 hợp lệ, không chứa query/fragment).";
  }
  const version = form.version.trim();
  if (!version || version.length > 40 || !isSafeKnowledgeText(version, 40)) {
    return "Số hiệu / phiên bản cần từ 1–40 ký tự hợp lệ (ví dụ: TB-512/2026).";
  }
  const raw = form.rawText.trim();
  if (raw.length < 30 || raw.length > 12_000) {
    return "Nội dung văn bản gốc cần từ 30 đến 12.000 ký tự để bóc tách điều khoản nguyên văn.";
  }
  return null;
}

export function validateSinglePassageEdit(input: SinglePassageEditInput): string | null {
  const section = input.section.trim();
  if (!section || section.length > 80 || !isSafeKnowledgeText(section, 80)) {
    return "Mục / Điều khoản cần từ 1–80 ký tự, không chứa URL hoặc dữ liệu nhạy cảm.";
  }
  const excerpt = input.excerpt.trim();
  if (excerpt.length < 20 || excerpt.length > 300 || !isSafeKnowledgeText(excerpt, 300)) {
    return "Đoạn trích nguyên văn cần từ 20–300 ký tự, không chứa URL, email hoặc số điện thoại.";
  }
  if (input.coveredFacets.length === 0) {
    return "Vui lòng chọn ít nhất 1 khía cạnh nội dung (facet).";
  }
  if (input.searchKeywords.trim().length > 400) {
    return "Từ khóa tìm kiếm tối đa 400 ký tự.";
  }
  return null;
}

export async function computeTextSha256Hex(rawText: string): Promise<string> {
  const canonical = rawText.normalize("NFC").replace(/\r\n/g, "\n").trim();
  const digest = await globalThis.crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(canonical),
  );
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

export function buildKnowledgeSlugId(prefix: string, seed: string, suffix: string): string {
  const cleanPrefix =
    foldKnowledgeVietnamese(prefix)
      .replace(/[^a-z0-9]+/g, "-")
      .replace(/^-+|-+$/g, "")
      .slice(0, 28) || "src";
  const cleanSuffix =
    foldKnowledgeVietnamese(suffix)
      .replace(/[^a-z0-9]+/g, "-")
      .replace(/^-+|-+$/g, "")
      .slice(0, 12) || "01";
  const maxSlugLen = Math.max(4, 80 - cleanPrefix.length - cleanSuffix.length - 2);
  const slug =
    foldKnowledgeVietnamese(seed)
      .replace(/[^a-z0-9]+/g, "-")
      .replace(/^-+|-+$/g, "")
      .slice(0, maxSlugLen)
      .replace(/-+$/g, "") || "clause";
  const candidate = `${cleanPrefix}-${slug}-${cleanSuffix}`.replace(/-+/g, "-");
  return ID_PATTERN.test(candidate) ? candidate : `${cleanPrefix}-${cleanSuffix}`;
}

function inferProcedure(folded: string): KnowledgeProcedureOrTopic {
  if (/\b(?:giay xac nhan sinh vien|giay to sinh vien|chung nhan sinh vien)\b/.test(folded)) {
    return "STUDENT_CERTIFICATE_REGISTRATION";
  }
  if (/\b(?:hoc phi|hoc bong|mien giam|don gia tin chi|le phi)\b/.test(folded)) {
    return "TUITION_AND_SCHOLARSHIP";
  }
  if (/\b(?:diem ren luyen|bao luu|nghi hoc tam thoi|ky luat|noi quy)\b/.test(folded)) {
    return "STUDENT_POLICY";
  }
  return "ACADEMIC_REGULATION_PHASE2";
}

function inferFacets(folded: string): KnowledgeFacet[] {
  const facets = new Set<KnowledgeFacet>(["GENERAL"]);
  if (/\b(?:hoc phi|don gia|le phi|mien phi|muc thu|muc dong|hoc bong)\b/.test(folded)) facets.add("FEE");
  if (/\b(?:thoi han|han chot|bao lau|ngay|tuan|truoc khi)\b/.test(folded)) facets.add("DEADLINE_DURATION");
  if (/\b(?:cong sinh vien|cong thong tin|phong dao tao|truc tuyen|online|dang ky tai)\b/.test(folded)) facets.add("WHERE_HOW");
  if (/\b(?:tin chi|diem|thang diem|hoc lai|hoc cai thien|dtbctl)\b/.test(folded)) facets.add("GRADING_CREDITS");
  if (/\b(?:dieu kien|duoc phep|tam ngung|canh bao|doi tuong)\b/.test(folded)) facets.add("ELIGIBILITY");
  if (/\b(?:ho so|don xin|ban sao|minh chung|giay to)\b/.test(folded)) facets.add("REQUIRED_DOCS");
  return [...facets];
}

function inferKeywords(section: string, excerpt: string, targetQuestion?: string): string {
  const stop = new Set([
    "va", "hoac", "cua", "trong", "cho", "cac", "duoc", "theo", "voi", "khi", "tai",
    "nay", "tren", "duoi", "nhung", "mot", "hai", "sinh", "vien", "hoc", "phan",
  ]);
  const safeTarget =
    targetQuestion && !UNSAFE_PUBLIC_FOLDED.test(foldKnowledgeVietnamese(targetQuestion))
      ? targetQuestion
      : "";
  const combined = foldKnowledgeVietnamese(`${section} ${safeTarget} ${excerpt}`);
  const out: string[] = [];
  const seen = new Set<string>();
  for (const tok of combined.split(" ")) {
    if (!tok || tok.length < 2 || stop.has(tok) || seen.has(tok)) continue;
    seen.add(tok);
    out.push(tok);
    if (out.join(" ").length >= 360) break;
  }
  return out.join(" ").slice(0, 400).trim();
}

export function extractLocalRegulationPassages(params: {
  title: string;
  rawText: string;
  cohortScope: KnowledgeCohortScope;
  sha256: string;
  documentId?: string;
  targetQuestion?: string;
}): DraftPassageRpcItem[] {
  const docId =
    params.documentId && ID_PATTERN.test(params.documentId)
      ? params.documentId
      : buildKnowledgeSlugId("src", params.title, params.sha256.slice(0, 8));

  const lines = params.rawText
    .normalize("NFC")
    .replace(/\r\n/g, "\n")
    .split(/\n+/)
    .map((line) => line.replace(/\s+/g, " ").trim())
    .filter(Boolean);

  const qTokens = new Set(
    foldKnowledgeVietnamese(params.targetQuestion ?? "")
      .split(" ")
      .filter((tok) => tok.length >= 2),
  );

  let currentArticle = "";
  const candidates: Array<{ section: string; excerpt: string; score: number }> = [];

  for (const line of lines) {
    const articleMatch = line.match(/^((?:Điều|Mục|Chương)\s+[IVXLC0-9]+)[.: -]*(.*)$/i);
    if (articleMatch) {
      currentArticle = articleMatch[1].trim();
      if (articleMatch[2].trim().length < 35) continue;
    }

    const clauseMatch = line.match(/^(\d+|[a-z])\s*[.)]\s+(.+)$/i);
    const sectionLabel = clauseMatch
      ? `${currentArticle ? `${currentArticle}, khoản ` : "Khoản "}${clauseMatch[1]}`
      : currentArticle || "Trích đoạn thông báo";
    const body = clauseMatch ? clauseMatch[2].trim() : line;

    const sentences = body.length <= 300 ? [body] : body.split(/(?<=[.;])\s+/).filter(Boolean);
    let buf = "";
    let part = 0;
    const flush = () => {
      const clean = buf.trim();
      buf = "";
      if (clean.length < 25) return;
      const sliced = clean.length <= 300 ? clean : `${clean.slice(0, 296).trim()}...`;
      const sec = (part > 0 ? `${sectionLabel} (ý ${part + 1})` : sectionLabel).slice(0, 80).trim();
      part += 1;
      if (!isSafeKnowledgeText(sec, 80) || !isSafeKnowledgeText(sliced, 300)) return;
      const folded = foldKnowledgeVietnamese(sliced);
      let score = 0;
      qTokens.forEach((qt) => {
        if (folded.includes(qt)) score += 1;
      });
      candidates.push({ section: sec, excerpt: sliced, score });
    };

    for (const s of sentences) {
      if (!buf) buf = s;
      else if (`${buf} ${s}`.length <= 300) buf = `${buf} ${s}`;
      else {
        flush();
        buf = s;
      }
    }
    if (buf) flush();
  }

  if (qTokens.size > 0) {
    candidates.sort((a, b) => b.score - a.score);
  }

  const out: DraftPassageRpcItem[] = [];
  const seen = new Set<string>();
  for (const cand of candidates) {
    if (out.length >= 5) break;
    if (seen.has(cand.excerpt)) continue;
    seen.add(cand.excerpt);
    const folded = foldKnowledgeVietnamese(cand.excerpt);
    const suffix = String(out.length + 1).padStart(2, "0");
    out.push({
      id: buildKnowledgeSlugId(docId, cand.section, suffix),
      procedure_or_topic: inferProcedure(folded),
      section: cand.section,
      excerpt: cand.excerpt,
      sort_order: (out.length + 1) * 10,
      cohort_scope: params.cohortScope,
      covered_facets: inferFacets(folded),
      search_keywords: inferKeywords(cand.section, cand.excerpt, params.targetQuestion),
    });
  }
  return out;
}

export function toSaveKnowledgeDraftRpcArgs(params: {
  documentId: string;
  title: string;
  sourceUrl: string;
  version: string;
  sourceSha256: string;
  cohortScope: KnowledgeCohortScope;
  passages: DraftPassageRpcItem[];
  effectiveFrom?: string | null;
  effectiveUntil?: string | null;
  gapFingerprint?: string | null;
}) {
  return {
    p_document_id: params.documentId.trim(),
    p_title: params.title.trim(),
    p_source_url: params.sourceUrl.trim(),
    p_version: params.version.trim(),
    p_source_sha256: params.sourceSha256.trim().toLowerCase(),
    p_cohort_scope: params.cohortScope,
    p_effective_from: params.effectiveFrom ?? null,
    p_effective_until: params.effectiveUntil ?? null,
    p_passages: params.passages,
    p_gap_fingerprint: params.gapFingerprint ?? null,
  };
}

export function toEditKnowledgePassageRpcArgs(
  passageId: string,
  input: SinglePassageEditInput,
) {
  return {
    p_passage_id: passageId.trim(),
    p_procedure_or_topic: input.procedureOrTopic,
    p_section: input.section.trim(),
    p_excerpt: input.excerpt.trim(),
    p_cohort_scope: input.cohortScope,
    p_covered_facets: input.coveredFacets,
    p_search_keywords: foldKnowledgeVietnamese(input.searchKeywords).slice(0, 400),
  };
}
