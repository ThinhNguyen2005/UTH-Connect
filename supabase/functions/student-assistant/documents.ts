import { academicRelation, canonicalTuitionRegistrationQuery, tuitionPaymentFollowUp, canonicalizeAcademicConcepts } from "./academic-intent.ts";
import { hasConflictingRegulation2026Questions, selectReviewedRegulation2026Group, isRegulation2026Citation, matchesRegulation2026Excerpt, REGULATION_2026_SHA256, selectRegulation2026, summarizeRegulation2026 } from "./regulation-2026.ts";

const QA_HOSTS = new Set(["daotao.ut.edu.vn"]);
const MAX_REVIEW_AGE_MS = 90 * 24 * 60 * 60 * 1000;
const SELECTOR_TIMEOUT_MS = 750;
const MAX_DOCUMENT_CITATIONS = 3;

const STUDENT_CERTIFICATE = /\b(?:giay (?:xac|chung) nhan (?:sinh vien|sv)(?!\s*5\s*tot)|gxnsv|giay to sinh vien|giay chua (?:co|duoc cap nhat)(?:\s+tren cong)?|(?:phi\s+)?(?:xin|cap|nhan|giao)\s+giay\s+xac\s+nhan|cam ket\s+cap\s+giay(?:\s+xac nhan|\s+to)?\s+trong\s+\d+\s*(?:phut|gio|tieng|ngay)|student status certificate|proof of enrollment)\b/;
const CERTIFICATE_REGISTRATION_INTENT = /\b(?:dang ky|xin|nhan|lam|cap|thu tuc|huong dan|cach|o dau|nhu the nao|the nao|lam sao|cong nao|online|truc tuyen|hoi ai|lien he|lien lac|ho tro|chua co tren cong|chua duoc cap nhat|where|how|get|request|apply|obtain|register|portal)\b/;
const UNSUPPORTED_CERTIFICATE_DETAILS = /\b(?:bao nhieu tien|mat phi|le phi|chi phi|hoc phi|gia bao nhieu|mien phi|bao lau|may ngay|(?:trong|cam ket(?:\s+\w+){0,3})\s+\d+\s*(?:phut|gio|tieng|ngay|tuan)|may\s*(?:phut|gio|tieng|tuan)|lay\s*(?:lien|ngay)|trong\s+ngay|khi nao co|thoi han|may ban|so luong|vay von|tam hoan|nghia vu quan su|fee|cost|price|free|how much|how long|how many|days|minutes?|hours?|loan|military)\b/;

const ACADEMIC_REGULATION = /\b(?:quy che|quy dinh|hoc phi|hoc bong|regulation|tuition|scholarship|tin chi|tiet ly thuyet|gio tu hoc|ma hoc phan|ma so rieng|ma so hoc phan|chuong trinh dao tao|ctdt|tien quyet|hoc truoc|song hanh|dang ky hoc phan|dkhp|canh bao hoc tap|hoc lai|hoc cai thien|rot mon|qua mon|diem hoc phan|diem tong ket|thang diem|diem chu|xep loai dat|diem trung binh chung|dtbctl|thi ket thuc hoc phan|trong so diem|khoa luan|kltn|do an tot nghiep|datn|bao ve do an|bao ve khoa luan|danh gia truc tuyen|thi truc tuyen|thi online|hoc phan bat buoc|hoc phan tu chon|hoc phan cot loi|khoi luong hoc tap|a2(?:\s*2)?|tieng anh tong quat|chuan(?: trinh do)? tieng anh|hoc phan chuyen (?:nganh|mon)|dang ky chuyen (?:nganh|mon)|xet(?:\s+cong nhan)? tot nghiep|cong nhan tot nghiep|xep loai tot nghiep|bao luu|nghi hoc tam thoi|thoi hoc|diem ren luyen|ket qua ren luyen|drl|giao duc the chat|gdtc|hoc ky doanh nghiep|hkdn|thong tu 56|quyet dinh 750|qd 750|quyet dinh 382|qd 382)\b/;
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
    marker: /\b(?:k2026\+|từ\s+khóa\s+k?2026|tu\s+khoa\s+k?2026)\b/i,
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
  contextSeed?: {
    procedure: DocumentProcedureOrTopic;
    cohortScope: CohortScope;
    usedAnchorFallback?: boolean;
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
      const units: readonly [RegExp, RegExp][] = [
        [/\bly thuyet\b/, /\b\d+ tiet(?: hoc)? ly thuyet\b/],
        [/\b(?:thuc hanh|thi nghiem)\b/, /\b\d+ tiet(?: hoc)? (?:thuc hanh|thi nghiem)\b/],
        [/\btu hoc\b/, /\b\d+ gio tu hoc\b/],
        [/\bthuc tap\b/, /\b\d+ gio thuc tap\b/],
      ];
      const requested = units.filter(([query]) => query.test(question));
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

export function groundedRegulationFallback(
  question: string,
  citations: readonly DocumentCitation[],
  locale: "vi" | "en",
): string {
  if (citations.length && citations.every(isRegulation2026Citation)) {
    return summarizeRegulation2026(citations, locale);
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
    if (quoted.length <= 360) return quoted;
  }
  return locale === "vi"
    ? "Mình tìm được các trích dẫn đã xác minh bên dưới. Bạn xem đầy đủ điều kiện và phạm vi áp dụng trong từng nguồn nhé."
    : "I found the verified references below. Please check each source for its full conditions and applicable scope.";
}

export function isStudentCertificateQuestion(question: string): boolean {
  return STUDENT_CERTIFICATE.test(normalize(question));
}

export function isRegulationQuestion(question: string): boolean {
  const norm = canonicalizeAcademicConcepts(normalize(question));
  return STUDENT_CERTIFICATE.test(norm) || ACADEMIC_REGULATION.test(norm) || ACADEMIC_GRADE_PLUS.test(norm)
    || academicRelation(question) !== null || selectRegulation2026(norm) !== null;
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

// Candidate discovery for an unresolved academic question. This is lexical
// evidence discovery, not a claim or confidence score. The normal answer
// path still enforces relation, facets, cohort and revision checks.
export async function probeAcademicCandidateCount(
  question:string, documents:DocumentAnswers, timestamp:number, signal:AbortSignal
):Promise<number|null> {
  if (!documents.query) return null;
  const canonical = canonicalizeAcademicConcepts(normalize(question));
  const scope = detectRequestedCohort(canonical);
  const facets = detectRequestedStrictFacets(canonical);
  try {
    const rows=await documents.query(canonical,signal,false,{scope:scope === "MULTI_COHORT" ? null : scope,facets});
    return Math.min(5, rows.filter(row => isCurrentApprovedPassage(row,timestamp)
      && (scope === null || scope === "MULTI_COHORT" || effectiveCohort(row) === "ALL_ACTIVE" || effectiveCohort(row) === scope)
      && facets.every(f => effectiveFacets(row).includes(f))).length);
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
function matchesClauseEvidence(question:string,row:ReviewedDocumentPassage):boolean {
  const terms=claimTerms(question);
  if(terms.length<2)return false;
  const actual=new Set(claimTerms(row.section+" "+row.excerpt));
  const overlap=terms.filter(t=>actual.has(t)).length;
  return overlap>=Math.max(2,Math.ceil(terms.length/2));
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
      contextSeed: { procedure: "ACADEMIC_REGULATION_PHASE2", cohortScope: policy.scope, usedAnchorFallback },
    };
  } catch {
    return unavailable(true);
  }
}

async function answerSingleRegulationQuestion(
  question: string,
  documents: DocumentAnswers,
  now: () => number,
  signal: AbortSignal,
  followUpContext?: RegulationFollowUpContext,
): Promise<DocumentAnswer> {
  const rawNormalized = normalize(question);
  const normalized = canonicalizeAcademicConcepts(rawNormalized);
  const examWeightQuery = /\b(?:diem thi ket thuc hoc phan|diem ket thuc hoc phan|thi ket thuc hoc phan)\b/.test(normalized)
    && /\b(?:phan tram|trong so|ty trong|chiem)\b/.test(normalized)
    && !/\b(?:truc tuyen|online|bao ve do an|bao ve khoa luan)\b/.test(normalized);
  const rewrittenQuery = examWeightQuery ? "diem qua trinh trong so diem ket thuc hoc phan ty trong"
    : normalized !== rawNormalized ? normalized : question;
  const explicitCert = STUDENT_CERTIFICATE.test(normalized);
  const cohortOnly = Boolean(followUpContext && /^(?:(?:con|the|vay|neu|minh|em|toi)\s+)*(?:k\s*(?:20)?\d{2}|khoa\s+(?:tuyen sinh\s+)?(?:nam\s+)?(?:20)?\d{2})(?:\s+(?:thi sao|sao|nhe|nha|a|vay|roi))?$/.test(normalized));
  const inheritedPayment = followUpContext && academicRelation(followUpContext.anchorQuery) === "TUITION_REGISTRATION"
    ? tuitionPaymentFollowUp(question) : null;
  const relation = academicRelation(question) ?? ((cohortOnly || inheritedPayment) && followUpContext ? academicRelation(followUpContext.anchorQuery) : null);
  const explicitAcademic = relation !== null || ACADEMIC_REGULATION.test(normalized) || ACADEMIC_GRADE_PLUS.test(normalized)
    || selectRegulation2026(normalized) !== null;
  const inheritedCert = !explicitCert && !explicitAcademic
    && followUpContext?.procedure === "STUDENT_CERTIFICATE_REGISTRATION";
  const isCertificate = explicitCert || inheritedCert;
  if (!isCertificate && !explicitAcademic && !followUpContext) {
    return insufficient();
  }
  if (isCertificate && !documents.query && !followUpContext
    && (UNSUPPORTED_CERTIFICATE_DETAILS.test(normalized) || !CERTIFICATE_REGISTRATION_INTENT.test(normalized))) {
    return insufficient();
  }

  // Explicit scope overrides inherited scope; the new policy route does not
  // infer eligibility under Article 27 solely from a year.
  const explicitPolicyCohort = detectRequestedCohort(normalized);
  const policyCohort = explicitPolicyCohort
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
    const newLock = newer.citations.find(c => c.id === "uth-reg26-tuition-lock");
    if (older.status !== "EXACT_MATCH" || newer.status !== "EXACT_MATCH" || !oldLock || !newLock) return insufficient();
    // A deadline/reopening request requires its exact scope, not only a common
    // prohibition. No generic unlock timing is claimed.
    if (/\b(?:bao lau|khi nao|may ngay|mo khoa|mo lai|sau khi dong|dong roi|nop roi|(?:dong|nop) hoc phi roi|da (?:dong|nop) hoc phi)\b/.test(normalized)) return insufficient();
    return { status: "EXACT_MATCH", messageCode: "REGULATION_SOURCE_MATCH", citations: [oldLock, newLock], degraded: older.degraded || newer.degraded, contextSeed: { procedure: "ACADEMIC_REGULATION_PHASE2", cohortScope: "ALL_ACTIVE", usedAnchorFallback: Boolean(inheritedPayment) } };
  }
  if (relation && policyCohort === "MULTI_COHORT") return insufficient();
  const cohortOnlyFollowUp = Boolean(followUpContext && explicitPolicyCohort !== null
    && /^(?:(?:con|the|vay|neu|minh|em|toi)\s+)*(?:k\s*(?:20)?\d{2}|khoa\s+(?:tuyen sinh\s+)?(?:nam\s+)?(?:20)?\d{2})(?:\s+(?:thi sao|sao|nhe|nha|a|vay|roi))?$/.test(normalized));
  const directPolicy = !isCertificate ? selectRegulation2026(normalized) : null;
  // A verified prior regulation question can supply the topic, but only a
  // cohort-only continuation may reuse it; an independently worded request
  // must select a policy from its current text, never inherit stale conditions.
  const anchorPolicy = !directPolicy && !isCertificate && (cohortOnlyFollowUp || inheritedPayment) && followUpContext
    ? selectRegulation2026(canonicalizeAcademicConcepts(normalize(followUpContext.anchorQuery))) : null;
  const policy = directPolicy ?? anchorPolicy;
  if (!isCertificate && documents.lookup2026 && policyCohort !== "K2021_K2025"
    && hasConflictingRegulation2026Questions(normalized)) return insufficient();
  if (policy && documents.lookup2026 &&
    (policy.scope === "ALL_ACTIVE" || policyCohort !== "K2021_K2025")) {
    return answerVerifiedPolicyGroup(policy, policyCohort, documents, now, signal, Boolean(anchorPolicy));
  }

  let candidates: ReviewedDocumentPassage[];
  let usedAnchorFallback = false;
  try {
    const timestamp = now();
    const canonicalRelationQuery = relation && (policyCohort === "K2021_K2025" || policyCohort === "K2026_PLUS") ? canonicalTuitionRegistrationQuery(policyCohort) : undefined;
    const combinedQuery = followUpContext ? `${followUpContext.anchorQuery} ${question}`.trim() : question;
    const combinedNormalized = followUpContext ? canonicalizeAcademicConcepts(normalize(combinedQuery)) : normalized;
    let loaded: readonly ReviewedDocumentPassage[] = [];
    const constraints: DocumentSearchConstraints = {
      scope: policyCohort === "MULTI_COHORT" ? null : policyCohort,
      // A linked policy group can legitimately span different facets. Strict
      // facets are enforced again at answer time; keep its companion clauses.
      facets: relation ? [] : detectRequestedStrictFacets(normalized, isCertificate),
    };
    if (documents.query) {
      // A cohort-only continuation modifies applicability, not document topic.
      // Searching the bare cohort first could rank unrelated regulation rows.
      if ((cohortOnlyFollowUp || inheritedPayment) && followUpContext) {
        loaded = await documents.query(canonicalRelationQuery ?? combinedQuery, signal, undefined, constraints);
        usedAnchorFallback = loaded.length > 0;
      } else {
        loaded = await documents.query(canonicalRelationQuery ?? rewrittenQuery, signal, undefined, constraints);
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
    if (usedAnchorFallback && loaded.length > 0 && !inheritedPayment) {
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
    const domainScoped = loaded.filter((row) =>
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
  // A ranked hit in the current regulation is discovery, not authority.
  // Expand only an independently relevant, version-bound reviewed unit.
  // Never publish a partial 2026 clause or silently substitute a legacy rule.
  const currentCandidates = candidates.filter(row => isRegulation2026Citation(row));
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
  const explicitRequestedCohort = detectRequestedCohort(normalized);
  const requestedCohort = explicitRequestedCohort !== null
    ? explicitRequestedCohort
    : (followUpContext && followUpContext.cohortScope !== "ALL_ACTIVE" ? followUpContext.cohortScope : null);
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
): Promise<DocumentAnswer> {
  if (documents.query) {
    const clauses = splitRegulationClauses(question);
    if (clauses.length >= 2) {
      const subAnswers = await Promise.all(
        clauses.map((clause) => answerSingleRegulationQuestion(clause, documents, now, signal)),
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
          ...(subAnswers[0]?.contextSeed ? { contextSeed: subAnswers[0].contextSeed } : {}),
        };
      }
      if (subAnswers.every((ans) => ans.status === "SOURCE_UNAVAILABLE")) {
        return unavailable(false);
      }
      return insufficient();
    }
  }
  return answerSingleRegulationQuestion(question, documents, now, signal, followUpContext);
}

export const answerStudentCertificateQuestion = answerRegulationQuestion;
