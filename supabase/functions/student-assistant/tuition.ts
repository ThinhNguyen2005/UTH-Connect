import type { DocumentCitation } from "./documents.ts";

type Program = "STANDARD" | "ADVANCED" | "ENGLISH";
type ModuleLanguage = "NOT_APPLICABLE" | "VI" | "EN";
type Locale = "vi" | "en";

export interface TuitionLookupKey {
  academicYearStart: number;
  cohort: number;
  program: Program;
  moduleLanguage: ModuleLanguage;
  level: "UNDERGRADUATE";
}

export type TuitionLookup = (key: TuitionLookupKey, signal: AbortSignal) => Promise<unknown>;

type ParsedTuition =
  | { kind: "LOOKUP"; key: TuitionLookupKey; credits: number }
  | { kind: "CLARIFY" | "UNSUPPORTED"; followUp: string };

interface TuitionAnswer {
  status: "EXACT_MATCH" | "INSUFFICIENT_EVIDENCE" | "SOURCE_UNAVAILABLE";
  messageCode: "REGULATION_SOURCE_MATCH" | "REGULATION_INSUFFICIENT_EVIDENCE" | "REGULATION_SOURCE_UNAVAILABLE";
  citations: DocumentCitation[];
  degraded: boolean;
  aiSummary?: string;
  followUps?: string[];
}

const PROGRAMS: ReadonlyArray<readonly [Program, RegExp, string, string]> = [
  ["STANDARD", /\b(?:dai tra|he chuan|chuong trinh chuan|standard(?: program)?|dai hoc chuan)\b/, "chuẩn/đại trà", "standard"],
  ["ADVANCED", /\b(?:tien tien|chat luong cao|clc|advanced(?: program)?|high quality)\b/, "tiên tiến/chất lượng cao", "advanced/high-quality"],
  ["ENGLISH", /\b(?:he tieng anh|chuong trinh (?:giang day )?(?:hoan toan (?:bang )?)?tieng anh|giang day hoan toan (?:bang )?tieng anh|toan phan tieng anh|english[- ]medium(?: program)?)\b/, "giảng dạy hoàn toàn bằng tiếng Anh", "English-medium"],
];
const MODULES: ReadonlyArray<readonly ["VI" | "EN", RegExp]> = [
  ["VI", /\b(?:hoc phan|mon|module|course)\s+(?:(?:giang )?day\s+)?(?:bang\s+)?(?:tieng viet|vietnamese)\b|\b(?:giang day|day) bang tieng viet\b|\bvietnamese[- ](?:taught )?(?:module|course)\b/],
  ["EN", /\b(?:hoc phan|mon|module|course)\s+(?:(?:giang )?day\s+)?(?:bang\s+)?(?:tieng anh|english)\b|\b(?:giang day|day) bang tieng anh\b|\benglish[- ](?:taught )?(?:module|course)\b/],
];
const CREDIT = /\b(?:tin chi|credits?|tc)\b/;
const TUITION_TOPIC = /\b(?:hoc phi|tuition)\b/;
const EXPLICIT_PRICE = /\b(?:don gia|(?<!danh )(?<!tham )gia|bao nhieu tien|bao nhieu dong|muc thu|ton bao nhieu|mat bao nhieu|cost|price|how much)\b/;
const TUITION_WITH_CREDIT = /\b(?:hoc phi|tuition)(?:\s+(?:moi|per|cho|for))?\s+(?:(?:\d+|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|one)\s+)?(?:tin chi|credits?|tc)\b/;
const AMOUNT_QUESTION = /\b(?:bao nhieu|bao nhiu|how much|muc thu|(?<!danh )(?<!tham )gia)\b/;
const OTHER_FEE_FACET = /\b(?:hoc bong|mien giam|mien hoc phi|giam hoc phi|duoc giam|co giam|duoc mien|chiet khau|uu dai|phu thu|bao gom|bao hiem|le phi|tro cap|no hoc phi|hoc phi ca nhan|con no|cong no|da dong|chua dong|han (?:dong|nop)|thoi han|tra gop|dong o dau|cach dong|thanh toan|refund|scholarship|waiver|balance|deadline)\b/;
const UNSUPPORTED_SCOPE = /\b(?:thac si|tien si|sau dai hoc|nghien cuu sinh|vua lam vua hoc|tai chuc|tu xa|lien thong|van bang 2|master(?:s)?|doctor(?:al|ate)|phd|part.time|hoc lai|hoc cai thien|hoc he|(?:hoc ky|hk|ky|dot|khoa|lop)\s*(?:he|phu)|thi lai|retake|summer|hoc phi ca nam|hoc phi toan khoa|whole program|tong hoc phi nam|tong hoc phi hoc ky)\b/;
// The verified table supplies base annual rates only. Any discount, exemption or
// percentage claim needs separate evidence; never substitute a base amount.
const DISCOUNT_OR_EXEMPTION = /\b(?:giam|mien|chiet khau|uu dai|discount|exemption|exempt|waiver|waived|phan tram|percent)\b|\d\s*%/;
const COMPOUND = /\b(?:so sanh|hoac|hay|va|and|or|versus|khong phai|khong thuoc|khong hoc|khong theo|ngoai|tru|except|rather than|khac nhau|tiet ly thuyet|tiet thuc hanh|bao nhieu tiet|bao nhieu gio|dang ky|canh bao hoc tap|xet tot nghiep|diem ren luyen|hoc bong)\b|[;]|\?.+\S/;
const UNSAFE_TEXT = /[<>\p{Cc}\p{Cf}]|https?:\/\/|www\.|[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}|(?<!\d)(?:\+?84|0)(?:[ .()-]*\d){8,10}(?!\d)/iu;

function fold(text: string): string {
  return text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/gi, "d")
    .toLowerCase().replace(/[–—]/g, "-").replace(/(\d)tc\b/g, "$1 tc").replace(/\s+/g, " ").trim();
}

export function isTuitionPriceQuestion(question: string): boolean {
  const text = fold(question);
  // Price of academic credits, not credit load, registration limits or contact hours.
  // A tuition-amount question without a credit unit still needs explicit clarification.
  if (CREDIT.test(text) && (EXPLICIT_PRICE.test(text) || TUITION_WITH_CREDIT.test(text)
    || TUITION_TOPIC.test(text) && (/(?:\bmoi|\bper)\s+(?:tin chi|credits?|tc)\b/.test(text)
      || creditCounts(text).length > 0 && AMOUNT_QUESTION.test(text)))) return true;
  if (OTHER_FEE_FACET.test(text) || DISCOUNT_OR_EXEMPTION.test(text) || !TUITION_TOPIC.test(text)) return false;
  return AMOUNT_QUESTION.test(text) || (!/\b(?:quy dinh|quy che|dang ky|canh bao|eligibility|regulation)\b/.test(text) && yearPairs(text).length > 0 && PROGRAMS.some(([, pattern]) => pattern.test(text)));

}

function uniqueNumbers(values: number[]): number[] { return [...new Set(values)]; }

function yearPairs(text: string): number[] {
  const values: number[] = [];
  for (const match of text.matchAll(/(?<![a-z0-9])((?:20)?\d{2})\s*[-/]\s*((?:20)?\d{2})(?!\d)/g)) {
    const start = Number(match[1]) < 100 ? 2000 + Number(match[1]) : Number(match[1]);
    const end = Number(match[2]) < 100 ? 2000 + Number(match[2]) : Number(match[2]);
    values.push(start >= 2000 && start < 2099 && end === start + 1 ? start : -1);
  }
  return uniqueNumbers(values);
}

function cohorts(text: string): number[] {
  return uniqueNumbers([...text.matchAll(/\b(?:k\s*|khoa\s+(?:tuyen sinh\s+)?)(20\d{2}|\d{2})\b/g)]
    .map((match) => Number(match[1]) < 100 ? 2000 + Number(match[1]) : Number(match[1])));
}

function creditCounts(text: string): number[] {
  const words: Record<string, number> = { mot: 1, hai: 2, ba: 3, bon: 4, nam: 5, sau: 6, bay: 7, tam: 8, chin: 9, muoi: 10, one: 1 };
  return [...text.matchAll(/\b(\d+|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|one)\s+(?:tin chi|credits?|tc)\b/g)]
    .map((match) => /^\d+$/.test(match[1]) ? Number(match[1]) : words[match[1]]);
}

// Recognize uncertain quantities only near the credit unit, rather than interpreting
// a year/cohort range elsewhere in the question as a requested credit count.
const QUANTITY_TOKEN = "(?:[0-9]+|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|one|two|three|four|five|six|seven|eight|nine|ten)";
const CREDIT_UNIT = "(?:tin chi|credits?|tc)";
const QUALIFIED_CREDITS = new RegExp(
  `\\b(?:tu|den|toi|tren|duoi|hon|it nhat|toi thieu|toi da|khong qua|khong hon|khong duoi|khoang|tam|gan|xap xi|uoc chung|about|around|approximately|roughly|over|under|at least|at most|more than|less than|up to|between|from|to)\\s+${QUANTITY_TOKEN}\\s+${CREDIT_UNIT}\\b`
  + `|\\b${QUANTITY_TOKEN}\\s*[-~]\\s*${QUANTITY_TOKEN}\\s+${CREDIT_UNIT}\\b`
  + `|[~≈<>]=?\\s*${QUANTITY_TOKEN}\\s*${CREDIT_UNIT}\\b`
  + `|\\b${QUANTITY_TOKEN}\\s*[+~]\\s*${CREDIT_UNIT}\\b`
  + `|\\b${QUANTITY_TOKEN}\\s+${CREDIT_UNIT}\\s+(?:tro len|tro xuong|so voi|or more|or less|and above|and below)\\b`,
);
function template(locale: Locale, year?: number, cohort?: number, program?: Program, language?: ModuleLanguage, credits = 1): string {
  const labels = PROGRAMS.find(([value]) => value === program);
  const pr = labels ? labels[locale === "vi" ? 2 : 3] : locale === "vi" ? "[hệ]" : "[program]";
  const yr = year ? `${year}-${year + 1}` : locale === "vi" ? "[năm học]" : "[academic year]";
  const co = cohort ? `K${cohort}` : "[K...]";
  const lang = program === "ENGLISH"
    ? (language === "VI" ? (locale === "vi" ? " môn tiếng Việt" : " Vietnamese module")
      : language === "EN" ? (locale === "vi" ? " môn tiếng Anh" : " English module")
      : (locale === "vi" ? " môn [ngôn ngữ]" : " [module language]"))
    : "";
  // Keep the existing client's editable suggestion length contract (90 characters).
  const compactProgram = program === "ENGLISH" ? (locale === "vi" ? "hệ tiếng Anh" : "English-medium")
    : program === "ADVANCED" ? "CLC" : pr;
  return locale === "vi"
    ? `Học phí ${credits} tín chỉ ${co} ${compactProgram}${lang} ${yr}?`
    : `Tuition ${credits} credits ${co} ${compactProgram}${lang} ${yr}?`;
}

export function parseTuitionQuestion(question: string, locale: Locale): ParsedTuition | null {
  if (!isTuitionPriceQuestion(question)) return null;
  const text = fold(question);
  const years = yearPairs(text);
  const cohortValues = cohorts(text);
  const programs = PROGRAMS.filter(([, pattern]) => pattern.test(text)).map(([program]) => program);
  // "giảng dạy hoàn toàn bằng tiếng Anh" denotes the program, not module language.
  const moduleText = text.replace(/\bgiang day hoan toan (?:bang )?tieng anh\b/g, "");
  const languages = MODULES.filter(([, pattern]) => pattern.test(moduleText)).map(([lang]) => lang);
  const counts = creditCounts(text);
  const year = years.length === 1 && years[0] > 0 ? years[0] : undefined;
  const cohort = cohortValues.length === 1 ? cohortValues[0] : undefined;
  const program = programs.length === 1 ? programs[0] : undefined;
  const language = languages.length === 1 ? languages[0] : undefined;
  const credits = counts.length === 1 ? counts[0] : 1;
  const followUp = template(locale, year, cohort, program, language, credits);
  const ambiguousQuantity = QUALIFIED_CREDITS.test(text) || /\b\d+\s*[.,/-]\s*\d+\s+(?:tin chi|credits?|tc)\b|(?<!\d)-\s*\d+\s+(?:tin chi|credits?|tc)\b/.test(text)
    || /\b(?:mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|lam|linh|le|tram|nghin|ngan)\s+(?:muoi|mot|hai|ba|bon|nam|lam|sau|bay|tam|chin|linh|le|tram|nghin|ngan)\s+(?:tin chi|tc)\b/.test(text)
    || /\b(?:two|three|four|five|six|seven|eight|nine|ten|twenty|hundred|several|many)\s+credits?\b/.test(text);
  const cohortRange = /\b(?:k\s*|khoa\s+(?:tuyen sinh\s+)?)(?:20)?\d{2}\s*[-/]\s*(?:k\s*)?(?:20)?\d{2}\b/.test(text);
  if (ambiguousQuantity || cohortRange || OTHER_FEE_FACET.test(text) || DISCOUNT_OR_EXEMPTION.test(text) || UNSUPPORTED_SCOPE.test(text) || COMPOUND.test(text) || years.length > 1 || years.includes(-1) ||
    cohortValues.length > 1 || programs.length > 1 || languages.length > 1 || counts.length > 1 ||
    credits < 1 || credits > 100 || cohort !== undefined && year !== undefined && cohort > year ||
    program !== "ENGLISH" && language !== undefined) {
    return { kind: "UNSUPPORTED", followUp: template(locale) };
  }
  const unspecifiedTotal = /\b(?:tong|total)\b/.test(text) && counts.length === 0;
  if (unspecifiedTotal || !CREDIT.test(text) || year === undefined || cohort === undefined || program === undefined ||
    program === "ENGLISH" && language === undefined) {
    return { kind: "CLARIFY", followUp };
  }
  return {
    kind: "LOOKUP",
    key: { academicYearStart: year, cohort, program, moduleLanguage: program === "ENGLISH" ? language! : "NOT_APPLICABLE", level: "UNDERGRADUATE" },
    credits,
  };
}

function safeText(value: unknown, limit: number): value is string {
  return typeof value === "string" && value.trim().length > 0 && value.length <= limit && !UNSAFE_TEXT.test(value);
}

function canonicalSource(value: unknown): value is string {
  if (typeof value !== "string") return false;
  try {
    const url = new URL(value);
    return url.origin === "https://daotao.ut.edu.vn" && !url.username && !url.password &&
      !url.search && !url.hash && url.pathname !== "/" && url.href === value;
  } catch { return false; }
}

function validDate(value: unknown): value is string {
  if (typeof value !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const timestamp = Date.parse(value);
  return Number.isFinite(timestamp) && new Date(timestamp).toISOString().slice(0, 10) === value;
}

function validCohort(row: Record<string, unknown>, cohort: number): boolean {
  return (row.cohort_min === null || Number.isSafeInteger(row.cohort_min) && Number(row.cohort_min) <= cohort)
    && (row.cohort_max === null || Number.isSafeInteger(row.cohort_max) && Number(row.cohort_max) >= cohort)
    && (row.cohort_min !== null || row.cohort_max !== null);
}

function matchedRow(rows: unknown, key: TuitionLookupKey, timestamp: number): Record<string, unknown> | null {
  if (!Array.isArray(rows) || rows.length !== 1 || !rows[0] || typeof rows[0] !== "object" || Array.isArray(rows[0])) return null;
  const row = rows[0] as Record<string, unknown>;
  if (row.academic_year_start !== key.academicYearStart || row.program !== key.program ||
    row.module_language !== key.moduleLanguage || row.level !== key.level || !validCohort(row, key.cohort) ||
    !Number.isSafeInteger(row.amount_vnd) || Number(row.amount_vnd) < 1 || Number(row.amount_vnd) > 100_000_000 ||
    typeof row.rate_id !== "string" || !/^[a-z0-9-]{1,80}$/.test(row.rate_id) ||
    !safeText(row.title, 160) || !safeText(row.section, 64) || !safeText(row.revision, 40) || !canonicalSource(row.source_url) ||
    !Number.isSafeInteger(row.source_page) || Number(row.source_page) < 1 || Number(row.source_page) > 10000 ||
    typeof row.source_sha256 !== "string" || !/^[a-f0-9]{64}$/.test(row.source_sha256) ||
    !validDate(row.source_date) || Date.parse(row.source_date) > timestamp ||
    typeof row.verified_at !== "string" || !Number.isFinite(Date.parse(row.verified_at)) || Date.parse(row.verified_at) > timestamp ||
    Date.parse(row.verified_at) < Date.parse(row.source_date)) return null;
  return row;
}

function insufficient(followUps?: string[]): TuitionAnswer {
  return { status: "INSUFFICIENT_EVIDENCE", messageCode: "REGULATION_INSUFFICIENT_EVIDENCE", citations: [], degraded: false, ...(followUps?.length ? { followUps } : {}) };
}

export async function answerTuitionQuestion(
  question: string,
  locale: Locale,
  lookup: TuitionLookup,
  signal: AbortSignal,
  timestamp: number,
  singleTopic = true,
): Promise<TuitionAnswer | null> {
  const parsed = parseTuitionQuestion(question, locale);
  if (!parsed) return null;
  if (!singleTopic || parsed.kind !== "LOOKUP") return insufficient([parsed.kind === "LOOKUP" ? template(locale) : parsed.followUp]);
  let result: unknown;
  try { result = await lookup(parsed.key, signal); }
  catch { return { status: "SOURCE_UNAVAILABLE", messageCode: "REGULATION_SOURCE_UNAVAILABLE", citations: [], degraded: true }; }
  const row = matchedRow(result, parsed.key, timestamp);
  if (!row) return insufficient();
  const { key, credits } = parsed;
  const amount = Number(row.amount_vnd);
  const format = (value: number) => new Intl.NumberFormat(locale === "vi" ? "vi-VN" : "en-US").format(value);
  const labels = PROGRAMS.find(([value]) => value === key.program)!;
  const year = `${key.academicYearStart}–${key.academicYearStart + 1}`;
  const scope = locale === "vi" ? `K${key.cohort}, chương trình ${labels[2]}`
    : `K${key.cohort}, ${labels[3]} program`;
  const module = key.moduleLanguage === "NOT_APPLICABLE" ? "" : locale === "vi"
    ? `, học phần ${key.moduleLanguage === "VI" ? "tiếng Việt" : "tiếng Anh"}`
    : `, ${key.moduleLanguage === "VI" ? "Vietnamese" : "English"}-taught module`;
  const unit = locale === "vi" ? `${format(amount)} đồng/tín chỉ` : `${format(amount)} VND per credit`;
  const excerpt = locale === "vi" ? `${scope}${module}, năm học ${year}: ${unit}.`
    : `${scope}${module}, academic year ${year}: ${unit}.`;
  const summary = locale === "vi"
    ? `Với ${scope}${module}, năm học ${year}, mức học phí là ${unit}.${credits > 1 ? ` ${credits} tín chỉ tương ứng ${format(amount * credits)} đồng (chưa gồm khoản thu khác).` : ""}`
    : `For ${scope}${module}, academic year ${year}, tuition is ${unit}.${credits > 1 ? ` ${credits} credits cost ${format(amount * credits)} VND, excluding other charges.` : ""}`;
  return {
    status: "EXACT_MATCH", messageCode: "REGULATION_SOURCE_MATCH", degraded: false, aiSummary: summary,
    citations: [{ id: String(row.rate_id), title: String(row.title), url: String(row.source_url), section: `${String(row.section)} · ${locale === "vi" ? "tr." : "p."} ${String(row.source_page)}`,
      excerpt, verifiedAt: String(row.verified_at), version: String(row.revision), effectiveFrom: String(row.source_date) }],
  };
}
