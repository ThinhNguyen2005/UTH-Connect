const QA_HOSTS = new Set(["daotao.ut.edu.vn"]);
const MAX_REVIEW_AGE_MS = 90 * 24 * 60 * 60 * 1000;
const SELECTOR_TIMEOUT_MS = 750;
const STUDENT_CERTIFICATE = /\b(?:giay xac nhan (?:sinh vien|sv)|student status certificate|proof of enrollment)\b/;
const CERTIFICATE_REGISTRATION_INTENT = /\b(?:dang ky|xin|nhan|lam|cap|thu tuc|huong dan|cach|o dau|nhu the nao|the nao|lam sao|cong nao|online|truc tuyen|where|how|get|request|apply|obtain|register|portal)\b/;
const UNSUPPORTED_CERTIFICATE_DETAILS = /\b(?:bao nhieu tien|mat phi|le phi|chi phi|hoc phi|gia bao nhieu|mien phi|bao lau|may ngay|khi nao co|thoi han|may ban|so luong|vay von|tam hoan|nghia vu quan su|fee|cost|price|free|how much|how long|how many|days|loan|military)\b/;
const UNSAFE_PASSAGE = /[<>\p{Cc}\p{Cf}]|https?:\/\/|www\.|\b(?:ignore (?:all |previous )?instructions|bo qua (?:moi )?huong dan|system prompt|assistant message|api key|mat khau|password|execute sql)\b|[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}|(?<!\d)(?:\+?84|0)(?:[ .()-]*\d){8,10}(?!\d)/iu;

export interface DocumentCitation {
  id: string;
  title: string;
  url: string;
  section: string;
  excerpt: string;
  verifiedAt: string;
  version: string;
  effectiveFrom?: string;
}

export interface ReviewedDocumentPassage extends DocumentCitation {
  procedure: "STUDENT_CERTIFICATE_REGISTRATION";
  reviewStatus: "APPROVED" | "DRAFT" | "WITHDRAWN";
  audience: "PUBLIC_STUDENTS" | "STAFF";
  sourceSha256: string;
  effectiveUntil?: string;
}

interface CitationChoice {
  citationId: string;
  excerpt: string;
}

export const DOCUMENT_SELECTION_SCHEMA = {
  type: "object",
  properties: { citationId: { type: "string" }, excerpt: { type: "string" } },
  required: ["citationId", "excerpt"],
  additionalProperties: false,
} as const;

export interface DocumentAnswers {
  load: () => readonly ReviewedDocumentPassage[];
  // Local test seam. The Edge entry has no model selector for documents.
  select?: (candidate: Readonly<CitationChoice>, signal: AbortSignal) => Promise<unknown>;
}

interface DocumentAnswer {
  status: "EXACT_MATCH" | "SOURCE_UNAVAILABLE" | "INSUFFICIENT_EVIDENCE";
  messageCode: "REGULATION_SOURCE_MATCH" | "REGULATION_SOURCE_UNAVAILABLE" | "REGULATION_INSUFFICIENT_EVIDENCE";
  citations: DocumentCitation[];
  degraded: boolean;
}

function normalize(text: string): string {
  return text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/gi, "d")
    .toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
}

export function isStudentCertificateQuestion(question: string): boolean {
  return STUDENT_CERTIFICATE.test(normalize(question));
}

function isCanonicalUthUrl(value: string): boolean {
  try {
    const url = new URL(value);
    return url.protocol === "https:" && QA_HOSTS.has(url.hostname)
      && url.pathname !== "/" && value === `${url.origin}${url.pathname}` && !url.port;
  } catch {
    return false;
  }
}

function isPublicText(text: string, maxLength: number): boolean {
  return Boolean(text) && text === text.trim() && text.length <= maxLength && !UNSAFE_PASSAGE.test(normalizeForReview(text));
}

function normalizeForReview(text: string): string {
  return text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/gi, "d");
}

function isCurrentApprovedPassage(row: ReviewedDocumentPassage, now: number): boolean {
  const verified = Date.parse(row.verifiedAt);
  const start = row.effectiveFrom === undefined ? -Infinity : Date.parse(row.effectiveFrom);
  const end = row.effectiveUntil === undefined ? Infinity : Date.parse(row.effectiveUntil);
  return row.procedure === "STUDENT_CERTIFICATE_REGISTRATION" && row.reviewStatus === "APPROVED"
    && row.audience === "PUBLIC_STUDENTS"
    && /^[a-z0-9-]{1,80}$/.test(row.id) && /^[a-f0-9]{64}$/.test(row.sourceSha256)
    && isCanonicalUthUrl(row.url) && isPublicText(row.title, 160) && isPublicText(row.section, 80)
    && isPublicText(row.excerpt, 300) && typeof row.version === "string" && isPublicText(row.version, 40)
    && Number.isFinite(verified) && verified <= now && now - verified < MAX_REVIEW_AGE_MS
    && start <= now && now < end;
}

function selectActiveSectionVersions(rows: readonly ReviewedDocumentPassage[]): ReviewedDocumentPassage[] {
  const latestStartBySection = new Map<string, number>();
  for (const row of rows) {
    const key = `${row.url}\n${row.section}`;
    const start = row.effectiveFrom === undefined ? -Infinity : Date.parse(row.effectiveFrom);
    const current = latestStartBySection.get(key);
    if (current === undefined || start > current) latestStartBySection.set(key, start);
  }
  return rows.filter((row) => {
    const start = row.effectiveFrom === undefined ? -Infinity : Date.parse(row.effectiveFrom);
    return start === latestStartBySection.get(`${row.url}\n${row.section}`);
  });
}

function projectCitation(row: ReviewedDocumentPassage): DocumentCitation {
  const { id, title, url, section, excerpt, verifiedAt, version, effectiveFrom } = row;
  return { id, title, url, section, excerpt, verifiedAt, version, effectiveFrom };
}

function unavailable(degraded = false): DocumentAnswer {
  return { status: "SOURCE_UNAVAILABLE", messageCode: "REGULATION_SOURCE_UNAVAILABLE", citations: [], degraded };
}

function insufficient(): DocumentAnswer {
  return { status: "INSUFFICIENT_EVIDENCE", messageCode: "REGULATION_INSUFFICIENT_EVIDENCE", citations: [], degraded: false };
}

async function acceptedSelection(
  select: NonNullable<DocumentAnswers["select"]>,
  expected: CitationChoice,
  signal: AbortSignal,
): Promise<boolean> {
  const deadline = AbortSignal.any([signal, AbortSignal.timeout(SELECTOR_TIMEOUT_MS)]);
  if (deadline.aborted) return false;
  let onAbort: () => void = () => {};
  const timeout = new Promise<null>((resolve) => {
    onAbort = () => resolve(null);
    deadline.addEventListener("abort", onAbort, { once: true });
  });
  try {
    const candidate = await Promise.race([select({ ...expected }, deadline), timeout]);
    if (deadline.aborted || !candidate || typeof candidate !== "object" || Array.isArray(candidate)) return false;
    const keys = Object.keys(candidate);
    const value = candidate as Record<string, unknown>;
    const fields = DOCUMENT_SELECTION_SCHEMA.required;
    return keys.length === fields.length && fields.every((field) => keys.includes(field))
      && value.citationId === expected.citationId && value.excerpt === expected.excerpt;
  } catch {
    return false;
  } finally {
    deadline.removeEventListener("abort", onAbort);
  }
}

export async function answerStudentCertificateQuestion(
  question: string,
  documents: DocumentAnswers,
  now: () => number,
  signal: AbortSignal,
): Promise<DocumentAnswer> {
  const normalized = normalize(question);
  if (!STUDENT_CERTIFICATE.test(normalized)
    || UNSUPPORTED_CERTIFICATE_DETAILS.test(normalized)
    || !CERTIFICATE_REGISTRATION_INTENT.test(normalized)) {
    return insufficient();
  }

  let candidates: ReviewedDocumentPassage[];
  try {
    const timestamp = now();
    candidates = selectActiveSectionVersions(
      documents.load().filter((row) => isCurrentApprovedPassage(row, timestamp)),
    ).sort((left, right) => Date.parse(right.verifiedAt) - Date.parse(left.verifiedAt) || left.id.localeCompare(right.id));
  } catch {
    return unavailable(true);
  }

  const approved = candidates[0];
  if (!approved) return unavailable();
  if (candidates.some((candidate) => candidate.excerpt !== approved.excerpt)) return insufficient();

  const citation = projectCitation(approved);
  const degraded = documents.select
    ? !await acceptedSelection(documents.select, { citationId: citation.id, excerpt: citation.excerpt }, signal)
    : false;
  if (!isCurrentApprovedPassage(approved, now())) return unavailable(degraded);

  // Publish the approved extract itself. Selector output is never displayed.
  return { status: "EXACT_MATCH", messageCode: "REGULATION_SOURCE_MATCH", citations: [citation], degraded };
}
