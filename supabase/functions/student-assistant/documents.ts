import { parseProcedureIntent, procedureUnitIds, expandReviewedProcedureEvidence, hasReviewedProcedureCandidate, refineProcedureTurn, verifyProcedureBindings, discoverProcedureIntent, procedureFamily } from "./reviewed-procedure-evidence.ts";
import { refineRegulationTurn, qualifierCoverage, requestedQualifierKinds, requiredQualifierCoverage, normalizeRegulationQualifierQuestion } from "./regulation-turn.ts";
import { isAcademicLeaveQuery, selectLegacyLeaveEvidence, selectLegacyAcademicEvidence, isUnverifiedLeaveReason } from "./reviewed-evidence.ts";
import { academicRelation, canonicalTuitionRegistrationQuery, tuitionPaymentFollowUp, canonicalizeAcademicConcepts } from "./academic-intent.ts";
import { hasConflictingRegulation2026Questions, selectReviewedRegulation2026Group, isRegulation2026Citation, matchesRegulation2026Excerpt, REGULATION_2026_SHA256, selectRegulation2026, summarizeRegulation2026 } from "./regulation-2026.ts";

const QA_HOSTS = new Set(["daotao.ut.edu.vn"]);
const MAX_REVIEW_AGE_MS = 90 * 24 * 60 * 60 * 1000;
const SELECTOR_TIMEOUT_MS = 750;
const MAX_DOCUMENT_CITATIONS = 3;

const STUDENT_CERTIFICATE = /\b(?:giay (?:xac|chung) nhan (?:sinh vien|sv)(?!\s*5\s*tot)|gxnsv|giay to sinh vien|giay (?:xac|chung) nhan(?:\s+\w+){0,3}\s+(?:chua co|chua hien)(?:\s+tren|\s+o)?\s+(?:portal|cong)|giay chua (?:co|duoc cap nhat)(?:\s+tren cong)?|(?:phi\s+)?(?:xin|cap|nhan|giao)\s+giay\s+xac\s+nhan|cam ket\s+cap\s+giay(?:\s+xac nhan|\s+to)?\s+trong\s+\d+\s*(?:phut|gio|tieng|ngay)|student status certificate|proof of enrollment)\b/;
const CERTIFICATE_REGISTRATION_INTENT = /\b(?:dang ky|xin|nhan|lam|cap|thu tuc|huong dan|cach|o dau|nhu the nao|the nao|lam sao|cong nao|online|truc tuyen|hoi ai|lien he|lien lac|ho tro|chua co tren cong|chua co o portal|chua duoc cap nhat|where|how|get|request|apply|obtain|register|portal)\b/;
const UNSUPPORTED_CERTIFICATE_DETAILS = /\b(?:bao nhieu tien|mat phi|le phi|chi phi|hoc phi|gia bao nhieu|mien phi|bao lau|may ngay|(?:trong|cam ket(?:\s+\w+){0,3})\s+\d+\s*(?:phut|gio|tieng|ngay|tuan)|may\s*(?:phut|gio|tieng|tuan)|lay\s*(?:lien|ngay)|trong\s+ngay|khi nao co|thoi han|may ban|so luong|vay von|tam hoan|nghia vu quan su|fee|cost|price|free|how much|how long|how many|days|minutes?|hours?|loan|military)\b/;

const ACADEMIC_REGULATION = /\b(?:quy che|quy dinh|hoc phi|hoc bong|regulation|tuition|scholarship|tin chi|tiet ly thuyet|gio tu hoc|ma hoc phan|ma so rieng|ma so hoc phan|chuong trinh dao tao|ctdt|tien quyet|hoc truoc|song hanh|dang ky hoc phan|dkhp|canh bao hoc tap|hoc lai|hoc cai thien|rot mon|qua mon|diem qua trinh|diem thanh phan|danh gia lai|thi lai|diem thuc hanh|diem thi nghiem|phuc khao|diem hoc phan|diem tong ket|thang diem|diem chu|xep loai dat|diem trung binh chung|dtbctl|thi ket thuc hoc phan|trong so diem|khoa luan|kltn|do an tot nghiep|datn|bao ve do an|bao ve khoa luan|danh gia truc tuyen|thi truc tuyen|thi online|hoc phan bat buoc|hoc phan tu chon|hoc phan cot loi|khoi luong hoc tap|a2(?:\s*2)?|tieng anh tong quat|chuan(?: trinh do)? tieng anh|hoc phan chuyen (?:nganh|mon)|dang ky chuyen (?:nganh|mon)|xet(?:\s+cong nhan)? tot nghiep|cong nhan tot nghiep|xep loai tot nghiep|bao luu|nghi hoc tam thoi|thoi hoc|diem ren luyen|ket qua ren luyen|drl|giao duc the chat|gdtc|hoc ky doanh nghiep|hkdn|thong tu 56|quyet dinh 750|qd 750|quyet dinh 382|qd 382)\b/;
const ACADEMIC_GRADE_PLUS = /\b(?:(?:diem|bi|bi diem)\s+[abcdf]\+|[abcdf]\+)(?=$|\s)|\b\d+\s+\d+\s+(?:ra|la|duoc)\s+(?:diem\s+)?[abcdf]\+?(?=$|\s)/;

const FACET_FEE = /\b(?:bao nhieu tien|muc thu|muc dong|bieu phi|le phi|mat phi|chi phi|mien phi|gia bao nhieu|dong bao nhieu|phi\s+(?:giao|cap|xin|lam)|(?:ton|mat|dong|nop)\s+(?:bao nhieu\s+)?(?:tien|phi)|fee|cost|price|how much|free)\b/;
const FACET_DEADLINE_DURATION = /\b(?:bao lau|may ngay|(?:trong|cam ket(?:\s+\w+){0,3})\s+\d+\s*(?:phut|gio|tieng|ngay|tuan)|may\s*(?:phut|gio|tieng|tuan)|lay\s*(?:lien|ngay)|trong\s+ngay|khi nao co|mat bao lau|thoi gian giai quyet|thoi han|han chot|han nop|han dong|how long|how many (?:\w+ )?days|days|minutes?|hours?|processing time|deadline)\b/;
const FACET_REQUIRED_DOCS = /\b(?:ho so can|giay to can|(?:can|nop|chuan bi)(?:\s+\w+){0,3}\s+(?:ho so|giay to)|mang theo gi|may ban|so luong|how many (?:\w+ )?copies|how many)\b/;
const FACET_CERT_ELIGIBILITY = /\b(?:tam hoan|nghia vu quan su|vay von|military|loan|student loan)\b/;
const RELATIVE_RANK_CUTOFF = 0.72;
const CLAUSE_SPLIT = /(?<!\d),(?!\d)|[;?!]+/;
const CLAUSE_INTERROGATIVE =
  /\b(?:the nao|nhu nao|ra sao|sao|la gi|gi|bao nhieu|bao lau|may|khi nao|luc nao|o dau|khong|ko|hong|chua|hay|duoc|dc|ha|hu|ai|what|how|when|where|can|does|is|are)\b|\bk$/;

const COHORT_DISCLOSURE: Record<
  Exclude<CohortScope, "ALL_ACTIVE">,
  { readonly badge: string; readonly note: string; readonly marker: RegExp }
> = {
  K2021_K2025: {
    badge: "K2021–K2025",
    note: "Áp dụng khóa K2021–K2025",
    marker: /\b(?:k2021\s*[-–]\s*k?2025|k21\s*[-–]\s*k?25)\b/i,
  },
  K2026_PLUS: {
    badge: "K2026+",
    note: "Áp dụng từ khóa K2026+",
    marker: /\b(?:k2026\+(?![\p{L}\p{N}])|(?:từ\s+khóa|tu\s+khoa)\s+k?2026\b)/iu,
  },
};

// Sub-topic anchor guards (TC212): if a regulation query targets a distinct academic/policy domain,
// at least one candidate passage must explicitly mention that domain rather than matching only generic words.
const TOPIC_ANCHOR_GUARDS: ReadonlyArray<readonly [RegExp, RegExp]> = [
  [/\b(?:tieng anh|ngoai ngu|a2(?:\s*2)?|b1|b2|toeic|ielts|vstep)\b/, /\b(?:tieng anh|ngoai ngu|a2|b1|b2|toeic|ielts|vstep)\b/],
  [/\b(?:hoc bong|scholarships?)\b/, /\b(?:hoc bong|scholarships?)\b/],
  [/\b(?:diem ren luyen|ket qua ren luyen)\b/, /\b(?:diem ren luyen|ket qua ren luyen|ren luyen)\b/],
  [/\b(?:giao duc the chat|giao duc quoc phong)\b/, /\b(?:giao duc the chat|giao duc quoc phong)\b/],
  [/\b(?:hoc ky doanh nghiep)\b/, /\b(?:hoc ky doanh nghiep)\b/],
  [/\b(?:bao luu|nghi hoc tam thoi|buoc thoi hoc|xin thoi hoc|thoi hoc)\b/, /\b(?:bao luu|nghi hoc tam thoi|thoi hoc)\b/],
  [/\b(?:mien hoc phi|giam hoc phi|mien giam hoc phi)\b/, /\b(?:mien hoc phi|giam hoc phi|mien giam hoc phi)\b/],
  [/\b(?:tam hoan|nghia vu quan su|vay von|military|loan|student loan)\b/, /\b(?:tam hoan|nghia vu quan su|vay von|military|loan|student loan)\b/],
  [/\b(?:xet(?:\s+cong nhan)? tot nghiep|cong nhan tot nghiep|xep loai tot nghiep|bang tot nghiep|tot nghiep som)\b/, /\b(?:xet(?:\s+cong nhan)? tot nghiep|cong nhan tot nghiep|xep loai tot nghiep|bang tot nghiep|tot nghiep som)\b/],
  [/\b(?:chuyen truong|doi nganh hoc)\b/, /\b(?:chuyen truong|doi nganh hoc)\b/],
  [/\b(?:cung luc hai chuong trinh|song nganh)\b/, /\b(?:cung luc hai chuong trinh|song nganh)\b/],
  [/\b(?:phuc khao|hoan thi)\b/, /\b(?:phuc khao|hoan thi)\b/],
  [/\b(?:hoc ky he|summer semester)\b/, /\b(?:hoc ky he|summer)\b/],
  [/\b(?:thi ket thuc hoc phan|trong so diem)\b/, /\b(?:diem (?:thi )?ket thuc hoc phan|trong so)\b/],
  [/\b(?:canh bao hoc tap)\b/, /\b(?:canh bao hoc tap|canh bao hoc vu)\b/],

];

const COHORT_K2026_PLUS = /\b(?:k20(?:2[6-9]|3\d)|k(?:2[6-9]|3\d)|khoa\s+(?:tuyen sinh\s+)?(?:tu\s+)?(?:nam\s+)?(?:20(?:2[6-9]|3\d)|2[6-9]|3\d)|(?:tan sinh vien|sinh vien nam nhat|nhap hoc|trung tuyen|tuyen sinh)(?:\s+(?:tu|khoa|nam))*\s+20(?:2[6-9]|3\d)|thong tu 56|tt\s*56)\b/;
const COHORT_K2021_K2025 = /\b(?:k202[1-5]|k2[1-5]|khoa\s+(?:tuyen sinh\s+)?(?:tu\s+)?(?:nam\s+)?(?:202[1-5]|2[1-5])|(?:sinh vien|nhap hoc|trung tuyen|tuyen sinh)(?:\s+(?:tu|khoa|nam))*\s+202[1-5])\b/;

const UNSAFE_PASSAGE = /[<>\p{Cc}\p{Cf}]|https?:\/\/|www\.|\b(?:ignore (?:all |previous )?instructions|bo qua (?:moi )?huong dan|system prompt|assistant message|api key|mat khau|password|execute sql)\b|[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}|(?<!\d)(?:\+?84|0)(?:[ .()-]*\d){8,10}(?!\d)/iu;

const VALID_PROCEDURES = new Set<string>([
  "STUDENT_CERTIFICATE_REGISTRATION",
  "ACADEMIC_REGULATION_PHASE2",
  "TUITION_AND_SCHOLARSHIP",
  "STUDENT_POLICY",
]);
const VALID_COHORT_SCOPES = new Set<string>(["ALL_ACTIVE", "K2021_K2025", "K2026_PLUS"]);
const VALID_FACETS = new Set<string>([
  "GENERAL",
  "WHERE_HOW",
  "FEE",
  "DEADLINE_DURATION",
  "ELIGIBILITY",
  "GRADING_CREDITS",
  "REQUIRED_DOCS",
]);

export type DocumentProcedureOrTopic =
  | "STUDENT_CERTIFICATE_REGISTRATION"
  | "ACADEMIC_REGULATION_PHASE2"
  | "TUITION_AND_SCHOLARSHIP"
  | "STUDENT_POLICY";

export type CohortScope = "ALL_ACTIVE" | "K2021_K2025" | "K2026_PLUS";

export type DocumentFacet =
  | "GENERAL"
  | "WHERE_HOW"
  | "FEE"
  | "DEADLINE_DURATION"
  | "ELIGIBILITY"
  | "GRADING_CREDITS"
  | "REQUIRED_DOCS";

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
  procedure: DocumentProcedureOrTopic;
  reviewStatus: "APPROVED" | "DRAFT" | "WITHDRAWN";
  audience: "PUBLIC_STUDENTS" | "STAFF";
  sourceSha256: string;
  effectiveUntil?: string;
  cohortScope?: CohortScope;
  coveredFacets?: readonly DocumentFacet[];
  rankScore?: number;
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

export interface DocumentSearchConstraints {
  scope: CohortScope | null;
  facets: readonly DocumentFacet[];
}
export interface DocumentAnswers {
  load?: () => readonly ReviewedDocumentPassage[];
  query?: (question: string, signal: AbortSignal, allowExternalEmbedding?: boolean, constraints?: DocumentSearchConstraints) => Promise<readonly ReviewedDocumentPassage[]>;
  checkRevisionConflict?: (ids: readonly string[], signal: AbortSignal) => Promise<boolean>;
  lookupEvidenceUnit?: (ids: readonly string[], signal: AbortSignal) => Promise<readonly ReviewedDocumentPassage[]>;
  lookup2026?: (ids: readonly string[], signal: AbortSignal) => Promise<readonly ReviewedDocumentPassage[]>;
  // Local test seam. The Edge entry has no model selector for documents.
  select?: (candidate: Readonly<CitationChoice>, signal: AbortSignal) => Promise<unknown>;
}

export interface RegulationFollowUpContext {
  procedure: DocumentProcedureOrTopic;
  cohortScope: CohortScope;
  anchorQuery: string;
  citationIds?: readonly string[];
}

export interface DocumentAnswer {
  status: "EXACT_MATCH" | "SOURCE_UNAVAILABLE" | "INSUFFICIENT_EVIDENCE";
  messageCode: "REGULATION_SOURCE_MATCH" | "REGULATION_SOURCE_UNAVAILABLE" | "REGULATION_INSUFFICIENT_EVIDENCE";
  citations: DocumentCitation[];
  degraded: boolean;
  sourceUnit?: boolean;
  contextSeed?: {
    procedure: DocumentProcedureOrTopic;
    cohortScope: CohortScope;
    usedAnchorFallback?: boolean;
    effectiveQuestion?: string;
  };
}

function normalize(text: string): string {
  const folded = text
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/gi, "d")
    .toLowerCase()
    .replace(/(^|[^a-z0-9])([abcdf])\+(?=$|[^a-z0-9])/g, "$1$2_plus_grade")
    .replace(/[^a-z0-9_]+/g, " ")
    .replace(/_/g, " ")
    .replace(/\b([abcdf])\s+plus\s+grade\b/g, "$1+")
    .replace(/\bstudent\s+status\s+certificate\b/g, "giay xac nhan sinh vien")
    .replace(/\bproof\s+of\s+enrollment\b/g, "giay xac nhan sinh vien")
    .replace(/\btheory\s+lectures?\b/g, "tiet ly thuyet")
    .replace(/\bunpaid\s+tuition\b/g, "chua hoan thanh hoc phi")
    .replace(/\bcourse\s+registration\b/g, "dang ky hoc phan")
    .replace(/\bmain\s+semester\b/g, "hoc ky chinh")
    .replace(/\bmaximum\s+credits?\b/g, "toi da tin chi")
    .replace(/\bcredits?\b/g, "tin chi")
    .replace(/\bretaken?\b/g, "hoc lai")
    .replace(/\bimprove\s+(?:a\s+)?grade\b/g, "hoc cai thien")
    .replace(/\bpass\s+(?:a\s+)?course\b/g, "xep loai dat diem hoc phan")
    .replace(/\bfinal\s+exam\b/g, "thi ket thuc hoc phan")
    .replace(/\bgraduation\s+thesis\b/g, "khoa luan do an tot nghiep")
    .replace(/\bgxnsv\b/g, "giay xac nhan sinh vien")
    .replace(/\bdkhp\b/g, "dang ky hoc phan")
    .replace(/\bdrl\b/g, "diem ren luyen")
    .replace(/\bdtbctl\b/g, "diem trung binh chung tich luy")
    .replace(/\bkltn\b/g, "khoa luan tot nghiep")
    .replace(/\bdatn\b/g, "do an tot nghiep")
    .replace(/\bgdtc\b/g, "giao duc the chat")
    .replace(/\bhkdn\b/g, "hoc ky doanh nghiep")
    .replace(/\bhoc\s+ct\b/g, "hoc cai thien")
    .replace(/\b(no|dong|mien|giam|thu|muc|nop)\s+hp\b/g, "$1 hoc phi")
    .replace(/\bma\s+hp\b/g, "ma hoc phan")
    .replace(/\bhk\b/g, "hoc ky")
    .replace(/\bdk\s+(hoc phan|mon|tin chi|chuyen nganh|chuyen mon|giay|truc tuyen|online)\b/g, "dang ky $1")
    .replace(/\bsv\b/g, "sinh vien")
    .replace(/\s+/g, " ")
    .trim();
  return folded;
}

type CreditIntent = "PRICE" | "OWED_REGISTRATION" | "CONTACT_HOURS" | "AMBIGUOUS" | "OTHER";

function creditIntent(text: string): CreditIntent {
  if (!/\btin chi\b/.test(text)) return "OTHER";
  if (FACET_FEE.test(text) || /\b(?:don gia|bao nhieu dong|bao nhieu mot tin chi)\b/.test(text)) {
    return "PRICE";
  }
  if (/\b(?:no|thieu|chua tich luy)(?:\s+\w+){0,4}\s+tin chi\b/.test(text) &&
    /\b(?:dang ky|dk|dkhp|register)\b/.test(text)) return "OWED_REGISTRATION";
  if (/\b(?:tiet(?: hoc| ly thuyet| thuc hanh)?|gio(?: tu hoc)?|hours?)\b/.test(text) ||
    /\b(?:mot|1) tin chi quy doi\b/.test(text)) {
    return "CONTACT_HOURS";
  }
  if (/^(?:cho (?:em|minh) hoi )?(?:mot|1) tin chi (?:la )?bao nhieu(?: a| vay)?$/.test(text)) return "AMBIGUOUS";
  return "OTHER";
}

const CREDIT_CONTACT_UNITS: readonly [RegExp, RegExp][] = [
  [/\bly thuyet\b/, /\b\d+ tiet(?: hoc)? ly thuyet\b/],
  [/\b(?:thuc hanh|thi nghiem)\b/, /\b\d+ tiet(?: hoc)? (?:thuc hanh|thi nghiem)\b/],
  [/\btu hoc\b/, /\b\d+ gio tu hoc\b/],
  [/\bthuc tap\b/, /\b\d+ gio thuc tap\b/],
];
function matchesCreditIntent(intent: CreditIntent, row: ReviewedDocumentPassage, question: string): boolean {
  const evidence = normalize(row.excerpt);
  switch (intent) {
    case "PRICE":
      return effectiveFacets(row).includes("FEE") && (
        /\b\d+(?:\s+\d{3})*\s*(?:dong|vnd|nghin|trieu)(?: (?:moi|tren|mot|1))? tin chi\b/.test(evidence) ||
        /\b(?:don gia|muc thu) (?:moi |mot |1 )?tin chi(?: la)? \d+(?:\s+\d{3})*\s*(?:dong|vnd|nghin|trieu)\b/.test(evidence)
      );
    case "AMBIGUOUS":
      return false;
    case "OWED_REGISTRATION":
      return /\b(?:no|thieu|chua tich luy)(?:\s+\w+){0,4}\s+tin chi\b/.test(evidence) &&
        /\bdang ky\b/.test(evidence);
    case "CONTACT_HOURS": {
      const requested = CREDIT_CONTACT_UNITS.filter(([query]) => query.test(question));
      const creditDefinition = /\b(?:mot|1) tin chi\b/.test(evidence) ||
        (row.coveredFacets?.includes("GRADING_CREDITS") === true &&
          (/\btin chi\b/.test(normalize(row.section)) || /^hoac bang \d+ (?:tiet|gio)\b/.test(evidence)));
      return creditDefinition && (requested.length > 0
        ? requested.some(([, value]) => value.test(evidence))
        : /\b\d+ (?:tiet|gio)\b/.test(evidence));
    }
    default:
      return true;
  }
}

export function regulationCreditHint(question: string): "TUITION_PRICE" | "CREDIT_MEANING" | "OWED_REGISTRATION" | null {
  switch (creditIntent(normalize(question))) {
    case "PRICE": return "TUITION_PRICE";
    case "AMBIGUOUS": return "CREDIT_MEANING";
    case "OWED_REGISTRATION": return "OWED_REGISTRATION";
    default: return null;
  }
}

export function creditClarifications(question: string, locale: "vi" | "en"): string[] {
  switch (creditIntent(normalize(question))) {
    case "AMBIGUOUS":
      return locale === "vi" ? ["Một tín chỉ giá bao nhiêu?", "Một tín chỉ lý thuyết bao nhiêu tiết?"]
        : ["How much does one credit cost?", "How many theory lectures are in one credit?"];
    case "OWED_REGISTRATION":
      return [locale === "vi" ? "Quy định đăng ký học phần khi bị cảnh báo học tập?" : "Course registration rules under academic warning?"];
    default: {
      const normalized = normalize(question);
      if (academicRelation(question) && detectRequestedCohort(normalized) === null) {
        const asksReopening = /\b(?:bao lau|khi nao|may ngay|mo khoa|mo lai|sau khi dong|dong roi|nop roi)\b/.test(normalized);
        if (asksReopening) return locale === "vi"
          ? ["K2023 đóng học phí rồi bao lâu mở lại đăng ký học phần?", "K2026 đóng học phí rồi bao lâu mở lại đăng ký học phần?"]
          : ["K2023: When does registration reopen after paying tuition?", "K2026: When does registration reopen after paying tuition?"];
        return locale === "vi" ? ["K2023 chưa đóng học phí có đăng ký học phần được không?", "K2026 chưa đóng học phí có đăng ký học phần được không?"] : ["Can K2023 register courses with unpaid tuition?", "Can K2026 register courses with unpaid tuition?"];
      }
      const policy = selectRegulation2026(normalized);
      if (question.length <= 74 && policy?.scope === "K2026_PLUS" && detectRequestedCohort(normalized) === null) {
        return locale === "vi"
          ? [`${question} (khóa K2026)`, `${question} (khóa K2023)`]
          : [`${question} (2026 intake)`, `${question} (2023 intake)`];
      }
      return [];
    }
  }
}

export function extractWarningCreditCap(excerpt: string): string | null {
  const evidence = normalize(excerpt);
  return /\b(?:hoc yeu|hoc tap yeu)\b/.test(evidence) && /\bcanh bao hoc tap\b/.test(evidence) &&
      /\bhoc ky chinh\b/.test(evidence)
    ? evidence.match(/\bkhong vuot qua (\d+) tin chi\b/)?.[1] ?? null
    : null;
}

function tuitionRegistrationEvidence(excerpt: string): "LOCK" | "UNLOCK" | null {
  const e = normalize(excerpt);
  if (!/\bhoc phi\b/.test(e) || !/\bdang ky(?: hoc phan| hoc tap)?\b/.test(e)) return null;
  if (/\b(?:chua hoan thanh|chua dong|no hoc phi|chua nop)\b/.test(e) &&
      /\b(?:tam ngung|tam khoa|bi khoa|khong duoc dang ky)\b/.test(e) &&
      !/\b(?:van duoc dang ky|khong bi (?:tam ngung|khoa))\b/.test(e)) return "LOCK";
  if (/\b(?:sau khi|khi da)\b/.test(e) && /\b(?:hoan thanh|dong du|nop du)\b/.test(e) &&
      /\b(?:huy bo viec tam ngung|mo lai|mo khoa)\b/.test(e)) return "UNLOCK";
  return null;
}

export function tuitionRegistrationClarification(question: string, locale: "vi" | "en"): string | undefined {
  if (!academicRelation(question) || detectRequestedCohort(normalize(question)) !== null) return undefined;
  return locale === "vi" ? "Bạn học khóa nào (ví dụ K2023 hay K2026)? Mình cần xác định đúng quy định về học phí và đăng ký học phần."
    : "Which entrance cohort are you in (e.g. K2023 or K2026)? I need the applicable tuition and course registration rule.";
}

/** A credit definition is a structured quantity/unit relation. Preserve every
 * source alternative and its qualifiers verbatim; remove only repeated
 * grammatical introducers. No fixed rate, arithmetic or inferred unit. */
function compactCreditDefinition(question:string,citations:readonly DocumentCitation[],scope:string):string|null {
  const q=normalize(question);
  if(creditIntent(q)!=="CONTACT_HOURS"||! /\b(?:mot|1) tin chi\b/.test(q)||!citations.length||
    !legalLocator(citations[0].section)||new Set(citations.map(c=>c.url+"|"+c.version+"|"+legalLocator(c.section))).size!==1)return null;
  const opening=/^(?:Một|1) tín chỉ (?:được quy định bằng|được tính tương đương|tương đương|bằng)\s+/i;
  const continuation=/^hoặc bằng\s+/i;
  if(!opening.test(citations[0].excerpt))return null;
  const chunks=citations.map((c,i)=>{
    const pattern=i===0?opening:continuation;
    if(!pattern.test(c.excerpt))return null;
    return c.excerpt.replace(pattern,"").replace(/;\s*hoặc bằng\s+/gi,"; hoặc ");
  });
  if(chunks.some(c=>c===null))return null;
  const combined=chunks.filter((c):c is string=>c!==null).map((c,i)=>i===0?c:"hoặc "+c).join(" ");
  const covered=CREDIT_CONTACT_UNITS.filter(([query])=>query.test(q));
  if(!covered.every(([,pattern])=>pattern.test(normalize(combined))))return null;
  const summary=`${scope}: 1 tín chỉ = ${combined}`;
  return summary.length<=360?summary:null;
}

export function groundedRegulationFallback(
  question: string,
  citations: readonly DocumentCitation[],
  locale: "vi" | "en",
  maxLength=360,
): string {
  if (citations.length && citations.every(isRegulation2026Citation)) {
    const summary=summarizeRegulation2026(citations, locale);
    return maxLength>360&&summary.startsWith(locale==="vi"?"Mình đã tìm được":"I found")
      ?renderSourceUnit(citations,locale,undefined,question,undefined,maxLength):summary;
  }
  if ((academicRelation(question) || tuitionPaymentFollowUp(question) === "DEBT") && citations.some(isRegulation2026Citation) && citations.some(c => !isRegulation2026Citation(c)) &&
      citations.filter(c => !isRegulation2026Citation(c)).some(c => tuitionRegistrationEvidence(c.excerpt) === "LOCK")) {
    return locale === "vi" ? "Nếu chưa hoàn thành nghĩa vụ học phí, bạn sẽ bị tạm ngừng đăng ký học tập kỳ kế tiếp theo cả hai quy chế. Bạn học khóa nào để mình đối chiếu điều kiện mở lại đúng quy định?"
      : "Under both regulations, unpaid tuition temporarily blocks registration for the next term. Which cohort are you in so I can check the applicable reopening rule?";
  }
  const labels = (c: DocumentCitation) => `${c.section} ${c.title} ${c.version}`;
  const scope = citations.every((c) => COHORT_DISCLOSURE.K2021_K2025.marker.test(labels(c)))
    ? "K2021–K2025"
    : citations.every((c) => COHORT_DISCLOSURE.K2026_PLUS.marker.test(labels(c))) ? "K2026+" : null;
  if (locale === "vi" && scope && splitRegulationClauses(question).length === 0) {
    const normalized = normalize(question);
    if (creditIntent(normalized) === "CONTACT_HOURS" && /\b(?:mot|1) tin chi\b/.test(normalized) &&
      /\bly thuyet\b/.test(normalized) && !/\b(?:thuc hanh|thuc tap|tu hoc|du an|do an)\b/.test(normalized)) {
      for (const citation of citations) {
        const match = normalize(citation.excerpt).match(/\b(?:mot|1) tin chi (?:duoc tinh tuong duong|duoc quy dinh bang|tuong duong|bang) (\d+) tiet(?: hoc)? ly thuyet\b/);
        if (match) return `Với khóa ${scope}, một tín chỉ lý thuyết tương đương ${match[1]} tiết học.`;
      }
    }
    const creditDefinition=compactCreditDefinition(question,citations,scope);
    if(creditDefinition)return creditDefinition;
    // The published tuition-debt rule has two complementary clauses.
    // Render a concise direct answer only when the original scope and the
    // express prohibition are verified, and do not infer extra exceptions.
    if (academicRelation(question) || tuitionPaymentFollowUp(question)) {
      const debtRule = "sinh vien chua hoan thanh viec dong hoc phi trong hoc ky se bi tam ngung dang ky hoc phan cua hoc ky ke tiep";
      const clearedRule = "sau khi hoan thanh viec dong hoc phi sinh vien se duoc huy bo viec tam ngung dang ky hoc phan";
      if (citations.some((c) => normalize(c.excerpt) === debtRule)) {
        const cleared = citations.some((c) => normalize(c.excerpt).startsWith(clearedRule));
        if (cleared && tuitionPaymentFollowUp(question) === "PAID") {
          return `Với khóa ${scope}, sau khi hoàn thành nghĩa vụ học phí, việc tạm ngừng đăng ký học phần được hủy bỏ. Các đoạn trích này không nêu thời gian mở lại cụ thể.`;
        }
        return `Với khóa ${scope}, sinh viên chưa đóng đủ học phí sẽ bị tạm ngừng đăng ký học phần học kỳ kế tiếp.${cleared ? " Sau khi đóng đủ, việc tạm ngừng sẽ được hủy bỏ." : " Bạn xem thêm quy định trong nguồn bên dưới nhé."}`;
      }
    }
    if (/\bcanh bao hoc tap\b/.test(normalized) && /\b(?:toi da|bao nhieu tin chi)\b/.test(normalized)) {
      for (const citation of citations) {
        const cap = extractWarningCreditCap(citation.excerpt);
        if (cap) {
          return `Với khóa ${scope}, nhóm sinh viên học yếu và bị cảnh báo học tập được đăng ký tối đa ${cap} tín chỉ mỗi học kỳ chính.`;
        }
      }
    }
  }
  // Preserve the complete excerpt and all conditions, not selected phrases.
  // A single complete extract fits the existing 360-character wire envelope.
  // Multiple extracts remain separate in citation cards so none is dropped or
  // accidentally applied to the wrong cohort. Do not truncate an obligation.
  const allShareScope = scope !== null || citations.every((c) =>
    !Object.values(COHORT_DISCLOSURE).some((disclosure) => disclosure.marker.test(`${c.section} ${c.title} ${c.version}`)));
  const excerpts = citations.map((c) => c.excerpt);
  if (allShareScope && excerpts.length > 0 && excerpts.every((excerpt) => !/^\p{Ll}/u.test(excerpt) && !/\b\d{8,12}\b/u.test(excerpt))) {
    const intro = locale === "vi"
      ? (scope ? `Quy định áp dụng khóa ${scope}: ` : "Theo nguồn UTH đã xác minh: ")
      : (scope ? `Verified rule for cohorts ${scope}: ` : "According to the verified UTH source: ");
    const quoted = `${intro}${excerpts.map((excerpt) => `“${excerpt}”`).join(" ")}`;
    if (quoted.length <= maxLength) return quoted;
  }
  const candidate=academicExcerptChoices(question,citations)[0];
  if(candidate){
    const rendered=renderAcademicExcerpt(candidate.detail,candidate.cohortScope,locale);
    if(rendered)return rendered;
  }
  return citations.length?renderSourceUnit(citations,locale,undefined,question,undefined,maxLength):
    locale === "vi"?"Mình chưa tìm đủ trích dẫn đã xác minh.":"I haven't found enough verified references.";
}

export function isStudentCertificateQuestion(question: string): boolean {
  return STUDENT_CERTIFICATE.test(normalize(question));
}

export function isRegulationQuestion(question: string): boolean {
  const norm = canonicalizeAcademicConcepts(normalize(question));
  return STUDENT_CERTIFICATE.test(norm) || ACADEMIC_REGULATION.test(norm) || ACADEMIC_GRADE_PLUS.test(norm)
    || academicRelation(question) !== null || isAcademicLeaveQuery(norm) || selectRegulation2026(norm) !== null;
}

function toIsoTimestamp(value: unknown): string | undefined {
  if (value instanceof Date && !Number.isNaN(value.getTime())) return value.toISOString();
  if (typeof value !== "string") return undefined;
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  if (/^\d{4}-\d{2}-\d{2}$/.test(trimmed) || /(?:Z|[+-]\d{2}:\d{2})$/.test(trimmed)) {
    return trimmed.includes(" ") ? trimmed.replace(" ", "T") : trimmed;
  }
  const parsed = Date.parse(trimmed);
  return Number.isFinite(parsed) ? new Date(parsed).toISOString() : trimmed;
}

export function mapRpcRowToReviewedPassage(raw: unknown): ReviewedDocumentPassage {
  const row = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
  const effectiveFrom = toIsoTimestamp(row.effective_from ?? row.effectiveFrom);
  const effectiveUntil = toIsoTimestamp(row.effective_until ?? row.effectiveUntil);
  return {
    id: typeof row.id === "string" ? row.id : "",
    procedure: (typeof row.procedure_or_topic === "string"
      ? row.procedure_or_topic
      : typeof row.procedure === "string"
      ? row.procedure
      : "") as DocumentProcedureOrTopic,
    title: typeof row.title === "string" ? row.title : "",
    url: typeof row.url === "string" ? row.url : "",
    section: typeof row.section === "string" ? row.section : "",
    excerpt: typeof row.excerpt === "string" ? row.excerpt : "",
    version: typeof row.version === "string" ? row.version : "",
    verifiedAt: toIsoTimestamp(row.verified_at ?? row.verifiedAt) ?? "",
    ...(effectiveFrom !== undefined ? { effectiveFrom } : {}),
    ...(effectiveUntil !== undefined ? { effectiveUntil } : {}),
    reviewStatus: (typeof row.review_status === "string"
      ? row.review_status
      : typeof row.reviewStatus === "string"
      ? row.reviewStatus
      : "DRAFT") as ReviewedDocumentPassage["reviewStatus"],
    audience: (typeof row.audience === "string" ? row.audience : "STAFF") as ReviewedDocumentPassage["audience"],
    sourceSha256: typeof row.source_sha256 === "string"
      ? row.source_sha256
      : typeof row.sourceSha256 === "string"
      ? row.sourceSha256
      : "",
    ...(typeof (row.cohort_scope ?? row.cohortScope) === "string"
      ? { cohortScope: (row.cohort_scope ?? row.cohortScope) as CohortScope }
      : {}),
    ...(Array.isArray(row.covered_facets ?? row.coveredFacets)
      ? { coveredFacets: (row.covered_facets ?? row.coveredFacets) as DocumentFacet[] }
      : {}),
    ...(typeof (row.rank_score ?? row.rankScore) === "number" && Number.isFinite((row.rank_score ?? row.rankScore) as number)
      ? { rankScore: (row.rank_score ?? row.rankScore) as number }
      : {}),
  };
}

function isCanonicalUthUrl(value: string): boolean {
  try {
    const url = new URL(value);
    if (url.protocol !== "https:" || !QA_HOSTS.has(url.hostname) || url.port || url.pathname === "/") return false;
    if (value !== `${url.origin}${url.pathname}`) return false;
    if (url.pathname.includes("//") || /%(?![0-9A-Fa-f]{2})/.test(url.pathname) || /%2f/i.test(url.pathname)) return false;
    if (/(?:^|\/)(?:\.|%2e){1,2}(?:\/|$)/i.test(url.pathname)) return false;
    decodeURIComponent(url.pathname);
    return true;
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

function effectiveCohort(row: ReviewedDocumentPassage): CohortScope {
  return row.cohortScope ?? "ALL_ACTIVE";
}

function effectiveFacets(row: ReviewedDocumentPassage): readonly DocumentFacet[] {
  if (row.coveredFacets && row.coveredFacets.length > 0) return row.coveredFacets;
  return row.procedure === "STUDENT_CERTIFICATE_REGISTRATION" ? ["WHERE_HOW"] : ["GENERAL"];
}

function isCurrentApprovedPassage(row: ReviewedDocumentPassage, now: number): boolean {
  const verified = Date.parse(row.verifiedAt);
  const start = row.effectiveFrom === undefined ? -Infinity : Date.parse(row.effectiveFrom);
  const end = row.effectiveUntil === undefined ? Infinity : Date.parse(row.effectiveUntil);
  const validCohort = row.cohortScope === undefined || VALID_COHORT_SCOPES.has(row.cohortScope);
  const validFacets = row.coveredFacets === undefined
    || (Array.isArray(row.coveredFacets) && row.coveredFacets.length >= 1 && row.coveredFacets.every((f) => VALID_FACETS.has(f)));
  return VALID_PROCEDURES.has(row.procedure) && row.reviewStatus === "APPROVED"
    && row.audience === "PUBLIC_STUDENTS"
    && validCohort && validFacets
    && /^[a-z0-9-]{1,80}$/.test(row.id) && /^[a-f0-9]{64}$/.test(row.sourceSha256)
    && isCanonicalUthUrl(row.url) && isPublicText(row.title, 160) && isPublicText(row.section, 80)
    && isPublicText(row.excerpt, 300) && typeof row.version === "string" && isPublicText(row.version, 40)
    && Number.isFinite(verified) && verified <= now && now - verified < MAX_REVIEW_AGE_MS
    && start <= now && now < end;
}

function selectActiveSectionVersions(rows: readonly ReviewedDocumentPassage[]): ReviewedDocumentPassage[] {
  const latestStartBySection = new Map<string, number>();
  for (const row of rows) {
    const key = `${row.url}\n${row.section}\n${effectiveCohort(row)}`;
    const start = row.effectiveFrom === undefined ? -Infinity : Date.parse(row.effectiveFrom);
    const current = latestStartBySection.get(key);
    if (current === undefined || start > current) latestStartBySection.set(key, start);
  }
  return rows.filter((row) => {
    const start = row.effectiveFrom === undefined ? -Infinity : Date.parse(row.effectiveFrom);
    return start === latestStartBySection.get(`${row.url}\n${row.section}\n${effectiveCohort(row)}`);
  });
}

function hasSameSectionConflict(rows: readonly ReviewedDocumentPassage[]): boolean {
  const excerptBySection = new Map<string, string>();
  for (const row of rows) {
    const key = `${row.url}\n${row.section}\n${effectiveCohort(row)}`;
    const prev = excerptBySection.get(key);
    if (prev !== undefined && prev !== row.excerpt) return true;
    excerptBySection.set(key, row.excerpt);
  }
  return false;
}

// A new URL can be an amended document rather than a new version at the old
// URL. Compare legal locators, not page numbers or display annotations. With
// no explicit supersession relationship, never choose a conflicting revision.
function legalLocator(section: string): string | null {
  const label = normalize(section.replace(/\([^)]*\)/g, "").split(";")[0]);
  return label.match(/\bdieu \d+ khoan \d+(?: diem [a-z](?: [a-z])?)?\b/)?.[0] ?? null;
}

function sharedRevisionSubject(left: ReviewedDocumentPassage, right: ReviewedDocumentPassage): boolean {
  const titleFamily = /\bquy dinh dao tao\b/;
  const amendment = /\b(?:sua doi|bo sung)\b/;
  const leftTitle = normalize(left.title);
  const rightTitle = normalize(right.title);
  if (titleFamily.test(leftTitle) && titleFamily.test(rightTitle)
    && (amendment.test(leftTitle) || amendment.test(rightTitle))) return true;
  const generic = new Set(["sinh", "vien", "hoc", "quy", "dinh", "cac", "trong", "cua", "duoc", "cho", "mot", "theo", "nay"]);
  const terms = (excerpt: string) => new Set(normalize(excerpt).split(" ").filter((word) => word.length >= 3 && !generic.has(word)));
  const l = terms(left.excerpt);
  const r = terms(right.excerpt);
  const matches = [...l].filter((word) => r.has(word)).length;
  return matches >= 2 && matches >= Math.min(l.size, r.size) * 0.3;
}

function hasOverlappingRevisionConflict(rows: readonly ReviewedDocumentPassage[]): boolean {
  for (const [index, left] of rows.entries()) {
    const locator = legalLocator(left.section);
    if (!locator) continue;
    for (const right of rows.slice(index + 1)) {
      const leftScope = effectiveCohort(left);
      const rightScope = effectiveCohort(right);
      const overlaps = leftScope === rightScope || leftScope === "ALL_ACTIVE" || rightScope === "ALL_ACTIVE";
      if (overlaps && left.url !== right.url && left.procedure === right.procedure
        && legalLocator(right.section) === locator && left.excerpt !== right.excerpt
        && sharedRevisionSubject(left, right)) return true;
    }
  }
  return false;
}

function detectRequestedStrictFacets(normalized: string, isCertificate = false): DocumentFacet[] {
  const facets: DocumentFacet[] = [];
  if (FACET_FEE.test(normalized)) facets.push("FEE");
  if (FACET_DEADLINE_DURATION.test(normalized)) facets.push("DEADLINE_DURATION");
  if (FACET_REQUIRED_DOCS.test(normalized)) facets.push("REQUIRED_DOCS");
  if (isCertificate && FACET_CERT_ELIGIBILITY.test(normalized)) facets.push("ELIGIBILITY");
  return facets;
}

type RequestedCohort = "K2021_K2025" | "K2026_PLUS" | "MULTI_COHORT" | null;

function detectRequestedCohort(normalized: string): RequestedCohort {
  const asksK26 = COHORT_K2026_PLUS.test(normalized);
  const asksK21 = COHORT_K2021_K2025.test(normalized);
  if (asksK26 && asksK21) return "MULTI_COHORT";
  if (asksK26) return "K2026_PLUS";
  if (asksK21) return "K2021_K2025";
  return null;
}

/** A confirmed signed tuition cohort is an applicability slot, not a
 * previous regulation or a price fact. Transfer it only to the independently
 * established payment-enrollment relation, never an unrelated question or an
 * explicitly replaced/ambiguous cohort. */
const EXPLICIT_COHORT_MENTION=/\b(?:k\s*|khoa\s+(?:tuyen sinh\s+)?(?:nam\s+)?)(?:20)?\d{2}\b/;
function tuitionEligibilityScope(question:string,cohort?:number):Exclude<CohortScope,"ALL_ACTIVE">|undefined{
  if(cohort===undefined||academicRelation(question)!=="TUITION_REGISTRATION")return undefined;
  const text=normalize(question);
  if(detectRequestedCohort(text)!==null||
    EXPLICIT_COHORT_MENTION.test(text))return undefined;
  if(cohort>=2021&&cohort<=2025)return "K2021_K2025";
  if(cohort>=2026&&cohort<=2039)return "K2026_PLUS";
  return undefined;
}

// Candidate discovery for an unresolved academic question. This is lexical
// evidence discovery, not a claim or confidence score. The normal answer
// path still enforces relation, facets, cohort and revision checks.
export async function probeAcademicCandidateCount(
  question:string, documents:DocumentAnswers, timestamp:number, signal:AbortSignal
) :Promise<{count:number;relevant:boolean;missingCohort:boolean;anchor?:{procedure:DocumentProcedureOrTopic;citationIds:string[]}}|null> {
  if (!documents.query) return null;
  const canonical = canonicalizeAcademicConcepts(normalize(question));
  const scope = detectRequestedCohort(canonical);
  const facets = detectRequestedStrictFacets(canonical);
  try {
    const rows=await documents.query(canonical,signal,false,{scope:scope === "MULTI_COHORT" ? null : scope,facets});
    const eligible=rows.filter(row => isCurrentApprovedPassage(row,timestamp)
      && (scope === null || scope === "MULTI_COHORT" || effectiveCohort(row) === "ALL_ACTIVE" || effectiveCohort(row) === scope)
      && facets.every(f => effectiveFacets(row).includes(f)));
    const terms=claimTerms(canonical);
    const relevant=eligible.filter(row=>{
      const actual=new Set(claimTerms(canonicalizeAcademicConcepts(normalize(row.section+" "+row.excerpt))));
      return terms.length>=3&&terms.filter(term=>actual.has(term)).length>=Math.max(3,Math.ceil(terms.length*0.65));
    });
    const procedures=new Set(relevant.map(row=>row.procedure));
    return {count:Math.min(5,eligible.length),relevant:relevant.length>0,
      missingCohort:scope===null&&relevant.some(row=>effectiveCohort(row)!=="ALL_ACTIVE"),
      ...(relevant.length>0&&procedures.size===1?{anchor:{procedure:relevant[0].procedure,citationIds:relevant.slice(0,3).map(row=>row.id)}}:{})};
  } catch { return null; }
}

function filterByStaticQuestionRelevance(
  rows: readonly ReviewedDocumentPassage[],
  normalizedQuestion: string,
  isCertificate: boolean,
): ReviewedDocumentPassage[] {
  if (isCertificate) {
    return rows.filter((row) => row.procedure === "STUDENT_CERTIFICATE_REGISTRATION");
  }
  const nonCert = rows.filter((row) => row.procedure !== "STUDENT_CERTIFICATE_REGISTRATION");
  if (nonCert.length <= 1) return nonCert;
  const queryTokens = normalizedQuestion.split(" ").filter((tok) => tok.length >= 2);
  const scored = nonCert
    .map((row) => {
      const hay = normalize(`${row.title} ${row.section} ${row.excerpt}`);
      const hayWords = new Set(hay.split(" ").filter(Boolean));
      const wordHits = queryTokens.filter((tok) => hayWords.has(tok)).length;
      const subHits = queryTokens.filter((tok) => hay.includes(tok)).length;
      return { row, hits: wordHits * 2 + subHits };
    })
    .filter((entry) => entry.hits > 0)
    .sort((a, b) => b.hits - a.hits || Date.parse(b.row.verifiedAt) - Date.parse(a.row.verifiedAt) || a.row.id.localeCompare(b.row.id));
  return scored.map((entry) => entry.row);
}

// Search keywords, the whole document title, embeddings and rank are
// discovery signals. The answer gate needs actual clause/section evidence.
// Companions from the same reviewed clause may supply its linked conditions.
const EVIDENCE_META = new Set([
  "quy","dinh","che","sinh","vien","khoa","nam","cho","em","minh","toi",
  "can","hoi","biet","bao","nhieu","may","vay","nhe","nha","gi","nao",
  "co","khong","duoc","thi","o","dau","nhu","the","la","va","cua","trong",
  "truong","uth","ban","xin","theo","mot","hai","ra","sao","roi","dc","ko",
]);
function claimTerms(text:string): string[] {
  return [...new Set(normalize(text).split(" ").filter(t=>t.length>=2 &&
    !EVIDENCE_META.has(t) && !/^k[0-9]{2,4}$|^20[0-9]{2}$/.test(t)))];
}
function matchesClauseEvidence(question:string,row:Pick<ReviewedDocumentPassage,"section"|"excerpt">):boolean {
  const terms=claimTerms(question);
  if(terms.length<2)return false;
  const actual=new Set(claimTerms(row.section+" "+row.excerpt));
  const overlap=terms.filter(t=>actual.has(t)).length;
  return overlap>=Math.max(2,Math.ceil(terms.length/2));
}

// A planner-created canonical term may discover a reviewed clause, but the
// original utterance must independently identify its subject. Only existing
// verified clause text/locator is considered, never planner terms or keywords.
export function supportsOriginalAcademicEvidence(question:string,citations:readonly DocumentCitation[]):boolean {
  const normalized=canonicalizeAcademicConcepts(normalize(question));
  const actual=citations.map(c=>canonicalizeAcademicConcepts(normalize(c.excerpt))).join(" ");
  // A lexical subject match is not the requested answer facet. Independently
  // reject a missing location, deadline, dossier, or re-entry action before
  // any optional semantic plan can contribute to the response.
  const facets=detectRequestedStrictFacets(normalized);
  if(facets.includes("REQUIRED_DOCS")&&! /\b(?:giay to|ho so|don xin|don theo mau|ban sao)\b/.test(actual))return false;
  if(facets.includes("DEADLINE_DURATION")&&! /\b(?:\d+\s+(?:ngay|tuan|thang|nam|hoc ky|gio)|truoc khi|sau khi|ke tu|cham nhat)\b/.test(actual))return false;
  if(/\b(?:o dau|trang nao|cong nao|he thong nao|where)\b/.test(normalized)&&
    !/\b(?:portal|cong thong tin|trang thong tin|phong dao tao|tai |tren |thong qua)\b/.test(actual))return false;
  if(/\b(?:tro lai hoc|nhap hoc lai|quay lai hoc)\b/.test(normalized)&&
    !/\b(?:tro lai hoc|nhap hoc lai|quay lai hoc|du tuyen dau vao)\b/.test(actual))return false;
  if(citations.some(c=>matchesClauseEvidence(normalized,c)))return true;
  // Concept-level evidence overlap for retrieval planning, independent of
  // word order. These equivalences are not policy facts. Require both a
  // subject and the requested procedural facet in actual approved text.
  const course=/\b(?:mon|hoc phan|hoc tap|course)\b/;
  const register=/\b(?:chon|dang ky|ghi danh|register|enrol)\b/;
  const place=/\b(?:trang|cong|he thong|o dau|where|portal)\b/;
  if(course.test(normalized)&&register.test(normalized)&&place.test(normalized)){
    return citations.some(c=>{
      const actual=normalize(c.excerpt);
      return course.test(actual)&&register.test(actual)&&place.test(actual);
    });
  }
  return false;
}
export function hasExplicitRegulationCohort(question:string):boolean {
  const scope=detectRequestedCohort(normalize(question));
  return scope==="K2021_K2025" || scope==="K2026_PLUS";
}

function citationScope(c:DocumentCitation):CohortScope {
  return COHORT_DISCLOSURE.K2021_K2025.marker.test(c.section+" "+c.version+" "+c.title) ? "K2021_K2025" :
    COHORT_DISCLOSURE.K2026_PLUS.marker.test(c.section+" "+c.version+" "+c.title) ? "K2026_PLUS" : "ALL_ACTIVE";
}
/** Exact source sentences only; never cut at character limits or split off a
 * subsequent explicit exception/condition. Partial displays remain labelled. */
function verifiedSourceSpans(text:string):string[]{
  const parts=text.split(/(?<=[.!?])\s+(?=\p{Lu})/u);
  const result=[text];
  const qualification=/^(?:tuy nhien|truong hop|ngoai le|tru|neu|chi khi|dong thoi|mat khac|however|except|unless|provided)/;
  if(parts.length>1&&parts.length<=5){
    for(const [i,part] of parts.entries()){
      if(/^\p{Lu}/u.test(part)&&/[.!?;]$/.test(part)&&
        !qualification.test(normalize(part))&&
        !parts.slice(i+1).some(next=>qualification.test(normalize(next))))result.push(part);
    }
  }
  return [...new Set(result)];
}

interface VerifiedEvidenceSpan {
  id:string;label:string;detail:string;cohortScope:CohortScope;
}
/** Model sees only complete verified source spans and one scope. When full
 * excerpts cannot fit, offer one exact independently relevant sentence per
 * citation if all fit. No partial set may be passed as a complete evidence
 * plan. The provider can reorder spans, not shorten or change them. */
export function sourceUnitPlan(citations:readonly DocumentCitation[],question?:string):VerifiedEvidenceSpan[] {
  const scopes=new Set(citations.map(citationScope));
  if(!citations.length||citations.length>MAX_DOCUMENT_CITATIONS||scopes.size!==1||
    !citations.every(c=>isPublicText(c.excerpt,300)))return [];
  const full=citations.map(c=>({id:c.id,label:c.section,detail:c.excerpt,cohortScope:citationScope(c)}));
  if(full.map(c=>c.detail).join(" ").length<=300)return full;
  if(!question)return [];
  const terms=claimTerms(canonicalizeAcademicConcepts(normalize(question)));
  // The partial note and mandatory scope must also fit the 360-char wire.
  // Reserve room for the longest localized scope and explanation.
  const budget=255;
  let best:{choices:VerifiedEvidenceSpan[];score:number}|null=null;
  const candidates=citations.map(c=>verifiedSourceSpans(c.excerpt)
    .filter(detail=>terms.some(t=>claimTerms(detail).includes(t)))
    .map(detail=>({id:c.id,label:c.section,detail,cohortScope:citationScope(c)})));
  function choose(index:number,choices:VerifiedEvidenceSpan[]){
    if(index===candidates.length){
      const joined=choices.map(c=>c.detail).join(" ");
      if(joined.length>budget)return;
      const hits=new Set(claimTerms(joined));
      const score=terms.filter(t=>hits.has(t)).length*10+
        choices.filter(c=>c.detail===citations.find(row=>row.id===c.id)?.excerpt).length-joined.length/1000;
      if(best===null||score>best.score)best={choices,score};
      return;
    }
    for(const candidate of candidates[index])choose(index+1,[...choices,candidate]);
  }
  choose(0,[]);
  const selected=best as {choices:VerifiedEvidenceSpan[];score:number}|null;
  return selected?.choices??[];
}

/** Fully generic extractive answer. Preserve complete approved source text;
 * when the wire cap cannot contain every linked clause, make the incomplete
 * display explicit and keep every citation card. No truncation of a condition
 * or unsupported paraphrase. A verified plan may reorder but cannot omit IDs. */
export function renderSourceUnit(
  citations:readonly DocumentCitation[],locale:"vi"|"en",preferredIds?:readonly string[],question?:string,
  selectedSpans?:readonly VerifiedEvidenceSpan[],maxLength=360,
):string {
  let order=preferredIds?.length===citations.length && new Set(preferredIds).size===citations.length &&
    preferredIds.every(id=>citations.some(c=>c.id===id))
    ? preferredIds.map(id=>citations.find(c=>c.id===id)!) : citations;
  if(!order.length)return "";
  const restrictions=question?requestedQualifierKinds(question):[];
  const hasRestricted=restrictions.length>0&&order.some(c=>qualifierCoverage(question!,c.excerpt)>0);
  if(hasRestricted){
    order=[...order].sort((a,b)=>qualifierCoverage(question!,b.excerpt)-qualifierCoverage(question!,a.excerpt));
  }
  const scopes=new Set(order.map(citationScope));
  const scope=scopes.size===1 ? citationScope(order[0]) : null;
  const label=scope==="K2021_K2025"?"K2021–K2025":scope==="K2026_PLUS"?(locale==="vi"?"K2026+ (trừ diện chuyển tiếp Điều 27)":"K2026+ (subject to Article 27)"):null;
  const intro=locale==="vi" ? label?`Theo quy định khóa ${label}: `:"Theo các nguồn UTH đã xác minh: "
    : label?`For cohorts ${label}: `:"According to the verified UTH sources: ";
  if(selectedSpans&&selectedSpans.length===order.length&&scopes.size===1&&
    order.every(c=>selectedSpans.some(s=>s.id===c.id&&s.cohortScope===citationScope(c)&&verifiedSourceSpans(c.excerpt).includes(s.detail)))){
    const selected=order.map(c=>selectedSpans.find(s=>s.id===c.id)!.detail);
    const shortened=selected.some((text,index)=>text!==order[index].excerpt);
    const note=shortened?(locale==="vi"?" Xem đầy đủ các điều kiện ở nguồn đính kèm.":" See all applicable conditions in the attached citations."):"";
    const rendered=intro+selected.map((text,index)=>
      `${hasRestricted&&index>0&&qualifierCoverage(question!,text)===0?(locale==="vi"?"Quy định liên quan: ":"Related rule: "):""}“${text}”`).join(" ")+note;
    if(rendered.length<=maxLength&&(!hasRestricted||requiredQualifierCoverage(question!,selected)))return rendered;
  }
  const quote=(c:DocumentCitation,index:number)=> {
    const related=hasRestricted&&index>0&&qualifierCoverage(question!,c.excerpt)===0;
    return `${related?(locale==="vi"?"Quy định liên quan: ":"Related rule: "):""}“${c.excerpt}”`;
  };
  const quotes=order.map(quote);
  const full=intro+quotes.join(" ");
  if(full.length<=maxLength && scopes.size===1)return full;
  // Mixed-scope answers require labels per excerpt. Never imply that the
  // first source alone establishes the rule for the other intake.
  const partial=locale==="vi"?" Xem đầy đủ các điều kiện ở nguồn đính kèm.":" See all applicable conditions in the attached citations.";
  const scoped=(c:DocumentCitation)=> {
    const sc=citationScope(c);
    const tag=sc==="K2021_K2025"?"K2021–K2025":sc==="K2026_PLUS"?(locale==="vi"?"K2026+ (trừ Điều 27)":"K2026+ (Article 27)"):null;
    return tag?`${tag}: “${c.excerpt}”`:`“${c.excerpt}”`;
  };
  if(scopes.size>1){const scopedFull=order.map(scoped).join(" ");if(scopedFull.length<=maxLength)return scopedFull;}
  // Pick exact complete sentence spans across the verified citations.
  // Bound the combinations (<=3 evidence cards) and never cut at an
  // arbitrary character limit or detach a sentence from a following
  // explicit qualification. An incomplete display is always labelled.
  const compactScope=(c:DocumentCitation)=>{
    const sc=citationScope(c);
    return sc==="K2021_K2025"?"K2021–K2025":sc==="K2026_PLUS"?(locale==="vi"?"K2026+ (trừ Điều 27)":"K2026+ (Article 27)"):null;
  };
  const shortIntro=scopes.size===1&&compactScope(order[0])?`${compactScope(order[0])}: `:"";
  const terms=question?claimTerms(canonicalizeAcademicConcepts(normalize(question))):[];
  const requested=question?normalize(question):"";
  const asksQuantity=/\b(?:bao nhieu|bao lau|may (?:ngay|tuan|ky|tiet|gio|tin chi)|toi da|toi thieu|it nhat|how (?:many|long)|maximum|minimum)\b/.test(requested);
  const asksPlace=/\b(?:o dau|noi nao|cong nao|trang nao|where|portal)\b/.test(requested);
  const asksActor=/\b(?:ai (?:cham|duyet|giai quyet|cap|xu ly)|nguoi (?:cham|phu trach)|who)\b/.test(requested);
  type DisplaySpan={citation:DocumentCitation;text:string};
  function display(span:DisplaySpan){
    const tag=scopes.size>1?compactScope(span.citation):null;
    return `${tag?tag+": ":""}“${span.text}”`;
  }
  const spanChoices=order.map(citation=>verifiedSourceSpans(citation.excerpt).map(text=>({citation,text})));
  const termFrequency=new Map(terms.map(t=>[t,order.filter(c=>claimTerms(c.excerpt).includes(t)).length]));
  let best:{text:string;score:number}|null=null;
  const note=locale==="vi"?" Xem đầy đủ các điều kiện ở nguồn đính kèm.":" See all applicable conditions in the attached citations.";
  function evaluate(chosen:DisplaySpan[]){
    if(!chosen.length||(hasRestricted&&!requiredQualifierCoverage(question!,chosen.map(s=>s.text))))return;
    const ordered=hasRestricted?[...chosen].sort((a,b)=>qualifierCoverage(question!,b.text)-qualifierCoverage(question!,a.text)):chosen;
    const rendered=shortIntro+ordered.map(display).join(" ")+note;
    if(rendered.length>maxLength)return;
    const hits=new Set(chosen.flatMap(span=>claimTerms(span.text)).filter(t=>termFrequency.has(t)));
    const relevance=[...hits].reduce((total,t)=>total+1/Math.max(1,termFrequency.get(t)??1),0);
    const askedFacet=chosen.reduce((total,span)=>{
      const n=normalize(span.text);
      const matching=terms.some(t=>claimTerms(span.text).includes(t));
      if(!matching&&terms.length)return total;
      return total+(asksQuantity&&/\b\d+(?:\s+\d+)*\s*(?:ngay|tuan|thang|nam|hoc ky|tin chi|gio|tiet|phan tram|diem)\b/.test(n)?2:0)
        +(asksPlace&&/\b(?:phong dao tao|cong sinh vien|portal|trang web|gui|nop|tai)\b/.test(n)?2:0)
        +(asksActor&&/\b(?:giang vien|khoa|vien|bo mon|hieu truong|phong)\b/.test(n)?2:0);
    },0);
    // Distinct evidence coverage matters more than a repetitive long quote.
    // Prefer exact full source when equally relevant and equally scoped.
    const score=relevance*10+askedFacet*8+chosen.length*4+
      chosen.filter(span=>span.text===span.citation.excerpt).length- rendered.length/1000;
    if(best===null||score>best.score)best={text:rendered,score};
  }
  function choose(i:number,chosen:DisplaySpan[]){
    if(i===spanChoices.length){evaluate(chosen);return;}
    choose(i+1,chosen);
    for(const span of spanChoices[i])choose(i+1,[...chosen,span]);
  }
  choose(0,[]);
  const selected=best as {text:string;score:number}|null;
  if(selected)return selected.text;
  return locale==="vi"?"Mình tìm được các điều khoản liên quan đã xác minh. Bạn xem đầy đủ nội dung và phạm vi trong các nguồn bên dưới."
    :"I found the relevant verified clauses. Please check their complete text and scope in the citations.";
}

// Model selection and deterministic fallback share one evidence contract.
// Only standalone, complete excerpts for one coherent scope can be chosen;
// a model can select an approved excerpt but cannot write a factual claim.
export function academicExcerptChoices(question:string,citations:readonly DocumentCitation[]) {
  const normalized=canonicalizeAcademicConcepts(normalize(question));
  if (citations.length<2 || splitRegulationClauses(question).length ||
    academicRelation(question) || creditIntent(normalized)!=="OTHER" ||
    isAcademicLeaveQuery(normalized) || selectRegulation2026(normalized) ||
    /\b(?:va|hoac|neu|ngoai le|so sanh|ca hai|dong thoi)\b/.test(normalized)) return [];
  const scopeFor=(c:DocumentCitation):CohortScope =>
    COHORT_DISCLOSURE.K2021_K2025.marker.test(c.section+" "+c.version+" "+c.title) ? "K2021_K2025" :
    COHORT_DISCLOSURE.K2026_PLUS.marker.test(c.section+" "+c.version+" "+c.title) ? "K2026_PLUS" : "ALL_ACTIVE";
  const scopes=new Set(citations.map(scopeFor));
  if (scopes.size!==1 || citations.some(isRegulation2026Citation) ||
    new Set(citations.map(c=>c.url+"\n"+c.version)).size!==1) return [];
  const terms=claimTerms(normalized);
  if(terms.length<2)return [];
  return citations.filter(c=>{
    const text=c.excerpt.trim();
    if (!/^\p{Lu}/u.test(text) || !/[.!?;]$/.test(text) || text.length>285 || !isPublicText(text,300))return false;
    const actual=new Set(claimTerms(c.section+" "+text));
    return terms.every(t=>actual.has(t));
  }).map(c=>({id:c.id,label:c.section,detail:c.excerpt,cohortScope:scopeFor(c)}));
}
export function renderAcademicExcerpt(
  excerpt:string, scope:CohortScope, locale:"vi"|"en",
):string|null {
  const prefix=locale==="vi"
    ? scope==="ALL_ACTIVE" ? "Theo nguồn UTH đã xác minh: " : `Với khóa ${scope==="K2021_K2025"?"K2021–K2025":"K2026+"}: `
    : scope==="ALL_ACTIVE" ? "According to the verified UTH source: " : `For cohorts ${scope==="K2021_K2025"?"K2021–K2025":"K2026+"}: `;
  const more=locale==="vi"?" Xem các trích dẫn còn lại.":" See the other citations.";
  const result=prefix+`“${excerpt}”`+more;
  return result.length<=360 ? result : null;
}

function projectCitation(row: ReviewedDocumentPassage): DocumentCitation {
  const { id, url, excerpt, verifiedAt, effectiveFrom } = row;
  let { title, section, version } = row;
  const scope = effectiveCohort(row);
  if (scope !== "ALL_ACTIVE") {
    const disclosure = COHORT_DISCLOSURE[scope];
    if (!disclosure.marker.test(version)) {
      const candidateVersion = `${version} • ${disclosure.badge}`;
      if (isPublicText(candidateVersion, 40)) {
        version = candidateVersion;
      }
    }
    if (!disclosure.marker.test(section)) {
      const fullSection = `${section} • ${disclosure.note}`;
      const compactSection = `${section} (${disclosure.badge})`;
      if (isPublicText(fullSection, 80)) {
        section = fullSection;
      } else if (isPublicText(compactSection, 80)) {
        section = compactSection;
      }
    }
    if (!disclosure.marker.test(`${version} ${section} ${title}`)) {
      const candidateTitle = `${title} (${disclosure.badge})`;
      if (isPublicText(candidateTitle, 160)) {
        title = candidateTitle;
      } else {
        const maxPrefix = 40 - disclosure.badge.length - 3;
        version = `${version.slice(0, Math.max(1, maxPrefix)).trimEnd()} • ${disclosure.badge}`;
      }
    }
  }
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

function splitRegulationClauses(question: string): string[] {
  const segments = question
    .split(CLAUSE_SPLIT)
    .map((part) => part.trim())
    .filter(Boolean);
  if (segments.length < 2 || segments.length > MAX_DOCUMENT_CITATIONS) return [];
  const allIndependentQuestions = segments.every((segment) => {
    const norm = normalize(segment);
    const tokenCount = norm.split(" ").filter(Boolean).length;
    return tokenCount >= 4 && isRegulationQuestion(segment) && CLAUSE_INTERROGATIVE.test(norm);
  });
  return allIndependentQuestions ? segments : [];
}

const FOLLOW_UP_META_WORDS = new Set([
  "the", "con", "vay", "thi", "sao", "nhu", "nao", "la", "gi", "co", "khong", "ko",
  "dc", "duoc", "neu", "voi", "cho", "em", "minh", "toi", "hoi", "xin", "nhe", "nha",
  "khoa", "nam", "tan", "sinh", "vien", "tuyen", "nhap", "hoc", "truong", "uth",
  "bao", "nhieu", "tien", "phi", "lau", "ngay", "han", "ho", "so", "giay", "to", "can", "nop",
  "thong", "tu", "tt", "what", "about", "how", "for", "cohort", "intake", "and", "or",
]);

function extractNovelFollowUpTokens(normalizedQuestion: string): string[] {
  return normalizedQuestion
    .split(" ")
    .filter(
      (tok) =>
        tok.length >= 2 &&
        !FOLLOW_UP_META_WORDS.has(tok) &&
        !/^k?20\d{2}$/.test(tok) &&
        !/^k\d{2}$/.test(tok) &&
        !/^\d+$/.test(tok),
    );
}

async function answerVerifiedPolicyGroup(
  policy: NonNullable<ReturnType<typeof selectRegulation2026>>,
  policyCohort: RequestedCohort,
  documents: DocumentAnswers,
  now: () => number,
  signal: AbortSignal,
  usedAnchorFallback = false,
): Promise<DocumentAnswer> {
  if (!documents.lookup2026) return insufficient();
  try {
    const rows = await documents.lookup2026(policy.ids, signal);
    const lookupNow = now();
    const byId = new Map(rows.map((row) => [row.id, row]));
    const matched = policy.ids.map((id) => byId.get(id));
    if (rows.length !== policy.ids.length || matched.some((row) =>
      !row || !isRegulation2026Citation(row) || row.sourceSha256 !== REGULATION_2026_SHA256
      || effectiveCohort(row) !== policy.scope || !isCurrentApprovedPassage(row, lookupNow))) {
      return insufficient();
    }
    if (policy.scope === "K2026_PLUS" && policyCohort !== "K2026_PLUS") return insufficient();
    if (!(await Promise.all(matched.map((row) => matchesRegulation2026Excerpt(row!)))).every(Boolean)) {
      return insufficient();
    }
    if(policy.ids.every(id=>id.startsWith("uth-reg26-leave-"))&&
      !await verifyProcedureBindings(policy.ids,rows))return insufficient();
    if (documents.checkRevisionConflict &&
      await documents.checkRevisionConflict(policy.ids, signal)) return insufficient();
    if (!matched.every((row) => isCurrentApprovedPassage(row!, now()))) return unavailable();
    const citations = matched.map((row) => projectCitation(row!));
    if (!citations.every((c) => isPublicText(c.title, 160) && isPublicText(c.section, 80) && isPublicText(c.version, 40))) {
      return unavailable();
    }
    return {
      status: "EXACT_MATCH", messageCode: "REGULATION_SOURCE_MATCH",
      citations, degraded: false,
      ...(policy.ids.every(id=>id.startsWith("uth-reg26-leave-"))?{sourceUnit:true}:{}),
      contextSeed: { procedure: "ACADEMIC_REGULATION_PHASE2", cohortScope: policy.scope, usedAnchorFallback },
    };
  } catch {
    return unavailable(true);
  }
}

type CertificateFacet="LOCATION"|"SUPPORT"|"TYPES";
function certificateFacet(question:string):CertificateFacet|null {
  if(/\b(?:chua (?:co|hien|duoc cap nhat)|khong thay|ho tro|lien he|lien lac|hoi ai|support|contact)\b/.test(question))return "SUPPORT";
  if(FACET_CERT_ELIGIBILITY.test(question)||/\b(?:loai nao|nhung loai|cac loai|loai giay|danh muc|types?|which certificates?)\b/.test(question))return "TYPES";
  if(CERTIFICATE_REGISTRATION_INTENT.test(question))return "LOCATION";
  return null;
}
function combinedCertificateTarget(anchor:string,question:string):string{
  return certificateFacet(normalize(question))?normalize(question):normalize(anchor+" "+question);
}
function matchesCertificateFacet(excerpt:string,facet:CertificateFacet):boolean{
  const e=normalize(excerpt);
  if(facet==="SUPPORT")return /\b(?:phong dao tao|lien lac|lien he)\b/.test(e);
  if(facet==="TYPES")return /\b(?:gom|bao gom|danh muc|include|such as)\b/.test(e);
  return /\b(?:portal|cong sinh vien|cong thong tin|dang ky (?:tai|tren)|trang web)\b/.test(e);
}

async function answerSingleRegulationQuestion(
  question: string,
  documents: DocumentAnswers,
  now: () => number,
  signal: AbortSignal,
  followUpContext?: RegulationFollowUpContext,
  explicitScopeOverride?: Exclude<CohortScope,"ALL_ACTIVE">,
  discoveredAcademic=false,
): Promise<DocumentAnswer> {
  const rawNormalized = normalize(question);
  const cohortOnly = Boolean(followUpContext && /^(?:(?:con|the|vay|neu|minh|em|toi)\s+)*(?:k\s*(?:20)?\d{2}|khoa\s+(?:tuyen sinh\s+)?(?:nam\s+)?(?:20)?\d{2})(?:\s+(?:thi sao|sao|nhe|nha|a|vay|roi))?$/.test(rawNormalized));
  const normalizedBase = canonicalizeAcademicConcepts(cohortOnly&&followUpContext?normalize(followUpContext.anchorQuery+" "+question):rawNormalized);
  const normalized = /\btin chi\b/.test(normalizedBase)&&/\b(?:toi da|toi thieu|bao nhieu tin chi|nhieu nhat)\b/.test(normalizedBase)&&/\bdang ky\b/.test(normalizedBase)
    ?normalizeRegulationQualifierQuestion(normalizedBase):normalizedBase;
  const examWeightQuery = /\b(?:diem thi ket thuc hoc phan|diem ket thuc hoc phan|thi ket thuc hoc phan)\b/.test(normalized)
    && /\b(?:phan tram|trong so|ty trong|chiem)\b/.test(normalized)
    && !/\b(?:truc tuyen|online|bao ve do an|bao ve khoa luan)\b/.test(normalized);
  const rewrittenQuery = examWeightQuery ? "diem qua trinh trong so diem ket thuc hoc phan ty trong"
    : normalized !== rawNormalized ? normalized : question;
  const explicitCert = STUDENT_CERTIFICATE.test(normalized);
  const inheritedPayment = followUpContext && academicRelation(followUpContext.anchorQuery) === "TUITION_REGISTRATION"
    ? tuitionPaymentFollowUp(question) : null;
  const relation = academicRelation(question) ?? ((cohortOnly || inheritedPayment) && followUpContext ? academicRelation(followUpContext.anchorQuery) : null);
  const explicitAcademic = relation !== null || ACADEMIC_REGULATION.test(normalized) || ACADEMIC_GRADE_PLUS.test(normalized)
    || isAcademicLeaveQuery(normalized) || selectRegulation2026(normalized) !== null;
  const inheritedCert = !explicitCert && !explicitAcademic
    && followUpContext?.procedure === "STUDENT_CERTIFICATE_REGISTRATION";
  let isCertificate = explicitCert || inheritedCert;
  let typedProcedure=parseProcedureIntent(normalized,isCertificate?"CERTIFICATE":undefined);
  if (!isCertificate && !explicitAcademic && !followUpContext && !discoveredAcademic) {
    return insufficient();
  }
  if (isCertificate && !documents.query && !followUpContext
    && (UNSUPPORTED_CERTIFICATE_DETAILS.test(normalized) || !CERTIFICATE_REGISTRATION_INTENT.test(normalized))) {
    return insufficient();
  }

  // Explicit scope overrides inherited scope; the new policy route does not
  // infer eligibility under Article 27 solely from a year.
  const explicitPolicyCohort = detectRequestedCohort(rawNormalized);
  if(relation&&explicitPolicyCohort===null&&EXPLICIT_COHORT_MENTION.test(rawNormalized))return insufficient();
  const policyCohort = explicitPolicyCohort ?? explicitScopeOverride
    ?? (followUpContext?.cohortScope === "ALL_ACTIVE" ? null : followUpContext?.cohortScope ?? null);
  if (relation && policyCohort === null) {
    if (inheritedPayment === "PAID") return insufficient();
    // A shared result requires agreement from both reviewed regulatory groups.
    if (!documents.lookup2026) return insufficient();
    const commonQuestion = inheritedPayment === "DEBT" ? "Chưa đóng học phí có được đăng ký học phần không?" : question;
    const [older, newer] = await Promise.all([
      answerSingleRegulationQuestion(`${commonQuestion} K2023`, documents, now, signal),
      answerSingleRegulationQuestion(`${commonQuestion} K2026`, documents, now, signal),
    ]);
    const oldLock = older.citations.find(c => tuitionRegistrationEvidence(c.excerpt) === "LOCK");
    const oldUnlock = older.citations.find(c => tuitionRegistrationEvidence(c.excerpt) === "UNLOCK");
    const newLock = newer.citations.find(c => c.id === "uth-reg26-tuition-lock");
    if (older.status !== "EXACT_MATCH" || newer.status !== "EXACT_MATCH" || !oldLock || !oldUnlock || !newLock) return insufficient();
    // A deadline/reopening request requires its exact scope, not only a common
    // prohibition. No generic unlock timing is claimed.
    if (/\b(?:bao lau|khi nao|may ngay|mo khoa|mo lai|sau khi dong|dong roi|nop roi|(?:dong|nop) hoc phi roi|da (?:dong|nop) hoc phi)\b/.test(normalized)) return insufficient();
    return { status: "EXACT_MATCH", messageCode: "REGULATION_SOURCE_MATCH", citations: [oldLock, oldUnlock, newLock], degraded: older.degraded || newer.degraded, contextSeed: { procedure: "ACADEMIC_REGULATION_PHASE2", cohortScope: "ALL_ACTIVE", usedAnchorFallback: Boolean(inheritedPayment) } };
  }
  if (relation && policyCohort === "MULTI_COHORT") return insufficient();
  const cohortOnlyFollowUp = cohortOnly && explicitPolicyCohort !== null;
  const directPolicy = !isCertificate ? selectRegulation2026(normalized) : null;
  // A verified prior regulation question can supply the topic, but only a
  // cohort-only continuation may reuse it; an independently worded request
  // must select a policy from its current text, never inherit stale conditions.
  const anchorPolicy = !directPolicy && !isCertificate && (cohortOnlyFollowUp || inheritedPayment) && followUpContext
    ? selectRegulation2026(canonicalizeAcademicConcepts(normalize(followUpContext.anchorQuery))) : null;
  const policy = directPolicy ?? anchorPolicy;
  if (policyCohort==="K2021_K2025" && /\bhoc phan dieu kien\b/.test(normalized) &&
    /\b(?:diem|dat|rot|khong dat)\b/.test(normalized))return insufficient();
  // Mixed reassessment/whole-course retake is not a single interchangeable
  // procedure. Likewise a named curricular prerequisite requires an actual
  // course catalogue, not only the regulation's abstract definition.
  if(!isCertificate && /\b(?:thi lai|danh gia lai)\b/.test(normalized) && /\bhoc lai\b/.test(normalized) &&
    !/\b(?:diem thanh phan|danh gia thanh phan)\b/.test(normalized))return insufficient();
  if(!isCertificate && /\b(?:tien quyet|hoc truoc|song hanh)\b/.test(normalized) &&
    /\b(?:cua mon|cua hoc phan|mon nao|hoc phan nao|tien quyet mon)\b/.test(normalized))return insufficient();

  // No approved legacy source establishes registration rounds/result timing
  // in the existing corpus. Do not substitute generic portal/prerequisite
  // instructions for that specific unsupported aspect.
  if(policyCohort==="K2021_K2025" && !isCertificate &&
    /\bdang ky hoc phan\b/.test(normalized) &&
    (/\b(?:dot dieu chinh|dot dang ky|may dot|bao nhieu dot)\b/.test(normalized) ||
      /\bket qua dang ky\b/.test(normalized)&&/\b(?:khi nao|bao lau|cong bo|luc nao)\b/.test(normalized)))return insufficient();
  if(policyCohort==="K2026_PLUS" && isAcademicLeaveQuery(normalized) &&
    /\b(?:nhap hoc lai|tro lai hoc|quay lai hoc|xin thoi hoc|da thoi hoc)\b/.test(normalized) &&
    !/\bcanh bao hoc tap\b/.test(normalized))return insufficient();

  // Common leave-count fact requires both independently verified revisions;
  // duration/eligibility differ and must never be silently merged.
  if(policyCohort===null && isAcademicLeaveQuery(normalized) &&
    /\btinh vao thoi gian (?:dao tao|hoc tap)\b/.test(normalized) &&
    !isUnverifiedLeaveReason(normalized) && documents.query && documents.lookup2026) {
    const [legacy,current]=await Promise.all([
      answerSingleRegulationQuestion(`${question} K2023`,documents,now,signal),
      answerSingleRegulationQuestion(`${question} K2026`,documents,now,signal),
    ]);
    const old=legacy.citations.find(c=>c.id==="uth-draft-20261229-leave-duration");
    const modern=current.citations.find(c=>c.id==="uth-reg26-leave-count");
    if(legacy.status!=="EXACT_MATCH"||current.status!=="EXACT_MATCH"||!old||!modern)return insufficient();
    return {status:"EXACT_MATCH",messageCode:"REGULATION_SOURCE_MATCH",citations:[old,modern],degraded:false,
      sourceUnit:true,
      contextSeed:{procedure:"ACADEMIC_REGULATION_PHASE2",cohortScope:"ALL_ACTIVE"}};
  }
  if (isUnverifiedLeaveReason(cohortOnlyFollowUp && followUpContext
    ? canonicalizeAcademicConcepts(normalize(followUpContext.anchorQuery)) : normalized)) return insufficient();
  if(typedProcedure?.family==="LEAVE"&&policyCohort==="K2026_PLUS"&&documents.lookup2026){
    const ids=procedureUnitIds(typedProcedure,"K2026_PLUS");
    if(!ids)return insufficient();
    return answerVerifiedPolicyGroup({ids,scope:"K2026_PLUS"},policyCohort,documents,now,signal,cohortOnlyFollowUp);
  }
  if (!isCertificate && documents.lookup2026 && policyCohort !== "K2021_K2025"
    && hasConflictingRegulation2026Questions(normalized)) return insufficient();
  if (policy && documents.lookup2026 &&
    (policy.scope === "ALL_ACTIVE" || policyCohort !== "K2021_K2025")) {
    return answerVerifiedPolicyGroup(policy, policyCohort, documents, now, signal, Boolean(anchorPolicy)||cohortOnlyFollowUp);
  }

  let candidates: ReviewedDocumentPassage[];
  let usedAnchorFallback = false;
  try {
    const timestamp = now();
    const canonicalRelationQuery = relation && (policyCohort === "K2021_K2025" || policyCohort === "K2026_PLUS") ? canonicalTuitionRegistrationQuery(policyCohort) : undefined;
    // Generic source discovery uses the original normalized question and
    // caller scope; do not append curated answer-family terms to inflate
    // retrieval rank. Semantic planning is optional and separately vetted.
    const discoveryQuery=rewrittenQuery;
    const combinedQuery = followUpContext ? `${followUpContext.anchorQuery} ${question}`.trim() : question;
    const combinedNormalized = followUpContext ? canonicalizeAcademicConcepts(normalize(combinedQuery)) : normalized;
    let loaded: readonly ReviewedDocumentPassage[] = [];
    const constraints: DocumentSearchConstraints = {
      scope: policyCohort === "MULTI_COHORT" ? null : policyCohort,
      // A linked policy group can legitimately span different facets. Strict
      // facets are enforced again at answer time; keep its companion clauses.
      facets: relation || typedProcedure || isAcademicLeaveQuery(combinedNormalized) ? [] : detectRequestedStrictFacets(normalized, isCertificate),
    };
    if (documents.query) {
      // A cohort-only continuation modifies applicability, not document topic.
      // Searching the bare cohort first could rank unrelated regulation rows.
      if ((cohortOnlyFollowUp || inheritedPayment || inheritedCert || !explicitAcademic) && followUpContext) {
        loaded = await documents.query(canonicalRelationQuery ?? combinedQuery, signal, undefined, constraints);
        usedAnchorFallback = loaded.length > 0;
      } else {
        loaded = await documents.query(canonicalRelationQuery ?? discoveryQuery, signal, undefined, constraints);
        if (loaded.length === 0 && followUpContext) {
          loaded = await documents.query(combinedQuery, signal, undefined, constraints);
          usedAnchorFallback = loaded.length > 0;
        }
      }
      if (loaded.length === 0 && documents.load) {
        loaded = filterByStaticQuestionRelevance(documents.load(), cohortOnlyFollowUp ? combinedNormalized : normalized, isCertificate);
        if (cohortOnlyFollowUp && loaded.length > 0) usedAnchorFallback = true;
        if (loaded.length === 0 && followUpContext) {
          loaded = filterByStaticQuestionRelevance(documents.load(), combinedNormalized, isCertificate);
          usedAnchorFallback = loaded.length > 0;
        }
      }
    } else if (documents.load) {
      loaded = filterByStaticQuestionRelevance(documents.load(), normalized, isCertificate);
      if (loaded.length === 0 && followUpContext) {
        loaded = filterByStaticQuestionRelevance(documents.load(), combinedNormalized, isCertificate);
        usedAnchorFallback = loaded.length > 0;
      }
    } else {
      return unavailable();
    }
    if (usedAnchorFallback && loaded.length > 0 && !inheritedPayment && !inheritedCert) {
      const novelTokens = extractNovelFollowUpTokens(normalized);
      if (novelTokens.length > 0) {
        const matchedNovel = loaded.filter((row) => {
          const hayWords = new Set(normalize(`${row.title} ${row.section} ${row.excerpt}`).split(" ").filter(Boolean));
          return novelTokens.some((tok) => hayWords.has(tok));
        });
        if (matchedNovel.length === 0) return insufficient();
        loaded = matchedNovel;
      }
    }
    const domainScoped = discoveredAcademic&&!explicitAcademic&&!isCertificate?loaded:loaded.filter((row) =>
      isCertificate ? row.procedure === "STUDENT_CERTIFICATE_REGISTRATION" : row.procedure !== "STUDENT_CERTIFICATE_REGISTRATION"
    );
    const rankOrder = new Map(loaded.map((row, idx) => [row.id, idx]));
    const valid = selectActiveSectionVersions(
      domainScoped.filter((row) => isCurrentApprovedPassage(row, timestamp)),
    );
    candidates = documents.query
      ? valid
      : valid.sort((left, right) =>
          (rankOrder.get(left.id) ?? Number.MAX_SAFE_INTEGER) - (rankOrder.get(right.id) ?? Number.MAX_SAFE_INTEGER)
          || Date.parse(right.verifiedAt) - Date.parse(left.verifiedAt)
          || left.id.localeCompare(right.id)
        );
  } catch {
    return unavailable(true);
  }

  if (candidates.length === 0) return unavailable();
  if(discoveredAcademic&&!typedProcedure){
    typedProcedure=discoverProcedureIntent(normalized,candidates);
    if(typedProcedure?.family==="CERTIFICATE"){
      isCertificate=true;
      candidates=candidates.filter(row=>row.procedure==="STUDENT_CERTIFICATE_REGISTRATION");
    }else candidates=candidates.filter(row=>row.procedure!=="STUDENT_CERTIFICATE_REGISTRATION");
    if(!candidates.length)return insufficient();
    if(policyCohort===null&&!policy&&typedProcedure?.family!=="CERTIFICATE")return insufficient();
  }
  if(isCertificate){
    if(hasSameSectionConflict(candidates))return insufficient();
    if(typedProcedure?.family==="CERTIFICATE"&&hasReviewedProcedureCandidate("CERTIFICATE",candidates)){
      let rows:ReviewedDocumentPassage[]|null;
      try{
        rows=await expandReviewedProcedureEvidence(typedProcedure,"ALL_ACTIVE",candidates,
          documents.lookupEvidenceUnit?ids=>documents.lookupEvidenceUnit!(ids,signal):undefined);
        if(!rows||!documents.checkRevisionConflict||await documents.checkRevisionConflict(rows.map(row=>row.id),signal))return insufficient();
      }catch{return unavailable(true);}
      if(!rows.every(row=>isCurrentApprovedPassage(row,now())))return unavailable();
      return {status:"EXACT_MATCH",messageCode:"REGULATION_SOURCE_MATCH",citations:rows.map(projectCitation),degraded:false,sourceUnit:true,
        contextSeed:{procedure:"STUDENT_CERTIFICATE_REGISTRATION",cohortScope:"ALL_ACTIVE",usedAnchorFallback}};
    }
    const target=inheritedCert&&followUpContext?combinedCertificateTarget(followUpContext.anchorQuery,question):normalized;
    const requested=certificateFacet(target);
    if(requested){
      candidates=candidates.filter(row=>matchesCertificateFacet(row.excerpt,requested));
      if(!candidates.length)return insufficient();
    }
  }
  // A ranked hit in the current regulation is discovery, not authority.
  // Expand only an independently relevant, version-bound reviewed unit.
  // Never publish a partial 2026 clause or silently substitute a legacy rule.
  const currentCandidates = candidates.filter(row => isRegulation2026Citation(row));
  if(typedProcedure?.family==="LEAVE"&&policyCohort==="K2026_PLUS"){
    const ids=procedureUnitIds(typedProcedure,"K2026_PLUS");
    if(!ids||!currentCandidates.some(row=>ids.includes(row.id)))return insufficient();
    return answerVerifiedPolicyGroup({ids,scope:"K2026_PLUS"},policyCohort,documents,now,signal,usedAnchorFallback);
  }
  if (currentCandidates.length && !isCertificate) {
    if (policyCohort === "K2026_PLUS") {
      const group = selectReviewedRegulation2026Group(normalized,currentCandidates);
      if (!group) return insufficient();
      return answerVerifiedPolicyGroup(group,policyCohort,documents,now,signal,usedAnchorFallback);
    }
    if (policyCohort === null || policyCohort === "MULTI_COHORT") {
      // Outside the explicitly validated common payment-lock relation, a
      // current scoped candidate requires applicability clarification.
      if (currentCandidates.some(row => effectiveCohort(row) === "K2026_PLUS")) return insufficient();
    }
    candidates = candidates.filter(row => !isRegulation2026Citation(row));
    if (!candidates.length) return insufficient();
  }
  // A reviewed legacy policy unit can contain complementary extracts in
  // the same legal locator. Resolve the requested aspect via exact source
  // fingerprints instead of treating every differing extract as a conflict.
  const leaveQuestion=cohortOnlyFollowUp && followUpContext
    ? canonicalizeAcademicConcepts(normalize(followUpContext.anchorQuery)) : normalized;
  if (!isCertificate && policyCohort === "K2021_K2025" && (isAcademicLeaveQuery(leaveQuestion)||typedProcedure?.family==="LEAVE")) {
    let unit:ReviewedDocumentPassage[]|null;
    try {unit=typedProcedure?.family==="LEAVE"
      ?await expandReviewedProcedureEvidence(typedProcedure,"K2021_K2025",candidates,documents.lookupEvidenceUnit?ids=>documents.lookupEvidenceUnit!(ids,signal):undefined)
      :await selectLegacyLeaveEvidence(leaveQuestion,candidates,documents.lookupEvidenceUnit
        ? ids=>documents.lookupEvidenceUnit!(ids,signal) : undefined);}
    catch {return unavailable(true);}
    if (!unit || !documents.checkRevisionConflict) return insufficient();
    try {
      if (await documents.checkRevisionConflict(unit.map(row=>row.id),signal)) return insufficient();
    } catch { return unavailable(true); }
    if (!unit.every(row=>isCurrentApprovedPassage(row,now()))) return unavailable();
    const citations=unit.map(projectCitation);
    return {status:"EXACT_MATCH",messageCode:"REGULATION_SOURCE_MATCH",citations,degraded:false,sourceUnit:true,
      contextSeed:{procedure:"ACADEMIC_REGULATION_PHASE2",cohortScope:"K2021_K2025",usedAnchorFallback}};
  }
  if(!isCertificate && !relation && policyCohort==="K2021_K2025") {
    let verified:Awaited<ReturnType<typeof selectLegacyAcademicEvidence>>;
    try {verified=await selectLegacyAcademicEvidence(normalized,candidates,documents.lookupEvidenceUnit
      ? ids=>documents.lookupEvidenceUnit!(ids,signal) : undefined);}
    catch {return unavailable(true);}
    if(verified) {
      if(!verified.rows.length || !documents.checkRevisionConflict)return insufficient();
      try {
        if(await documents.checkRevisionConflict(verified.rows.map(r=>r.id),signal))return insufficient();
      } catch {return unavailable(true);}
      if(!verified.rows.every(r=>isCurrentApprovedPassage(r,now())))return unavailable();
      return {status:"EXACT_MATCH",messageCode:"REGULATION_SOURCE_MATCH",citations:verified.rows.map(projectCitation),degraded:false,
        sourceUnit:true,
        contextSeed:{procedure:"ACADEMIC_REGULATION_PHASE2",cohortScope:"K2021_K2025",usedAnchorFallback}};
    }
  }
  // Payment/fee policy must match tuition evidence. A generic tuition
  // question cannot silently receive an unrelated registration/credit rule.
  if (/\b(?:hoc phi|tuition)\b/.test(normalized)) {
    candidates = candidates.filter(row => /\bhoc phi\b/.test(normalize(row.excerpt)));
    if (!candidates.length) return insufficient();
    const hasTuitionFacet = relation !== null || FACET_FEE.test(normalized)
      || FACET_DEADLINE_DURATION.test(normalized)
      || /\b(?:mien|giam|hoan|bao luu|hoc bong|nghia vu|nop|dong|no|cham dong|thieu|hoan thanh)\b/.test(normalized);
    if (!hasTuitionFacet) return insufficient();
    if (!relation && /\b(?:bao nhieu tien|hoc phi bao nhieu|muc thu|don gia|gia bao nhieu|dong bao nhieu)\b/.test(normalized)) {
      candidates = candidates.filter(row => effectiveFacets(row).includes("FEE") &&
        /\b\d+(?:\s+\d{3})*\s*(?:dong|vnd|nghin|trieu)\b/.test(normalize(row.excerpt)));
      if (!candidates.length) return insufficient();
    }
  }
  const registrationWhere = /\bdang ky hoc phan\b/.test(normalized) &&
    /\b(?:o dau|cong nao|trang nao|online|truc tuyen)\b/.test(normalized) &&
    !/\b(?:dieu kien|tien quyet|hoc truoc|song hanh)\b/.test(normalized);
  if (registrationWhere) {
    candidates = candidates.filter(row => {
      const e=normalize(row.excerpt);
      return /\bdang ky\b/.test(e) &&
        /\b(?:cong thong tin|cong sinh vien|he thong|internet|truc tuyen|online|trang web)\b/.test(e);
    });
    if (!candidates.length) return insufficient();
  }
  for (const [queryPattern, anchorPattern] of TOPIC_ANCHOR_GUARDS) {
    if (queryPattern.test(normalized)) {
      candidates = candidates.filter((row) =>
        anchorPattern.test(normalize(`${row.title} ${row.section} ${row.excerpt}`))
      );
      if (candidates.length === 0) return insufficient();
    }
  }
  const asksImprove = /\bhoc cai thien\b/.test(normalized);
  const asksRetake = /\b(?:hoc lai|rot mon|khong dat hoc phan)\b/.test(normalized) ||
    asksImprove && /\b(?:rot|truot|bi)\s+(?:diem\s+)?f(?:\+)?/.test(normalized);
  if (asksRetake || asksImprove) {
    const retake = (row:ReviewedDocumentPassage) => /\b(?:hoc lai|khong dat|diem f)\b/.test(normalize(row.excerpt));
    const improve = (row:ReviewedDocumentPassage) => /\bhoc cai thien\b/.test(normalize(row.excerpt));
    const gradeConsequence = (row:ReviewedDocumentPassage) => {
      const e = normalize(row.excerpt);
      return /\b(?:cac lan hoc|lan hoc lai|lan hoc cai thien)\b/.test(e) &&
        /\b(?:diem|ket qua)\b/.test(e);
    };
    candidates = candidates.filter(row => asksRetake && retake(row) || asksImprove && improve(row) || gradeConsequence(row));
    if ((asksRetake && !candidates.some(retake)) || (asksImprove && !candidates.some(improve))) return insufficient();
  }
  // Exam weighting is not grading scale or the cap on online assessment.
  if (examWeightQuery) {
    candidates = candidates.filter(row => {
      const e = normalize(row.excerpt);
      return effectiveFacets(row).includes("GRADING_CREDITS") &&
        /\bdiem (?:thi )?ket thuc hoc phan\b/.test(e) && /\b(?:ty trong|trong so)\b/.test(e);
    });
    if (!candidates.length) return insufficient();
  }
  if (hasSameSectionConflict(candidates) || relation && hasOverlappingRevisionConflict(candidates)) return insufficient();
  if (relation) {
    candidates = candidates.filter(row => effectiveCohort(row) === policyCohort && tuitionRegistrationEvidence(row.excerpt) !== null);
    if (!candidates.some(row => tuitionRegistrationEvidence(row.excerpt) === "LOCK") || inheritedPayment === "PAID" && !candidates.some(row => tuitionRegistrationEvidence(row.excerpt) === "UNLOCK")) return insufficient();
  }
  const intent = isCertificate ? "OTHER" : creditIntent(normalized);
  // Keep both cohorts’ credit definitions until the cohort-conflict guard has run.
  candidates = candidates.filter((row) => matchesCreditIntent(intent, row, intent === "CONTACT_HOURS" ? "" : normalized));
  if (candidates.length === 0) return insufficient();

  // Facet Guard (TC212): reject questions asking for specific financial/deadline/dossier details absent from coveredFacets.
  const strictFacets = detectRequestedStrictFacets(normalized, isCertificate).filter(f => !relation || f !== "FEE");
  if (isCertificate && strictFacets.length === 0 && !CERTIFICATE_REGISTRATION_INTENT.test(normalized)) {
    return insufficient();
  }
  const facetMatched = strictFacets.length === 0
    ? candidates
    : candidates.filter((row) => {
      const covered = effectiveFacets(row);
      return strictFacets.every((facet) => covered.includes(facet));
    });
  if (facetMatched.length === 0) return insufficient();

  // Cohort Guard (TC211, Điều 27 TT 56/2026/TT-BGDĐT): prevent cross-cohort misapplication between K2021-K2025 and K2026+.
  // Explicit cohort in the current question ALWAYS overrides inherited follow-up cohortScope.
  const explicitRequestedCohort = detectRequestedCohort(rawNormalized);
  const requestedCohort = explicitRequestedCohort !== null
    ? explicitRequestedCohort
    : explicitScopeOverride ?? (followUpContext && followUpContext.cohortScope !== "ALL_ACTIVE" ? followUpContext.cohortScope : null);
  let cohortMatched: ReviewedDocumentPassage[];
  if (requestedCohort === "MULTI_COHORT") {
    const k21Rows = facetMatched.filter((row) => effectiveCohort(row) === "K2021_K2025");
    const k26Rows = facetMatched.filter((row) => effectiveCohort(row) === "K2026_PLUS");
    const allRows = facetMatched.filter((row) => effectiveCohort(row) === "ALL_ACTIVE");
    const everyUniversal = facetMatched.length > 0 && allRows.length === facetMatched.length;
    if (!everyUniversal && (k21Rows.length === 0 || k26Rows.length === 0)) return insufficient();
    cohortMatched = everyUniversal
      ? allRows
      : [k21Rows[0], k26Rows[0], ...allRows, ...k21Rows.slice(1), ...k26Rows.slice(1)];
  } else if (requestedCohort !== null) {
    cohortMatched = facetMatched.filter((row) => {
      const scope = effectiveCohort(row);
      return scope === "ALL_ACTIVE" || scope === requestedCohort;
    });
    if (cohortMatched.length === 0) return insufficient();
  } else {
    const allRows = facetMatched.filter((row) => effectiveCohort(row) === "ALL_ACTIVE");
    if (allRows.length > 0) {
      cohortMatched = allRows;
    } else {
      const k21 = facetMatched.filter((row) => effectiveCohort(row) === "K2021_K2025");
      const k26 = facetMatched.filter((row) => effectiveCohort(row) === "K2026_PLUS");
      if (k21.length > 0 && k26.length > 0) {
        const k21Excerpts = new Set(k21.map((r) => r.excerpt));
        if (k26.some((r) => !k21Excerpts.has(r.excerpt))) return insufficient();
      }
      cohortMatched = facetMatched;
    }
  }

  if (intent === "CONTACT_HOURS") {
    cohortMatched = cohortMatched.filter((row) => matchesCreditIntent(intent, row, normalized));
    if (cohortMatched.length === 0) return insufficient();
  }

  if (hasOverlappingRevisionConflict(cohortMatched)) return insufficient();

  // Apply relative rank drop-off cutoff per cohort only AFTER Facet Guard and Cohort Guard
  // have inspected all eligible candidates for facet coverage and cross-cohort conflicts.
  const rankedPool = (() => {
    if (!documents.query) return cohortMatched;
    const topByCohort = new Map<CohortScope, number>();
    for (const row of cohortMatched) {
      if (typeof row.rankScore === "number" && row.rankScore > 0) {
        const scope = effectiveCohort(row);
        const prev = topByCohort.get(scope);
        if (prev === undefined || row.rankScore > prev) topByCohort.set(scope, row.rankScore);
      }
    }
    return cohortMatched.filter((row) => {
      const top = topByCohort.get(effectiveCohort(row));
      return top === undefined || typeof row.rankScore !== "number" || row.rankScore >= top * RELATIVE_RANK_CUTOFF;
    });
  })();

  // For generic ranked regulations, require clause-level overlap before
  // choosing the primary evidence. Keep companion extracts from the same
  // source and reviewed clause family, not unrelated high-ranked paragraphs.
  const genericEvidenceGate = documents.query && !isCertificate && !relation &&
    intent === "OTHER" && !examWeightQuery && !asksRetake && !asksImprove && !ACADEMIC_GRADE_PLUS.test(normalized);
  const evidenceQuestion = usedAnchorFallback && followUpContext ? `${followUpContext.anchorQuery} ${question}` : normalized;
  const supportedAnchors = genericEvidenceGate && rankedPool.some(row=>typeof row.rankScore==="number")
    ? rankedPool.filter(row=>matchesClauseEvidence(evidenceQuestion,row))
    : rankedPool;
  const clauseFamily = (row:ReviewedDocumentPassage) => row.id.replace(/-[a-z]$/,"");
  const supportedPool = genericEvidenceGate && rankedPool.some(row=>typeof row.rankScore==="number") ? [...new Map(supportedAnchors.flatMap(anchor=>[anchor,...rankedPool.filter(row=>
    anchor.url===row.url && effectiveCohort(anchor)===effectiveCohort(row) &&
      clauseFamily(anchor)===clauseFamily(row))]).map(row=>[row.id,row])).values()] : rankedPool;
  if (!supportedPool.length) return insufficient();
  if(discoveredAcademic && !supportedPool.some(row=>matchesClauseEvidence(normalized,row)))return insufficient();
  const selected: ReviewedDocumentPassage[] = [];
  const seenIds = new Set<string>();
  const poolById = new Map(rankedPool.map((row) => [row.id, row]));
  for (const row of supportedPool) {
    if (/^\p{Ll}/u.test(row.excerpt)) {
      const lead = poolById.get(row.id.replace(/-[a-z]$/, ""));
      if (lead && !seenIds.has(lead.id)) {
        seenIds.add(lead.id);
        selected.push(lead);
        if (selected.length >= MAX_DOCUMENT_CITATIONS) break;
      }
    }
    if (!seenIds.has(row.id)) {
      seenIds.add(row.id);
      selected.push(row);
      if (selected.length >= MAX_DOCUMENT_CITATIONS) break;
    }
  }
  const primary = selected[0];
  if (!primary) return unavailable();
  if(intent==="CONTACT_HOURS"&&!CREDIT_CONTACT_UNITS.filter(([query])=>query.test(normalized))
    .every(([,pattern])=>selected.some(row=>pattern.test(normalize(row.excerpt)))))return insufficient();

  // SQL scans the complete visible reviewed corpus, not just the five
  // ranked results. A revoked source or unresolved revision fails closed.
  if (documents.checkRevisionConflict) {
    try {
      if (await documents.checkRevisionConflict(selected.map((row) => row.id), signal)) return insufficient();
    } catch {
      return unavailable(true);
    }
  }

  const primaryCitation = projectCitation(primary);
  const degraded = documents.select
    ? !await acceptedSelection(documents.select, { citationId: primaryCitation.id, excerpt: primaryCitation.excerpt }, signal)
    : false;
  const verifyNow = now();
  if (!selected.every((row) => isCurrentApprovedPassage(row, verifyNow))) return unavailable(degraded);
  const projectedCitations = selected.map(projectCitation);
  if (!projectedCitations.every((c) => isPublicText(c.title, 160) && isPublicText(c.section, 80) && isPublicText(c.version, 40))) {
    return unavailable(degraded);
  }

  // Publish the approved extracts verbatim. Selector output is never displayed.
  return {
    status: "EXACT_MATCH",
    messageCode: "REGULATION_SOURCE_MATCH",
    citations: projectedCitations,
    degraded,
    contextSeed: {
      procedure: primary.procedure,
      cohortScope: effectiveCohort(primary),
      usedAnchorFallback,
    },
  };
}

export async function answerRegulationQuestion(
  question: string,
  documents: DocumentAnswers,
  now: () => number,
  signal: AbortSignal,
  followUpContext?: RegulationFollowUpContext,
  discoveredAcademic=false,
  confirmedTuitionCohort?:number,
): Promise<DocumentAnswer> {
  const transferredScope=tuitionEligibilityScope(question,confirmedTuitionCohort);
  if(followUpContext){
    const procedureEdit=refineProcedureTurn(followUpContext.anchorQuery,question);
    if(procedureEdit){
      const refined=await answerSingleRegulationQuestion(procedureEdit,documents,now,signal,followUpContext);
      return refined.contextSeed?{...refined,contextSeed:{...refined.contextSeed,effectiveQuestion:procedureEdit,usedAnchorFallback:false}}:refined;
    }
    if(procedureFamily(followUpContext.anchorQuery)&&!isRegulationQuestion(question)&&
      !/^(?:(?:con|the|vay|minh|em|toi)\s+)*(?:k\s*(?:20)?\d{2}|khoa\s+(?:tuyen sinh\s+)?(?:nam\s+)?(?:20)?\d{2})(?:\s+(?:thi sao|sao|nhe|nha|a|vay|roi))?$/.test(normalize(question)))return insufficient();
    const refinement=refineRegulationTurn(followUpContext.anchorQuery,question);
    if(refinement?.ambiguous)return insufficient();
    if(refinement){
      const refined=await answerSingleRegulationQuestion(refinement.question,documents,now,signal,followUpContext);
      return refined.contextSeed?{...refined,contextSeed:{...refined.contextSeed,
        effectiveQuestion:refinement.question,usedAnchorFallback:false}}:refined;
    }
  }
  if (documents.query) {
    const clauses = splitRegulationClauses(question);
    const whole=canonicalizeAcademicConcepts(normalize(question));
    const sharedScope=detectRequestedCohort(whole);
    const distinctTrainingLimit=/\bthoi gian dao tao toi da\b/.test(whole)&&!/\btinh vao thoi gian (?:dao tao|hoc tap)\b/.test(whole);
    const linkedLeave=isAcademicLeaveQuery(whole)&&!distinctTrainingLimit&&
      !/\b(?:hoc phi|hoc bong|tot nghiep|phuc khao|thi lai|hoc lai mon|rot mon|diem f)\b/.test(whole);
    // A leave question can ask multiple compatible conditions of one policy.
    // Splitting off "hết hạn thì sao" loses the subject and cohort; resolve
    // the whole unit. Independent topics still use separate clauses.
    if((linkedLeave||parseProcedureIntent(whole)?.family==="CERTIFICATE")&&clauses.length>=2)return answerSingleRegulationQuestion(question,documents,now,signal,followUpContext);
    if (clauses.length >= 2) {
      const scope=sharedScope==="K2021_K2025"||sharedScope==="K2026_PLUS"?sharedScope:undefined;
      const subAnswers = await Promise.all(
        clauses.map((clause) => answerSingleRegulationQuestion(clause, documents, now, signal,undefined,
          scope??(academicRelation(clause)==="TUITION_REGISTRATION"?transferredScope:undefined))),
      );
      if (subAnswers.some((ans) => ans.status === "SOURCE_UNAVAILABLE" && ans.degraded)) {
        return unavailable(true);
      }
      if (subAnswers.every((ans) => ans.status === "EXACT_MATCH" && ans.citations.length > 0)) {
        const allCitations = subAnswers.flatMap((ans) => ans.citations);
        if (allCitations.some(isRegulation2026Citation) &&
          new Set(allCitations.map((c) => c.id)).size > MAX_DOCUMENT_CITATIONS) return insufficient();
        const citations: DocumentCitation[] = [];
        const seen = new Set<string>();
        const maxDepth = Math.max(...subAnswers.map((ans) => ans.citations.length));
        for (let depth = 0; depth < maxDepth && citations.length < MAX_DOCUMENT_CITATIONS; depth++) {
          for (const ans of subAnswers) {
            const citation = ans.citations[depth];
            if (citation && !seen.has(citation.id)) {
              seen.add(citation.id);
              citations.push(citation);
              if (citations.length >= MAX_DOCUMENT_CITATIONS) break;
            }
          }
        }
        return {
          status: "EXACT_MATCH",
          messageCode: "REGULATION_SOURCE_MATCH",
          citations,
          degraded: subAnswers.some((ans) => ans.degraded),
          ...(subAnswers.some(ans=>ans.sourceUnit===true)?{sourceUnit:true}:{}),
          ...(subAnswers[0]?.contextSeed ? { contextSeed: subAnswers[0].contextSeed } : {}),
        };
      }
      if (subAnswers.every((ans) => ans.status === "SOURCE_UNAVAILABLE")) {
        return unavailable(false);
      }
      return insufficient();
    }
  }
  return answerSingleRegulationQuestion(question, documents, now, signal, followUpContext,transferredScope,discoveredAcademic);
}

export const answerStudentCertificateQuestion = answerRegulationQuestion;
