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

export interface TuitionConversationState {
  academicYearStart?: number;
  ambiguousCalendarYear?: number;
  latest?: true;
  cohort?: number;
  program?: Program;
  moduleLanguage?: "VI" | "EN";
  credits?: number;
}
export type LatestTuitionLookup = (key: Omit<TuitionLookupKey, "academicYearStart">, signal: AbortSignal) => Promise<unknown>;
export function isTuitionConversationState(value: unknown): value is TuitionConversationState {
  if (!value || typeof value !== "object" || Array.isArray(value)) return false;
  const s = value as Record<string, unknown>;
  const integer = (v: unknown, min: number, max: number) => Number.isSafeInteger(v) && Number(v) >= min && Number(v) <= max;
  return Object.keys(s).every(k => ["academicYearStart", "ambiguousCalendarYear", "latest", "cohort", "program", "moduleLanguage", "credits"].includes(k))
    && (s.academicYearStart === undefined || integer(s.academicYearStart, 2000, 2098))
    && (s.ambiguousCalendarYear === undefined || integer(s.ambiguousCalendarYear, 2000, 2098) && s.academicYearStart === undefined && s.latest === undefined)
    && (s.latest === undefined || s.latest === true && s.academicYearStart === undefined)
    && (s.cohort === undefined || integer(s.cohort, 2000, 2099))
    && (s.program === undefined || ["STANDARD", "ADVANCED", "ENGLISH"].includes(String(s.program)))
    && (s.moduleLanguage === undefined || ["VI", "EN"].includes(String(s.moduleLanguage)) && s.program === "ENGLISH")
    && (s.credits === undefined || integer(s.credits, 1, 100));
}
export type TuitionLookup = (key: TuitionLookupKey, signal: AbortSignal) => Promise<unknown>;

type ParsedTuition =
  | { kind: "LOOKUP"; key: TuitionLookupKey; credits: number; state: TuitionConversationState }
  | { kind: "LATEST"; key: Omit<TuitionLookupKey, "academicYearStart">; credits: number; state: TuitionConversationState }
  | { kind: "CLARIFY"; followUp: string; state: TuitionConversationState }
  | { kind: "UNSUPPORTED"; followUp: string };

interface TuitionAnswer {
  status: "EXACT_MATCH" | "INSUFFICIENT_EVIDENCE" | "SOURCE_UNAVAILABLE";
  messageCode: "REGULATION_SOURCE_MATCH" | "REGULATION_INSUFFICIENT_EVIDENCE" | "REGULATION_SOURCE_UNAVAILABLE";
  citations: DocumentCitation[];
  degraded: boolean;
  aiSummary?: string;
  followUps?: string[];
  contextState?: TuitionConversationState;
  clarificationText?: string;
}

const PROGRAMS: ReadonlyArray<readonly [Program, RegExp, string, string]> = [
  ["STANDARD", /\b(?:(?:(?:he|chuong trinh) )?dai tra|he chuan|he thuong|chuong trinh chuan|chuong trinh thuong|standard(?: program)?|dai hoc chuan)\b/, "chuẩn/đại trà", "standard"],
  ["ADVANCED", /\b(?:(?:(?:he|chuong trinh) )?(?:tien tien|chat luong cao|clc)|advanced(?: program)?|high quality)\b/, "tiên tiến/chất lượng cao", "advanced/high-quality"],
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
const UNSUPPORTED_SCOPE = /\b(?:thac si|tien si|sau dai hoc|nghien cuu sinh|vua lam vua hoc|tai chuc|tu xa|lien thong|van bang 2|master(?:s)?|doctor(?:al|ate)|phd|part.time|hoc lai|hoc cai thien|hoc he|(?:hoc ky|hk|ky|dot|khoa|lop)\s*(?:he|phu|3|ba)|thi lai|retake|summer|hoc phi ca nam|hoc phi toan khoa|whole program|tong hoc phi nam|tong hoc phi hoc ky)\b/;
// The verified table supplies base annual rates only. Any discount, exemption or
// percentage claim needs separate evidence; never substitute a base amount.
const DISCOUNT_OR_EXEMPTION = /\b(?:giam|mien|chiet khau|uu dai|discount|exemption|exempt|waiver|waived|phan tram|percent)\b|\d\s*%/;
const COMPOUND = /\b(?:so sanh|hoac|hay|va|and|or|versus|khong phai|khong thuoc|khong hoc|khong theo|ngoai|tru|except|rather than|khac nhau|tiet ly thuyet|tiet thuc hanh|bao nhieu tiet|bao nhieu gio|dang ky|canh bao hoc tap|xet tot nghiep|diem ren luyen|hoc bong)\b|[;]|\?.+\S/;
const UNSAFE_TEXT = /[<>\p{Cc}\p{Cf}]|https?:\/\/|www\.|[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}|(?<!\d)(?:\+?84|0)(?:[ .()-]*\d){8,10}(?!\d)/iu;

function fold(text: string): string {
  const normalized = text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/gi, "d")
    .toLowerCase().replace(/[–—]/g, "-").replace(/(\d)tc\b/g, "$1 tc").replace(/\bbnh\b/g, "bao nhieu").replace(/\b(\d+)\s+tin(?=\s*(?:thoi|nhe|nha|a|[?!.]|$))/g, "$1 tin chi").replace(/\s+/g, " ").trim();
  // Expand common student shorthand only beside a known program label. Do not
  // turn unrelated acronyms or "chuẩn đầu ra" into a tuition program.
  return normalized
    .replace(/\b(?:ct(?:rinh)?|c\s*\.\s*trinh|c trinh)\s+(?=(?:chuan|thuong|dai tra|clc|chat luong cao|tien tien|tieng anh)\b)/g, "chuong trinh ")
    .replace(/(\b(?:tin chi|tc)\s+)(chuan|thuong)\b(?!\s+(?:dau ra|ngoai ngu|tieng anh)\b)/g, "$1he $2")
    .replace(/(^|[,;]\s*|\b(?:k\s*|khoa\s+)(?:20)?\d{2}\s+)(chuan|thuong)(?=\s*(?:[,;?!.]|$|nhe\b|nha\b|a\b|nam(?: hoc)?\s+20))/g, "$1he $2");
}

export function isTuitionPriceQuestion(question: string): boolean {
  const text = fold(question);
  // Price of academic credits, not credit load, registration limits or contact hours.
  // A tuition-amount question without a credit unit still needs explicit clarification.
  if (CREDIT.test(text) && (EXPLICIT_PRICE.test(text) || AMOUNT_QUESTION.test(text) && cohorts(text).length > 0 && PROGRAMS.some(([, pattern]) => pattern.test(text)) || TUITION_WITH_CREDIT.test(text)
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

/** Distinguish bare calendar years from explicit academic years, cohorts and credit counts. */
function calendarYears(text: string): number[] {
  const remaining = text
    .replace(/\b(?:k\s*|khoa\s+(?:tuyen sinh\s+)?)(?:20)?\d{2}\b/g, " ")
    .replace(/(?<![a-z0-9])(?:20)?\d{2}\s*[-/]\s*(?:20)?\d{2}(?!\d)/g, " ")
    .replace(/\b\d+\s+(?:tin chi|credits?|tc)\b/g, " ");
  return uniqueNumbers([...remaining.matchAll(/\b(20\d{2})\b/g)].map(match => Number(match[1])));
}

function creditCounts(text: string): number[] {
  const words: Record<string, number> = { mot: 1, hai: 2, ba: 3, bon: 4, nam: 5, sau: 6, bay: 7, tam: 8, chin: 9, muoi: 10, one: 1 };
  return [...text.matchAll(/\b(\d+|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|one)\s+(?:tin chi|credits?|tc)\b/g)]
    .map((match) => /^\d+$/.test(match[1]) ? Number(match[1]) : words[match[1]]);
}

// Recognize uncertain quantities only near the credit unit, rather than interpreting
// a year/cohort range elsewhere in the question as a requested credit count.
const MULTIPLE_MODULE_QUANTITY = /\b(?:tin chi|credits?|tc)\s+(?:(?:tren|moi|cho|per|across)\s+)?(?:\d+|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|one|two|three|four|five|six|seven|eight|nine|ten)\s+(?:mon|hoc phan|modules?|courses?)\b/;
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
    : program === "ADVANCED" ? "CLC" : program === "STANDARD" && locale === "vi" ? "hệ chuẩn" : pr;
  return locale === "vi"
    ? `Học phí ${credits} tín chỉ ${co} ${compactProgram}${lang} ${yr}?`
    : `Tuition ${credits} credits ${co} ${compactProgram}${lang} ${yr}?`;
}

const LATEST = /\b(?:gan nhat|(?:nam(?: hoc)? )?moi nhat|latest|most recent)\b/;
const CURRENT_YEAR = /\b(?:nam hoc (?:hien tai|nay)|nam nay|hien tai|hien gio|current academic year|current year)\b/;
const BARE_LANGUAGE = /^(?:tieng anh|tieng viet)(?: nhe| a| nha)?[?!.]*$/;
const MISSING = /^(?:con )?(?:thieu gi|can gi|can them gi|thieu thong tin gi)(?: a| vay| nua)?[?!.]*$/;
function tuitionFragment(text: string): boolean {
  // Strip only recognized slots and conversational particles. Unrelated requests must switch topic.
  let remainder = text.replace(/^khong,\s*/, "").replace(/\b(?:nam(?: hoc)?|academic year)\s+20\d{2}(?:\s*[-/]\s*(?:20)?\d{2})?\b/g, "")
    .replace(/\b(?:k\s*|khoa\s+(?:tuyen sinh\s+)?)(?:20)?\d{2}\b/g, "")
    .replace(/(?<![a-z0-9])(?:20)?\d{2}\s*[-/]\s*(?:20)?\d{2}(?!\d)/g, "")
    .replace(new RegExp(`\\b${QUANTITY_TOKEN}\\s+${CREDIT_UNIT}\\b`, "g"), "")
    .replace(/\b20\d{2}\b/g, "")
    .replace(LATEST, "").replace(CURRENT_YEAR, "");
  for (const [, pattern] of [...PROGRAMS, ...MODULES]) remainder = remainder.replace(pattern, "");
  return text !== remainder && remainder.replace(/\b(?:minh|toi|em|con|neu|la|hoc|nham|y minh|thuc ra|muon|cho nam|cho|nhe|nha|a|vay|thi sao|la duoc|duoc roi|duoc|chinh xac|cho minh|cho em|doi sang|chuyen sang|tinh|thoi|va|hay|hoac|mon|hoc phan|nam hoc|please|instead|actually|yes)\b/g, "").replace(/[\s,.!?;:]+/g, "") === "";
}
export function missingTuitionPrompts(state: TuitionConversationState, locale: Locale): string[] {
  const result: string[] = [];
  if (state.cohort === undefined) result.push(locale === "vi" ? "Khóa [K...]" : "Cohort [K...]");
  if (!state.program) result.push(locale === "vi" ? "Hệ [chương trình]" : "Program [program]");
  if (state.program === "ENGLISH" && !state.moduleLanguage) result.push(locale === "vi" ? "Môn tiếng Việt" : "Vietnamese module", locale === "vi" ? "Môn tiếng Anh" : "English module");
  if (state.academicYearStart === undefined && !state.latest) result.push(locale === "vi" ? "Năm học [năm học]" : "Academic year [year]", locale === "vi" ? "Gần nhất" : "Latest");
  if (state.credits === undefined) result.push(locale === "vi" ? "1 tín chỉ" : "1 credit");
  return result.slice(0, 3);
}
function tuitionClarification(state: TuitionConversationState, locale: Locale): string {
  const missing: string[] = [];
  if (state.cohort === undefined) missing.push(locale === "vi" ? "bạn học khóa nào (ví dụ K2023)" : "your entrance cohort (e.g. K2023)");
  if (!state.program) missing.push(locale === "vi" ? "chương trình chuẩn, chất lượng cao hay tiếng Anh" : "standard, advanced, or English-medium program");
  if (state.program === "ENGLISH" && !state.moduleLanguage) missing.push(locale === "vi" ? "học phần dạy bằng tiếng Việt hay tiếng Anh" : "whether the module is taught in Vietnamese or English");
  if (state.academicYearStart === undefined && !state.latest) {
    const y = state.ambiguousCalendarYear;
    missing.push(locale === "vi" ? (y ? `năm học ${y - 1}–${y} hay ${y}–${y + 1} (hoặc biểu thu gần nhất)` : "năm học nào (hoặc biểu thu gần nhất)")
      : (y ? `academic year ${y - 1}–${y} or ${y}–${y + 1} (or the latest approved)` : "the academic year (or latest approved)"));
  }
  if (state.credits === undefined) missing.push(locale === "vi" ? "số tín chỉ cần tính" : "the number of credits");
  return locale === "vi" ? `Mình còn cần biết ${missing.join("; ")}. Bạn cho mình biết nhé?`
    : `I still need ${missing.join("; ")}. Could you confirm?`;
}
export function isTuitionContinuation(question: string): boolean {
  const text = fold(question);
  return MISSING.test(text) || /^(?:khoa|he|nam hoc|cohort|program|academic year)\s*\[[^\]]+\][?!.]*$/.test(text) || /^(?:tieng anh|tieng viet)(?: nhe| a| nha)?[?!.]*$/.test(text) || tuitionFragment(text) || (text.length <= 100 && (QUALIFIED_CREDITS.test(text) || MULTIPLE_MODULE_QUANTITY.test(text)) && !/\b(?:dang ky|canh bao|no tin chi|rot mon|tot nghiep|tiet|gio)\b/.test(text))
    || /^(?:20\d{2})(?: nhe| nha| a| vay)?[?!.]*$/.test(text)  || /^(?:giam|mien|discount|exemption|hoc ky he|hk he|dot he|hoc lai|hk\s*3|hoc ky\s*3)(?:\s+[0-9]+\s*%?)?[?!.]*$/.test(text);
}
export function parseTuitionQuestion(question: string, locale: Locale, previous?: TuitionConversationState): ParsedTuition | null {
  const text = fold(question).replace(/\[[^\]]*\]/g, " ");
  if (!isTuitionPriceQuestion(question) && !(previous && (isTuitionContinuation(question) || previous.program === "ENGLISH" && /^(?:tieng anh|tieng viet)(?: nhe| a| nha)?[?!.]*$/.test(text)))) return null;
  const years = yearPairs(text);
  const cohortValues = cohorts(text);
  const programs = PROGRAMS.filter(([, pattern]) => pattern.test(text)).map(([program]) => program);
  // "giảng dạy hoàn toàn bằng tiếng Anh" denotes the program, not module language.
  const moduleText = text.replace(/\bgiang day hoan toan (?:bang )?tieng anh\b/g, "");
  const languages = MODULES.filter(([, pattern]) => pattern.test(moduleText)).map(([lang]) => lang);
  if (previous?.program === "ENGLISH" && /^(?:tieng anh|tieng viet)(?: nhe| a| nha)?[?!.]*$/.test(text)) languages.push(text.startsWith("tieng anh") ? "EN" : "VI");
  const counts = creditCounts(text);
  const latestRequested = LATEST.test(text);
  const currentRequested = CURRENT_YEAR.test(text);
  const bareLanguage = BARE_LANGUAGE.test(text);
  const calendarYearValues = calendarYears(text);
  const calendarYear = calendarYearValues.length === 1 ? calendarYearValues[0] : undefined;
  const yearMentioned = calendarYearValues.length > 0;
  const year = years.length === 1 && years[0] > 0 ? years[0] : latestRequested || currentRequested || yearMentioned ? undefined : previous?.academicYearStart;
  const latest = !currentRequested && !yearMentioned && years.length === 0 && (latestRequested || previous?.latest === true);
  const cohort = cohortValues.length === 1 ? cohortValues[0] : previous?.cohort;
  const program = programs.length === 1 ? programs[0] : previous?.program;
  const language = languages.length === 1 ? languages[0] : program === previous?.program ? previous?.moduleLanguage : undefined;
  const credits = counts.length === 1 ? counts[0] : previous?.credits ?? 1;
  const followUp = template(locale, year, cohort, program, language, credits);
  const ambiguousQuantity = QUALIFIED_CREDITS.test(text) || MULTIPLE_MODULE_QUANTITY.test(text) || /\b\d+\s*[.,/-]\s*\d+\s+(?:tin chi|credits?|tc)\b|(?<!\d)-\s*\d+\s+(?:tin chi|credits?|tc)\b/.test(text)
    || /\b(?:mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|lam|linh|le|tram|nghin|ngan)\s+(?:muoi|mot|hai|ba|bon|nam|lam|sau|bay|tam|chin|linh|le|tram|nghin|ngan)\s+(?:tin chi|tc)\b/.test(text)
    || /\b(?:two|three|four|five|six|seven|eight|nine|ten|twenty|hundred|several|many)\s+credits?\b/.test(text);
  const cohortRange = /\b(?:k\s*|khoa\s+(?:tuyen sinh\s+)?)(?:20)?\d{2}\s*[-/]\s*(?:k\s*)?(?:20)?\d{2}\b/.test(text);
  if ((latestRequested || currentRequested) && (years.length > 0 || yearMentioned) || latestRequested && currentRequested || ambiguousQuantity || cohortRange || OTHER_FEE_FACET.test(text) || DISCOUNT_OR_EXEMPTION.test(text) || UNSUPPORTED_SCOPE.test(text) || COMPOUND.test(tuitionFragment(text) ? text.replace(/\bva\b/g, "") : text) || calendarYearValues.length > 1 || years.length > 0 && yearMentioned || years.length > 1 || years.includes(-1) ||
    cohortValues.length > 1 || programs.length > 1 || languages.length > 1 || counts.length > 1 ||
    credits < 1 || credits > 100 || cohort !== undefined && year !== undefined && cohort > year ||
    program !== undefined && program !== "ENGLISH" && language !== undefined) {
    return { kind: "UNSUPPORTED", followUp: template(locale) };
  }
  const unspecifiedTotal = /\b(?:tong|total)\b/.test(text) && counts.length === 0;
  const confirmedCredits = !unspecifiedTotal && (CREDIT.test(text) || previous?.credits !== undefined) ? credits : undefined;
  const state: TuitionConversationState = {
    ...(year !== undefined ? { academicYearStart: year } : latest ? { latest: true } : calendarYear !== undefined ? { ambiguousCalendarYear: calendarYear } : !currentRequested && previous?.ambiguousCalendarYear ? { ambiguousCalendarYear: previous.ambiguousCalendarYear } : {}),
    ...(cohort !== undefined ? { cohort } : {}), ...(program && !(bareLanguage && program !== "ENGLISH") ? { program } : {}),
    ...(program === "ENGLISH" && language ? { moduleLanguage: language } : {}),
    ...(confirmedCredits !== undefined ? { credits: confirmedCredits } : {}),
  };
  if (bareLanguage && program !== "ENGLISH") return { kind: "CLARIFY", followUp: template(locale, year, cohort, undefined, undefined, credits), state };
  if (confirmedCredits === undefined || (!latest && year === undefined) || cohort === undefined || program === undefined ||
    program === "ENGLISH" && language === undefined) return { kind: "CLARIFY", followUp, state };
  const dimensions = { cohort, program, moduleLanguage: program === "ENGLISH" ? language! : "NOT_APPLICABLE" as const, level: "UNDERGRADUATE" as const };
  if (latest) return { kind: "LATEST", key: dimensions, credits, state };
  return { kind: "LOOKUP", key: { ...dimensions, academicYearStart: year! }, credits, state };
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
  previous?: TuitionConversationState,
  latestLookup?: LatestTuitionLookup,
): Promise<TuitionAnswer | null> {
  const parsed = parseTuitionQuestion(question, locale, previous);
  if (!parsed) return null;
  if (!singleTopic || parsed.kind === "UNSUPPORTED") return {
    ...insufficient([template(locale)]), clarificationText: locale === "vi"
      ? "Mình chưa có căn cứ để tính mức học phí theo điều kiện này. Bạn xác nhận một phạm vi và số tín chỉ chính xác; biểu thu cơ bản không xác nhận miễn giảm hay khoản đặc biệt."
      : "I cannot establish tuition for these conditions. Please confirm one scope and an exact credit count; the base schedule does not establish discounts or special charges.",
  };
  if (parsed.kind === "CLARIFY") return { ...insufficient([parsed.followUp]), contextState: parsed.state, clarificationText: tuitionClarification(parsed.state, locale) };
  let result: unknown;
  try {
    result = parsed.kind === "LATEST" ? await latestLookup?.(parsed.key, signal) : await lookup(parsed.key, signal);
  } catch { return { status: "SOURCE_UNAVAILABLE", messageCode: "REGULATION_SOURCE_UNAVAILABLE", citations: [], degraded: true, contextState: parsed.state, clarificationText: locale === "vi" ? "Mình chưa kiểm tra được biểu thu ngay lúc này. Bạn thử lại sau nhé." : "I cannot check the tuition schedule right now. Please try again." }; }
  const candidateYear = parsed.kind === "LATEST" && Array.isArray(result) && result.length === 1 ? result[0]?.academic_year_start : undefined;
  if (parsed.kind === "LATEST" && (!Number.isSafeInteger(candidateYear) || candidateYear < parsed.key.cohort || candidateYear > 2098)) return { ...insufficient(), contextState: parsed.state, clarificationText: locale === "vi" ? "Mình chưa có biểu thu đã duyệt đúng phạm vi bạn hỏi. Mình sẽ không lấy đơn giá của năm học hoặc chương trình khác." : "There is no approved tuition schedule matching your scope. I will not substitute another year or program." };
  const key: TuitionLookupKey = parsed.kind === "LATEST" ? { ...parsed.key, academicYearStart: candidateYear } : parsed.key;
  const row = matchedRow(result, key, timestamp);
  if (!row) return { ...insufficient(), contextState: parsed.state, clarificationText: locale === "vi" ? "Mình chưa có biểu thu đã duyệt đúng phạm vi bạn hỏi. Mình sẽ không lấy đơn giá của năm học hoặc chương trình khác." : "There is no approved tuition schedule matching your scope. I will not substitute another year or program." };
  const { credits } = parsed;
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
    status: "EXACT_MATCH", messageCode: "REGULATION_SOURCE_MATCH", degraded: false, aiSummary: summary, contextState: parsed.state,
    citations: [{ id: String(row.rate_id), title: String(row.title), url: String(row.source_url), section: `${String(row.section)} · ${locale === "vi" ? "tr." : "p."} ${String(row.source_page)}`,
      excerpt, verifiedAt: String(row.verified_at), version: String(row.revision), effectiveFrom: String(row.source_date) }],
  };
}
