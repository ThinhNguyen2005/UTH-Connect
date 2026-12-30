/** Pure, deterministic search primitives for the assistant's approved domains. */
import { canContinueSearchContext, containsSemanticEdit } from "./conversation-routing.ts";

export type Topic = "HOUSING_SEARCH" | "EVENT_SEARCH" | "BOOK_SEARCH" | "LOST_FOUND_SEARCH";
export type Campus = "CS1_QUANG_TRUNG" | "CS2_THU_DUC" | "CS3_TO_KY";
export type HousingType = "ROOM_FOR_RENT" | "LOOKING_FOR_ROOMMATE" | "LOOKING_FOR_ROOM";
export type Amenity =
  | "MEZZANINE" | "AIR_CONDITIONER" | "MACHINE_WASH" | "FREE_HOURS"
  | "GOVERNMENT_UTILITY_RATES" | "SECURED_PARKING" | "COOKING"
  | "HIGH_SPEED_WIFI" | "HOT_WATER" | "BALCONY" | "KEY_CARD";
export type DealType = "SALE" | "EXCHANGE";
export type BookCondition = "NEW" | "GOOD" | "USED";
export type PriceMode = "MAX" | "MIN" | "RANGE" | "TARGET";
export type ClarifyCode =
  | "CLARIFY_MISSING_TOPIC"
  | "CLARIFY_MISSING_PRICE_UNIT"
  | "CLARIFY_INVERTED_PRICE_RANGE"
  | "CLARIFY_CONFLICTING_CAMPUS"
  | "CLARIFY_MISSING_REFERENCE";

const LEADING_CONVERSATIONAL_FRAMING = /^(?:\s*(?:dạ|da|ơi|oi|ê|alo|xin\s+chào|chào(?:\s+bạn|\s+uth\s*buddy)?|hello|hi|uth\s*buddy(?:\s*ơi|\s*oi)?|buddy(?:\s*ơi|\s*oi)?|bạn\s*ơi|ban\s*oi|ad\s*ơi|admin\s*ơi|(?:làm\s+ơn|lam\s+on|vui\s+lòng|vui\s+long|please)|cho\s+(?:em|mình|tôi|tớ|minh|toi|to)\s+(?:hỏi|hoi|xin)(?:\s+(?:chút|tí|xíu|chut|ti|xiu|thêm|them))?|(?:hỏi|hoi)\s+(?:chút|tí|xíu|chut|ti|xiu))[,!.:;\s]*)+/iu;
const TRAILING_CONVERSATIONAL_FRAMING = /(?:\s+(?:giúp|giup)\s+(?:em|mình|tôi|minh|toi))?(?:\s+(?:với|voi))?(?:\s+(?:không|khong|ko|hong))?(?:\s+(?:ạ|a|nhé|nhe|nha|vậy|vay|thế|the))+\s*[?!.]*\s*$|\s+(?:với|voi)\s*[?!.]*\s*$/iu;

export function stripConversationalFraming(rawText: string): string {
  const nfc = rawText.normalize("NFC").trim();
  if (!nfc) return "";
  const withoutLead = nfc.replace(LEADING_CONVERSATIONAL_FRAMING, "").trim();
  if (!withoutLead) return "";
  const withoutTrail = withoutLead.replace(TRAILING_CONVERSATIONAL_FRAMING, "").trim();
  return withoutTrail || withoutLead;
}

// "Tro" without Vietnamese tone marks can also mean "trợ" or "trò"; accented "trọ" is unambiguous,
// while explicit non-"trọ" diacritics ("trợ", "trò", etc.) prove the token is not boarding-house "trọ".
const ACCENTED_HOUSING_PATTERN = /(?:^|[^\p{L}\p{N}])(?:(?:tìm|thuê|kiếm|cần|xem|ở|phòng|nhà|tiền|giá|chỗ)\s+trọ)(?=$|[^\p{L}\p{N}])|^\s*trọ(?=$|[^\p{L}\p{N}])/iu;
const NON_HOUSING_ACCENTED_TRO = /(?<=^|[^\p{L}\p{N}])tr[òóỏõôồốổỗộơờớởỡợ](?=$|[^\p{L}\p{N}])/iu;
const NON_HOUSING_ACCENTED_TRO_GLOBAL = /(?<=^|[^\p{L}\p{N}])tr[òóỏõôồốổỗộơờớởỡợ](?=$|[^\p{L}\p{N}])/giu;
export const HOUSING_TOPIC_PATTERN = /\b(?:phong tro|nha tro|o ghep|tim phong|cho thue phong|rooms?|roommate|housing|(?:tim tro|thue tro|^tro)(?=\s+(?:duoi|nho hon|toi da|khong qua|khong vuot qua|tren|hon|tu\s+(?:\d|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi)|khoang|tam|quanh|gan|(?:o|tai|khu)\s+(?:cs\s*[1-3]|co so|campus|vo oanh|thu duc|to ky|binh thanh|go vap|quan|phuong|gan|quanh|khu|do)|cs\s*[1-3]|co so|campus|vo oanh|thu duc|to ky|co\s+(?:so\s*[1-3]|may lanh|dieu hoa|ban cong|may giat|giu xe|bai xe|nau an|bep|wifi|internet|nuoc nong|the tu|khoa tu|gac|gio tu do|dien nuoc)|bat buoc|uu tien|chi\s+(?:o|tai|cs\s*[1-3]|co so|duoi|tren|tu|co)|con\s+(?:\d+\s*cho|cho|phong|slot)|sinh vien|sv|gia|\d+\s*(?:trieu|tr(?:\d+)?|cu|k|ngan|nghin|cho|nguoi))\b))\b/;

export function hasNonHousingAccentedTro(rawText: string): boolean {
  return NON_HOUSING_ACCENTED_TRO.test(rawText.normalize("NFC").toLocaleLowerCase("vi-VN"));
}

export function hasHousingTopic(rawText: string, normalizedText?: string): boolean {
  const nfc = rawText.normalize("NFC").toLocaleLowerCase("vi-VN");
  if (ACCENTED_HOUSING_PATTERN.test(nfc)) return true;
  const candidate = NON_HOUSING_ACCENTED_TRO.test(nfc)
    ? normalize(nfc.replace(NON_HOUSING_ACCENTED_TRO_GLOBAL, " "))
    : (normalizedText ?? normalize(nfc));
  return HOUSING_TOPIC_PATTERN.test(candidate);
}

export interface Intent {
  version: 1;
  topic: Topic;
  filters: Record<string, unknown>;
  /** Filter keys that may not be relaxed during search. */
  hard: string[];
  /** Filter keys used for ordering; failure is disclosed as an alternative. */
  soft: string[];
}

export function isMissingLostFoundVisibilityColumn(error: { code?: string; message?: string } | null): boolean {
  return error?.code === "42703" && /\bis_hidden\b/i.test(error.message ?? "");
}

export interface Item {
  id: string;
  topic: Topic;
  title: string;
  matchType: "EXACT_MATCH" | "ALTERNATIVE";
  differences: Difference[];
  priceVnd?: number;
  campus?: Campus;
  location?: string;
  subject?: string;
  startAt?: string;
  endAt?: string;
  dealType?: DealType;
  condition?: BookCondition;
  category?: string;
  kind?: string;
  registrationOpen?: boolean;
}

export type Difference = "CAMPUS" | "LOCATION" | "PRICE" | "AMENITY" | "KEYWORDS" | "CONDITION" | "DATE" | "TYPE" | "SUBJECT";

const campuses: Campus[] = ["CS1_QUANG_TRUNG", "CS2_THU_DUC", "CS3_TO_KY"];
const amenities: Amenity[] = [
  "MEZZANINE", "AIR_CONDITIONER", "MACHINE_WASH", "FREE_HOURS",
  "GOVERNMENT_UTILITY_RATES", "SECURED_PARKING", "COOKING",
  "HIGH_SPEED_WIFI", "HOT_WATER", "BALCONY", "KEY_CARD",
];
const amenityPatterns: Array<[Amenity, RegExp]> = [
  ["AIR_CONDITIONER", /may lanh|dieu hoa|air conditioning|air conditioner/], ["BALCONY", /ban cong|balcony/],
  ["MACHINE_WASH", /may giat|washing machine|laundry/], ["SECURED_PARKING", /giu xe|bai xe|parking/],
  ["COOKING", /nau an|bep|kitchen/], ["HIGH_SPEED_WIFI", /wifi|internet/], ["HOT_WATER", /nuoc nong|hot water/],
  ["KEY_CARD", /the tu|khoa tu|key card/], ["MEZZANINE", /gac lung|gac xep|loft/],
  ["FREE_HOURS", /gio tu do|flexible hours/], ["GOVERNMENT_UTILITY_RATES", /gia nha nuoc|dien nuoc gia nha nuoc/],
];
const housingTypes: HousingType[] = ["ROOM_FOR_RENT", "LOOKING_FOR_ROOMMATE", "LOOKING_FOR_ROOM"];
const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const filtersByTopic: Record<Topic, readonly string[]> = {
  HOUSING_SEARCH: ["campus", "location", "minRentVnd", "minRentInclusive", "maxRentVnd", "maxRentInclusive", "targetRentVnd", "priceMode", "type", "minSlots", "requiredAmenities", "preferredAmenities", "keywords"],
  EVENT_SEARCH: ["campus", "location", "fromDate", "toDate", "keywords", "ongoingOnly", "openRegistrationOnly"],
  BOOK_SEARCH: ["keywords", "subject", "minPriceVnd", "minPriceInclusive", "maxPriceVnd", "maxPriceInclusive", "targetPriceVnd", "priceMode", "condition", "dealType", "exactTitle"],
  LOST_FOUND_SEARCH: ["kind", "category", "keywords"],
};

const normalize = (value: string): string => value
  .normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/g, "d").replace(/Đ/g, "D")
  .toLocaleLowerCase("vi-VN").replace(/[^\p{L}\p{N}]+/gu, " ").trim().replace(/\s+/g, " ");

function ownKeysOnly(value: Record<string, unknown>, allowed: readonly string[]): boolean {
  return Object.keys(value).every((key) => allowed.includes(key));
}

function validStringArray(value: unknown): value is string[] {
  return Array.isArray(value) && value.length <= 12 && value.every((part) => typeof part === "string" && part.length <= 80);
}

function validIntentFilters(topic: Topic, f: Record<string, unknown>): boolean {
  if (!ownKeysOnly(f, filtersByTopic[topic])) return false;
  const numberFields = ["minRentVnd", "maxRentVnd", "targetRentVnd", "minPriceVnd", "maxPriceVnd", "targetPriceVnd", "minSlots"];
  if (numberFields.some((key) => key in f && (!Number.isSafeInteger(f[key]) || (f[key] as number) < 0 || (f[key] as number) > 1_000_000_000))) return false;
  if ("campus" in f && !campuses.includes(f.campus as Campus)) return false;
  if ("type" in f && !housingTypes.includes(f.type as HousingType)) return false;
  if ("requiredAmenities" in f && (!Array.isArray(f.requiredAmenities) || f.requiredAmenities.some((a) => !amenities.includes(a)))) return false;
  if ("preferredAmenities" in f && (!Array.isArray(f.preferredAmenities) || f.preferredAmenities.some((a) => !amenities.includes(a)))) return false;
  if ("dealType" in f && f.dealType !== "SALE" && f.dealType !== "EXCHANGE") return false;
  if ("condition" in f && !["NEW", "GOOD", "USED"].includes(f.condition as string)) return false;
  if ("priceMode" in f && !["MAX", "MIN", "RANGE", "TARGET"].includes(f.priceMode as string)) return false;
  if (["minRentInclusive", "maxRentInclusive", "minPriceInclusive", "maxPriceInclusive", "ongoingOnly", "openRegistrationOnly", "exactTitle"].some((key) => key in f && typeof f[key] !== "boolean")) return false;
  if (["keywords"].some((key) => key in f && !validStringArray(f[key]))) return false;
  if ("location" in f && (typeof f.location !== "string" || f.location.length > 100)) return false;
  if ("subject" in f && (typeof f.subject !== "string" || f.subject.length > 100)) return false;
  if ("kind" in f && !["LOST", "FOUND"].includes(f.kind as string)) return false;
  if ("category" in f && !["STUDENT_CARD", "ELECTRONICS", "WALLET_PAPERS", "PERSONAL_ITEMS", "OTHER"].includes(f.category as string)) return false;
  if (["fromDate", "toDate"].some((key) => key in f && !isValidDate(f[key]))) return false;
  if (typeof f.fromDate === "string" && typeof f.toDate === "string" && f.fromDate > f.toDate) return false;
  if (typeof f.minRentVnd === "number" && typeof f.maxRentVnd === "number" && f.minRentVnd > f.maxRentVnd) return false;
  if (typeof f.minPriceVnd === "number" && typeof f.maxPriceVnd === "number" && f.minPriceVnd > f.maxPriceVnd) return false;
  return true;
}

export function isIntent(value: unknown): value is Intent {
  if (!value || typeof value !== "object" || Array.isArray(value)) return false;
  const candidate = value as Record<string, unknown>;
  if (!ownKeysOnly(candidate, ["version", "topic", "filters", "hard", "soft"]) || candidate.version !== 1) return false;
  if (!["HOUSING_SEARCH", "EVENT_SEARCH", "BOOK_SEARCH", "LOST_FOUND_SEARCH"].includes(candidate.topic as string)) return false;
  if (!candidate.filters || typeof candidate.filters !== "object" || Array.isArray(candidate.filters)) return false;
  if (!Array.isArray(candidate.hard) || !candidate.hard.every((k) => typeof k === "string")) return false;
  if (!Array.isArray(candidate.soft) || !candidate.soft.every((k) => typeof k === "string")) return false;
  const f = candidate.filters as Record<string, unknown>;
  const keys = Object.keys(f);
  return keys.every((key) => [...candidate.hard as string[], ...candidate.soft as string[]].includes(key))
    && [...candidate.hard as string[], ...candidate.soft as string[]].every((key, i, all) => keys.includes(key) && all.indexOf(key) === i)
    && validIntentFilters(candidate.topic as Topic, f);
}

function campusFrom(text: string): Campus | undefined {
  if (/\b(?:cs\s*1|co so 1|co so mot|campus\s*1|vo oanh)\b/.test(text)) return "CS1_QUANG_TRUNG";
  if (/\b(?:cs\s*2|co so 2|co so hai|campus\s*2)\b/.test(text)) return "CS2_THU_DUC";
  if (/\b(?:cs\s*3|co so 3|co so ba|campus\s*3|to ky)\b/.test(text)) return "CS3_TO_KY";
  return undefined;
}

function strictBefore(text: string, at: number): boolean {
  return /\b(?:chi|only|must|required|bat buoc)\b/.test(text.slice(Math.max(0, at - 40), at));
}

function hasUnsupportedRequiredAmenity(text: string): boolean {
  const requiredClauses = [...text.matchAll(/\b(?:bat buoc(?: phai)? co|must have|must include|required to have|only with|chi co)\s+([^,;]+)/g)];
  const stop = /\b(?:duoi|tren|tu|toi da|khong qua|price|gia|from|under|less than|at most|co so|cs\s*\d+|campus\s*\d+|con \d+ cho)\b/;
  for (const clause of requiredClauses) {
    const value = clause[1].split(stop)[0];
    for (const term of value.split(/\s+(?:va|and|with)\s+/)) {
      const cleaned = term.replace(/\b(?:phai|room|rooms|phong|tro|a|an|the)\b/g, " ").replace(/\bco\b(?!\s+so)/g, " ").trim();
      if (!cleaned || campusFrom(term) || campusFrom(cleaned)) continue;
      if (/^so (?:mot|hai|ba|[1-3])$/.test(cleaned) && campusFrom(text)) continue;
      if (!amenityPatterns.some(([, pattern]) => pattern.test(cleaned))) return true;
    }
  }
  return false;
}

const NON_MONEY_FOLLOWING_NOUN = /^\s*(?:cho|nguoi|slots?|ban|nam|nu|phong|sinh vien|sv|thang|ngay|tuan|km|m2|phut)\b/;
const PRICE_COMPARATOR_BEFORE_DIGIT = /(?:(?:\b(?:duoi|nho hon|less than|under|khong qua|toi da|khong vuot qua|at most|no more than|tren|hon|greater than|above|it nhat|at least|no less than))|(?<!\bkhoa\s)\btu)\s+\d/;

function scaledCurrency(numeric: number, factor: number): number | null {
  if (!Number.isFinite(numeric)) return null;
  const scaled = numeric * factor;
  const rounded = Math.round(scaled);
  return Math.abs(scaled - rounded) < 1e-6 ? rounded : null;
}

function moneyValue(token: string, context: "housing" | "book"): number | null {
  let s = token.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/gi, "d").toLocaleLowerCase("vi-VN").replace(/\s/g, "");
  const half = /ruoi$/.test(s);
  if (half) s = s.replace(/ruoi$/, "");
  const compact = s.match(/^(\d+)tr(\d+)$/);
  let value: number | null = null;
  if (compact) {
    const whole = Number(compact[1]) * 1_000_000;
    const remainder = /^[1-9]$/.test(compact[2])
      ? Number(compact[2]) * 100_000
      : /^\d{3}$/.test(compact[2])
      ? Number(compact[2]) * 1_000
      : null;
    if (remainder === null) return null;
    value = whole + remainder;
  } else {
    const million = /(?:trieu|tr|cu|millions?)$/.test(s);
    const thousand = /(?:k|ngan|nghin)$/.test(s);
    s = s.replace(/(?:trieu|tr|cu|millions?|k|ngan|nghin|dong|vnd|d)$/g, "");
    if (/^\d+(?:[.,]\d+)*$/.test(s)) {
      const grouped = /^\d{1,3}(?:[.,]\d{3}){1,2}$/.test(s);
      const numeric = grouped ? Number(s.replace(/[.,]/g, "")) : Number(s.replace(",", "."));
      if (million) value = scaledCurrency(numeric, 1_000_000);
      else if (thousand) value = scaledCurrency(numeric, 1_000);
      else if (context === "book" && numeric < 1000) value = scaledCurrency(numeric, 1_000);
      else if (context === "housing" && numeric < 1000) return null;
      else value = numeric;
    } else return null;
  }
  if (value === null) return null;
  if (half) value += 500_000;
  return Number.isSafeInteger(value) && value > 0 && value <= 1_000_000_000 ? value : null;
}

function extractMoney(text: string, context: "housing" | "book"): Array<{ at: number; value: number }> | null {
  const numberWords: Record<string, string> = { mot: "1", hai: "2", ba: "3", bon: "4", tu: "4", nam: "5", sau: "6", bay: "7", tam: "8", chin: "9" };
  const moneyText = text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/gi, "d").toLocaleLowerCase("vi-VN")
    .replace(/\b(mot|hai|ba|bon|tu|nam|sau|bay|tam|chin)\b(?=\s*(?:trieu|tr|k|ngan|nghin|cu)\b)/g, (word) => numberWords[word])
    .replace(
      /(?<=\b\d+\s*(?:trieu|tr|cu)\s+)(mot|hai|ba|bon|tu|nam|sau|bay|tam|chin)\b(?!\s*(?:cho|nguoi|slots?|ban|nam|nu|phong|sinh vien|sv|thang|ngay|tuan|km|m2|phut)\b)/g,
      (word) => numberWords[word],
    );
  const pattern = /\b\d+(?:(?:[.,]\d{3})+|[.,]\d+)*(?:\s*(?:tri[eê]u|tr|k|ng[aà]n|ngh[iì]n|c[uủ]|d|dong|vnd|millions?)(?:\s*ruoi)?|tr\d+)?\b/giu;
  const matches = [...moneyText.matchAll(pattern)];
  const found: Array<{ at: number; value: number }> = [];
  const range = /\b(?:tu|from)\b.*\b(?:den|toi|to)\b/.test(normalize(text));
  for (let i = 0; i < matches.length; i += 1) {
    const match = matches[i];
    if (!match[0].trim() || !/\d/.test(match[0])) continue;
    const rawToken = match[0];
    if (/^\d+tr\d+$/i.test(rawToken.replace(/\s/g, "")) && moneyValue(rawToken, context) === null) return null;
    let token = rawToken;
    const nextMatch = matches[i + 1];
    const next = nextMatch?.[0] ?? "";
    const hasUnit = /(?:tri[eê]u|tr|k|ng[aà]n|ngh[iì]n|c[uủ]|d|dong|vnd|millions?)/iu.test(rawToken);
    const nextHasUnit = /(?:tri[eê]u|tr|k|ng[aà]n|ngh[iì]n|c[uủ]|d|dong|vnd|millions?)/iu.test(next);
    const before = moneyText.slice(Math.max(0, (match.index ?? 0) - 18), match.index ?? 0);
    const isSlotCount = /(?:cho|nguoi|slot)\s*$/.test(before);
    if (!hasUnit && nextHasUnit && range && !isSlotCount) {
      token += next.match(/(?:tri[eê]u|tr|k|ng[aà]n|ngh[iì]n|c[uủ]|d|dong|vnd|millions?)/iu)?.[0] ?? "";
    }
    const value = moneyValue(token, context);
    const at = match.index ?? 0;
    if (context === "housing" && nextMatch && /^\d+\s*(?:trieu|tr|cu)$/.test(rawToken)
      && /^\s+$/.test(moneyText.slice(at + rawToken.length, nextMatch.index))
      && !NON_MONEY_FOLLOWING_NOUN.test(moneyText.slice((nextMatch.index ?? 0) + next.length))) {
      // A single digit gives tenths of a million. Three digits give thousands.
      let remainder: number | null = null;
      if (/^[1-9]$/.test(next)) remainder = Number(next) * 100_000;
      else if (/^\d{3}$/.test(next)) remainder = Number(next) * 1_000;
      else if (/^\d{1,3}\s*(?:k|ngan|nghin)$/.test(next)) remainder = moneyValue(next, context);
      if (value === null || remainder === null || value + remainder > 1_000_000_000) return null;
      found.push({ at, value: value + remainder });
      i += 1;
      continue;
    }
    if (value !== null) found.push({ at, value });
  }
  return found;
}

function dateInVietnam(now: number): Date {
  return new Date(now + 7 * 60 * 60 * 1000);
}

function isoDay(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function addDays(day: string, count: number): string {
  const value = new Date(`${day}T00:00:00Z`);
  value.setUTCDate(value.getUTCDate() + count);
  return isoDay(value);
}

function locationFrom(text: string): string | undefined {
  if (/\bvo oanh\b/.test(text)) return "vo oanh";
  if (/\bto ky\b/.test(text)) return "to ky";
  if (/\bthu duc\b/.test(text)) return "thu duc";
  return undefined;
}

function filterIsStrict(text: string, term: RegExp): boolean {
  const match = term.exec(text);
  if (!match || match.index === undefined) return false;
  return /\b(?:chi|only|bat buoc|must|required)\b/.test(text.slice(Math.max(0, match.index - 32), match.index));
}

const HOUSING_PLACE_PREF_PREFIX = /\b(?:uu tien|prefer|preferred|optional)(?:\s+(?:tim|thue|kiem))?(?:\s+(?:phong(?:\s+tro)?|tro|nha tro|o ghep|cho o|rooms?|roommate|housing))?(?:\s+(?:o|tai|gan|quanh|khu(?:\s+vuc)?|ben|near|at|in|around))?\s*$/;
const HOUSING_PLACE_PREF_SUFFIX = /^(?:\s+(?:thu duc|vo oanh|to ky|binh thanh|quan 12))?\s+(?:thi tot|neu co thi tot|neu duoc|neu co the|good to have|if possible)\b/;

function housingPlaceIsPreferred(text: string, term: RegExp): boolean {
  const match = term.exec(text);
  if (!match || match.index === undefined) return false;
  const prefix = text.slice(Math.max(0, match.index - 48), match.index);
  const suffix = text.slice(match.index + match[0].length, match.index + match[0].length + 40);
  return HOUSING_PLACE_PREF_PREFIX.test(prefix) || HOUSING_PLACE_PREF_SUFFIX.test(suffix);
}

function filterIsPreferred(text: string, term: RegExp): boolean {
  const match = term.exec(text);
  if (!match || match.index === undefined) return false;
  const nearby = text.slice(Math.max(0, match.index - 28), Math.min(text.length, match.index + match[0].length + 32));
  const prefix = text.slice(Math.max(0, match.index - 40), match.index);
  const preference = Math.max(prefix.lastIndexOf("uu tien"), prefix.lastIndexOf("prefer"), prefix.lastIndexOf("good to have"));
  const mandatory = Math.max(prefix.lastIndexOf("bat buoc"), prefix.lastIndexOf("required"), prefix.lastIndexOf("must"), prefix.lastIndexOf("chi co"), prefix.lastIndexOf("only"));
  const suffixPreference = /\b(?:thi tot|neu co thi tot|good to have)\b/.test(text.slice(match.index + match[0].length, match.index + match[0].length + 32));
  return suffixPreference || (preference >= 0 && preference > mandatory) || (preference < 0 && mandatory < 0 && /\b(?:optional|prefer)\b/.test(nearby));
}

function comparisonForAmount(text: string, at: number): "MIN" | "MAX" | null {
  const prefix = normalize(text.slice(Math.max(0, at - 48), at));
  const minimum = Math.max(prefix.lastIndexOf("tren"), prefix.lastIndexOf("hon"), prefix.lastIndexOf("above"), prefix.lastIndexOf("greater than"));
  const maximum = Math.max(prefix.lastIndexOf("duoi"), prefix.lastIndexOf("nho hon"), prefix.lastIndexOf("under"), prefix.lastIndexOf("less than"), prefix.lastIndexOf("toi da"), prefix.lastIndexOf("khong qua"));
  if (minimum < 0 && maximum < 0) return null;
  return minimum > maximum ? "MIN" : "MAX";
}

function isValidDate(day: unknown): day is string {
  if (typeof day !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(day)) return false;
  const date = new Date(`${day}T00:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().slice(0, 10) === day;
}

function datesFor(text: string, now: number): { fromDate: string; toDate: string } | null | undefined {
  const q = normalize(text);
  const today = isoDay(dateInVietnam(now));
  const iso = text.match(/\b(20\d{2})-(\d{1,2})-(\d{1,2})\b/);
  const vn = text.match(/\b(\d{1,2})[/.\-](\d{1,2})[/.\-](20\d{2})\b/);
  if (iso || vn) {
    const year = Number(iso?.[1] ?? vn?.[3]);
    const month = Number(iso?.[2] ?? vn?.[2]);
    const day = Number(iso?.[3] ?? vn?.[1]);
    const selected = `${String(year).padStart(4, "0")}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
    if (!isValidDate(selected)) return null;
    return { fromDate: selected, toDate: selected };
  }
  if (/\b(?:hom nay|today)\b/.test(q)) return { fromDate: today, toDate: today };
  if (/\b(?:ngay mai|tomorrow)\b/.test(q)) return { fromDate: addDays(today, 1), toDate: addDays(today, 1) };
  const date = dateInVietnam(now);
  if (/\b(?:cuoi tuan nay|this weekend)\b/.test(q)) {
    const day = date.getUTCDay();
    const sat = addDays(today, day === 0 ? -1 : day === 6 ? 0 : 6 - day);
    return { fromDate: sat, toDate: addDays(sat, 1) };
  }
  if (/\b(?:tuan sau|tuan toi|next week)\b/.test(q)) {
    const daysToNextMonday = ((8 - date.getUTCDay()) % 7) || 7;
    const monday = addDays(today, daysToNextMonday);
    return { fromDate: monday, toDate: addDays(monday, 6) };
  }
  if (/\b(?:thang toi|next month)\b/.test(q)) {
    const firstNextMonth = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 1, 1));
    const firstFollowingMonth = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 2, 1));
    const lastNextMonth = new Date(firstFollowingMonth.getTime() - 24 * 60 * 60 * 1000);
    return { fromDate: isoDay(firstNextMonth), toDate: isoDay(lastNextMonth) };
  }
  return undefined;
}

function inferTopic(rawText: string, text: string, previous?: Intent): Topic | null {
  const matches: Topic[] = [];
  if (/\b(?:do that lac|mat do|nhat duoc|lost and found|lost item|found item|mat vi|roi the|danh roi|mat the|mat sach|mat giao trinh|lost (?:book|textbook)|nhat duoc)\b/.test(text)) matches.push("LOST_FOUND_SEARCH");
  if (/\b(?:do that lac|mat do|nhat duoc|tim do|lost and found|lost item|found item)\b/.test(text)) matches.push("LOST_FOUND_SEARCH");
  if (hasHousingTopic(rawText, text)) matches.push("HOUSING_SEARCH");
  if (/\b(?<!(?:danh|chinh|ngan) )(?:sach|giao trinh|books?|cho sach|pass sach|tai lieu mon)\b/.test(text)) matches.push("BOOK_SEARCH");
  if (/\b(?:su kien|workshop|events?|hoi thao|chuong trinh|talkshow|seminar|hoat dong(?:\s+clb|\s+sinh vien|\s+ngoai khoa)?|clb|cau lac bo)\b/.test(text)) matches.push("EVENT_SEARCH");
  if (matches.includes("LOST_FOUND_SEARCH")) return "LOST_FOUND_SEARCH";
  if (matches.length === 1) return matches[0];
  if (matches.length > 1) return null;
  if (previous && canContinueSearchContext(rawText, previous.topic)) return previous.topic;
  return null;
}

/** Apply only typed changes the current filter representation can express safely. */
function applySemanticEdit(text: string, previous?: Intent): Intent | null {
  if (!previous) return null;
  const q = normalize(text).replace(/\b(?:nhe|nha|a|thoi)$/, "").trim();
  const filters = { ...previous.filters };
  const hard = new Set(previous.hard);
  const soft = new Set(previous.soft);
  const remove = (key: string) => { delete filters[key]; hard.delete(key); soft.delete(key); };
  const set = (key: string, value: unknown) => { filters[key] = value; soft.delete(key); hard.add(key); };
  if (previous.topic === "HOUSING_SEARCH") {
    const match = q.match(/^(?:khong can|bo yeu cau|remove)\s+(.+)$/);
    if (match) {
      const exact = amenityPatterns.filter(([, pattern]) => {
        const hit = match[1].match(pattern);
        return hit?.[0] === match[1];
      });
      if (exact.length === 1) {
        for (const key of ["requiredAmenities", "preferredAmenities"]) {
          const values = (filters[key] as Amenity[] | undefined)?.filter(a => a !== exact[0][0]);
          if (!values?.length) remove(key); else filters[key] = values;
        }
        return { ...previous, filters, hard: [...hard], soft: [...soft] };
      }
    }
  }
  if (previous.topic === "LOST_FOUND_SEARCH" && /^(?:khong phai|nham)\s+(?:vi|wallet|giay to)\s+(?:ma la\s+)?(?:the sinh vien|the sv|student card)$/.test(q)) {
    remove("keywords");
    set("category", "STUDENT_CARD");
    return { ...previous, filters, hard: [...hard], soft: [...soft] };
  }
  // Campus exclusions and open-ended negative filters are not representable
  // by the current query schema. Ask rather than dropping the constraint.
  return null;
}

export function parseIntentResult(text: string, now: number, previous?: Intent): { intent: Intent | null; clarifyCode: ClarifyCode } {
  const fail = (clarifyCode: ClarifyCode) => ({ intent: null, clarifyCode });
  if (typeof text !== "string" || !text.trim() || text.length > 400 || !Number.isFinite(now) || (previous && !isIntent(previous))) {
    return fail("CLARIFY_MISSING_TOPIC");
  }
  const stripped = stripConversationalFraming(text);
  if (!stripped) return fail("CLARIFY_MISSING_TOPIC");
  const effectiveText = stripped;
  const q = normalize(effectiveText);
  if (!q) return fail("CLARIFY_MISSING_TOPIC");
  if (containsSemanticEdit(effectiveText)) {
    const edited = applySemanticEdit(effectiveText, previous);
    return edited && isIntent(edited) ? { intent: edited, clarifyCode: "CLARIFY_MISSING_TOPIC" } : fail("CLARIFY_MISSING_TOPIC");
  }
  if (/\b(?:o do|tai do|over there|there)\b/.test(q) && !previous?.filters.location && !previous?.filters.campus) {
    return fail("CLARIFY_MISSING_REFERENCE");
  }
  if (/\bmon\s+(?:do|day)\b/.test(q) && !previous?.filters.subject) {
    return fail("CLARIFY_MISSING_REFERENCE");
  }
  const strict = /\b(?:chi|bat buoc|must|only)\b/.test(q);
  const campusMention = /\b(?:cs\s*\d+|co so\s+(?:[a-z]+|\d+)|campus\s*\d+)\b/g;
  for (const match of q.matchAll(campusMention)) {
    if (match.index !== undefined && strictBefore(q, match.index) && !campusFrom(match[0])) return fail("CLARIFY_CONFLICTING_CAMPUS");
  }
  if (hasUnsupportedRequiredAmenity(q)) return fail("CLARIFY_CONFLICTING_CAMPUS");
  if (/\b(?:quan|district)\s+\d+\b/.test(q) && !previous?.filters.location) return fail("CLARIFY_CONFLICTING_CAMPUS");
  const campus = campusFrom(q);
  const campusesFound = campuses.filter((item) => {
    const aliases = item === "CS1_QUANG_TRUNG" ? /\b(?:cs\s*1|co so 1|co so mot|campus\s*1|vo oanh)\b/ : item === "CS2_THU_DUC" ? /\b(?:cs\s*2|co so 2|co so hai|campus\s*2)\b/ : /\b(?:cs\s*3|co so 3|co so ba|campus\s*3|to ky)\b/;
    return aliases.test(q);
  });
  if (campusesFound.length > 1 && strict) return fail("CLARIFY_CONFLICTING_CAMPUS");
  const topic = inferTopic(effectiveText, q, previous);
  if (!topic) {
    const topiclessMoney = extractMoney(effectiveText, "housing");
    if (topiclessMoney === null) return fail("CLARIFY_MISSING_PRICE_UNIT");
    if (topiclessMoney.length >= 2 && /\b(?:tu|from)\b/.test(q) && /\b(?:den|toi|to)\b/.test(q) && topiclessMoney[0].value > topiclessMoney[1].value) {
      return fail("CLARIFY_INVERTED_PRICE_RANGE");
    }
    const slotCount = /\b(?:con|available)?\s*(\d+|mot|hai|ba|bon|tu|nam)\s*(?:cho|nguoi|slots?)\b/.test(q);
    if (!topiclessMoney.length && !slotCount && PRICE_COMPARATOR_BEFORE_DIGIT.test(q)) {
      return fail("CLARIFY_MISSING_PRICE_UNIT");
    }
    return fail("CLARIFY_MISSING_TOPIC");
  }
  const filters: Record<string, unknown> = {};
  const hard: string[] = [];
  const soft: string[] = [];
  const set = (key: string, value: unknown, isHard: boolean) => {
    filters[key] = value;
    (isHard ? hard : soft).push(key);
  };
  const campusTerm = /\b(?:cs\s*[1-3]|co so (?:[1-3]|mot|hai|ba)|campus\s*[1-3]|vo oanh|to ky)\b/;
  const isCampusHard = topic === "HOUSING_SEARCH" ? !housingPlaceIsPreferred(q, campusTerm) : filterIsStrict(q, campusTerm);
  if (campusesFound.length > 1 && isCampusHard) return fail("CLARIFY_CONFLICTING_CAMPUS");
  if (campus) set("campus", campus, isCampusHard);
  const location = locationFrom(q);
  const locationTerm = /\b(?:vo oanh|to ky|thu duc)\b/;
  const isLocationHard = topic === "HOUSING_SEARCH" && !campus
    ? !housingPlaceIsPreferred(q, locationTerm)
    : filterIsStrict(q, locationTerm);
  if (location) set("location", location, isLocationHard);
  if (/\b(?:gan|near)\b/.test(q) && campus && !isCampusHard && !location) set("location", `campus:${campus}`, false);

  if (topic === "HOUSING_SEARCH") {
    const money = extractMoney(effectiveText, "housing");
    if (money === null) return fail("CLARIFY_MISSING_PRICE_UNIT");
    const comparator = /\b(?:duoi|nho hon|less than|under)\b/.test(q);
    const inclusiveMax = /\b(?:khong qua|toi da|khong vuot qua|at most|no more than)\b/.test(q);
    const min = /\b(?:tren|hon|greater than|above|tu|it nhat|at least|no less than)\b/.test(q);
    const minStrict = /\b(?:tren|hon|greater than|above)\b/.test(q);
    const around = /\b(?:khoang|tam|quanh|around|about)\b/.test(q);
    const maxRequested = comparator || inclusiveMax;
    if (money.length >= 2 && min && maxRequested && (/\b(?:tu|from)\b/.test(q) || minStrict)) {
      const maxAmount = money.find((item) => comparisonForAmount(effectiveText, item.at) === "MAX");
      const minAmount = money.find((item) => comparisonForAmount(effectiveText, item.at) === "MIN");
      const low = minAmount?.value ?? Math.min(money[0].value, money[1].value);
      const high = maxAmount?.value ?? Math.max(money[0].value, money[1].value);
      if (low >= high) return fail("CLARIFY_INVERTED_PRICE_RANGE");
      set("minRentVnd", low, true); set("minRentInclusive", !minStrict, true);
      set("maxRentVnd", high, true); set("maxRentInclusive", inclusiveMax, true); set("priceMode", "RANGE", true);
    } else if (money.length >= 2 && /\b(?:tu|from)\b/.test(q) && /\b(?:den|toi|to)\b/.test(q)) {
      const low = money[0].value;
      const high = money[1].value;
      if (low > high) return fail("CLARIFY_INVERTED_PRICE_RANGE");
      set("minRentVnd", low, true); set("minRentInclusive", true, true); set("maxRentVnd", high, true); set("maxRentInclusive", true, true); set("priceMode", "RANGE", true);
    } else if (money.length) {
      const value = money[0].value;
      if (around) { set("targetRentVnd", value, false); set("priceMode", "TARGET", false); }
      else if (comparator || inclusiveMax) { set("maxRentVnd", value, true); set("maxRentInclusive", inclusiveMax, true); set("priceMode", "MAX", true); }
      else if (min) { set("minRentVnd", value, true); set("minRentInclusive", !minStrict, true); set("priceMode", "MIN", true); }
      else { set("targetRentVnd", value, false); set("priceMode", "TARGET", false); }
    } else if (PRICE_COMPARATOR_BEFORE_DIGIT.test(q)) return fail("CLARIFY_MISSING_PRICE_UNIT");
    if (/\b(?:phong|tro)\s+\d+\s*$/.test(q)) return fail("CLARIFY_MISSING_PRICE_UNIT");
    const slotMatch = q.match(/\b(?:con|available)?\s*(\d+|mot|hai|ba|bon|tu|nam)\s*(?:cho|nguoi|slots?)\b/);
    if (slotMatch) set("minSlots", ({ mot: 1, hai: 2, ba: 3, bon: 4, tu: 4, nam: 5 } as Record<string, number>)[slotMatch[1]] ?? Number(slotMatch[1]), true);
    const type: HousingType | undefined = /\b(?:o ghep|tim ban o ghep|roommate)\b/.test(q) ? "LOOKING_FOR_ROOMMATE" : /\b(?:cho thue|phong tro)\b/.test(q) ? "ROOM_FOR_RENT" : undefined;
    if (type) set("type", type, strict);
    const requiredAmenities: Amenity[] = [];
    const preferredAmenities: Amenity[] = [];
    for (const [amenity, pattern] of amenityPatterns) {
      if (!pattern.test(q)) continue;
      if (filterIsPreferred(q, pattern)) preferredAmenities.push(amenity);
      else requiredAmenities.push(amenity);
    }
    if (requiredAmenities.length) set("requiredAmenities", requiredAmenities, true);
    if (preferredAmenities.length) set("preferredAmenities", preferredAmenities, false);
  }

  if (topic === "EVENT_SEARCH") {
    const dates = datesFor(effectiveText, now);
    if (dates === null) return fail("CLARIFY_MISSING_TOPIC");
    if (dates) { set("fromDate", dates.fromDate, strict); set("toDate", dates.toDate, strict); }
    if (/\b(?:dang dien ra|happening now|ongoing)\b/.test(q)) set("ongoingOnly", true, true);
    if (/\b(?:con dang ky|con mo dang ky|dang ky duoc|open registration)\b/.test(q)) set("openRegistrationOnly", true, true);
    const kw = q.match(/\b(workshop|hoi thao|the thao|bong da|tuyen dung|nghe nghiep|talkshow|seminar)\b/);
    if (kw) set("keywords", [kw[1]], strict);
  }

  if (topic === "BOOK_SEARCH") {
    const money = extractMoney(effectiveText, "book");
    if (money === null) return fail("CLARIFY_MISSING_PRICE_UNIT");
    const comparator = /\b(?:duoi|nho hon|less than|under)\b/.test(q);
    const inclusiveMax = /\b(?:khong qua|toi da|khong vuot qua|at most|no more than)\b/.test(q);
    const min = /\b(?:tren|hon|greater than|above|tu|it nhat|at least|no less than)\b/.test(q);
    const minStrict = /\b(?:tren|hon|greater than|above)\b/.test(q);
    const around = /\b(?:khoang|tam|quanh|around|about)\b/.test(q);
    const maxRequested = comparator || inclusiveMax;
    if (money.length >= 2 && min && maxRequested && (/\b(?:tu|from)\b/.test(q) || minStrict)) {
      if (money[0].value > money[1].value) return fail("CLARIFY_INVERTED_PRICE_RANGE");
      set("minPriceVnd", money[0].value, true); set("minPriceInclusive", !minStrict, true);
      set("maxPriceVnd", money[1].value, true); set("maxPriceInclusive", inclusiveMax, true); set("priceMode", "RANGE", true);
    } else if (money.length >= 2 && /\b(?:tu|from)\b/.test(q) && /\b(?:den|toi|to)\b/.test(q)) {
      if (money[0].value > money[1].value) return fail("CLARIFY_INVERTED_PRICE_RANGE");
      set("minPriceVnd", money[0].value, true); set("minPriceInclusive", true, true); set("maxPriceVnd", money[1].value, true); set("maxPriceInclusive", true, true); set("priceMode", "RANGE", true);
    } else if (money.length) {
      const value = money[0].value;
      if (around) { set("targetPriceVnd", value, false); set("priceMode", "TARGET", false); }
      else if (comparator || inclusiveMax) { set("maxPriceVnd", value, true); set("maxPriceInclusive", inclusiveMax, true); set("priceMode", "MAX", true); }
      else if (min) { set("minPriceVnd", value, true); set("minPriceInclusive", !minStrict, true); set("priceMode", "MIN", true); }
      else { set("targetPriceVnd", value, false); set("priceMode", "TARGET", false); }
    } else if (PRICE_COMPARATOR_BEFORE_DIGIT.test(q)) return fail("CLARIFY_MISSING_PRICE_UNIT");
    const exactTitle = /\b(?:dung ten|exact title)\b/.test(q);
    const refersToPreviousSubject = /\bmon\s+(?:do|day)\b/.test(q);
    if (/\b(?:sach|giao trinh|books?|book|tai lieu mon)\b/.test(q)) {
      const title = q.replace(/\b(?:find|vnd|tim|co\s+ai|ai|pass|tai\s+lieu|a|an|the|cho|mua|ban|trao doi|doi sach|for\s+exchange|for\s+sale|exchange|used|con\s+tot|good\s+condition|sach|giao trinh|books?|book|duoi|nho hon|under|toi da|khong qua|khong vuot qua|gia|khoang|tam|mon|hoc|moi|cu|da qua su dung|dung ten|exact title|chi|uu tien|khong|ko)\b/g, " ").replace(/\b\d+(?:[.,]\d+)?\s*(?:trieu|tr|k|ngan|nghin|dong|vnd|millions?)?\b/g, " ").replace(/\s+/g, " ").trim();
      if (title && !refersToPreviousSubject) set("keywords", [title.slice(0, 80)], exactTitle);
      if (exactTitle) set("exactTitle", true, true);
    }
    const subject = refersToPreviousSubject ? null : q.match(/\bmon\s+([a-z0-9 ]{2,60}?)(?=\b(?:duoi|toi da|moi|cu|ban|trao doi)\b|$)/);
    if (subject?.[1]?.trim()) set("subject", subject[1].trim(), strict);
    if (/\b(?:sach|giao trinh)\s+moi\b/.test(q)) set("condition", "NEW", true);
    else if (/\b(?:da qua su dung|used)\b/.test(q)) set("condition", "USED", true);
    else if (/\b(?:con tot|good condition)\b/.test(q)) set("condition", "GOOD", false);
    if (/\b(?:trao doi|doi sach|exchange)\b/.test(q)) set("dealType", "EXCHANGE", true);
    else if (/\b(?:sach ban|mua sach|pass sach|for sale)\b/.test(q)) set("dealType", "SALE", true);
  }

  if (topic === "LOST_FOUND_SEARCH") {
    const userLost = /\b(?:em|minh|toi|to)\s+(?:bi\s+)?(?:mat|roi|danh roi)\b/.test(q);
    const userFound = /\b(?:em|minh|toi|to)\s+(?:da\s+)?nhat duoc\b/.test(q);
    const kind = userLost ? "FOUND" : userFound ? "LOST" : /\b(?:mat|lost|bao mat)\b/.test(q) ? "LOST" : /\b(?:nhat duoc|found)\b/.test(q) ? "FOUND" : undefined;
    if (kind) set("kind", kind, true);
    const category = /\b(?:the sinh vien|the sv|student card|student id card)\b/.test(q) ? "STUDENT_CARD"
      : /\b(?:dien thoai|laptop|tai nghe|electronics?)\b/.test(q) ? "ELECTRONICS"
        : /\b(?:vi|giay to|wallet|papers?)\b/.test(q) ? "WALLET_PAPERS"
          : /\b(?:chias? khoa|ao|balo|tui|personal items?)\b/.test(q) ? "PERSONAL_ITEMS" : undefined;
    if (category) set("category", category, true);
    const keywords = q.replace(/\b(?:tim|giup|co|ai|thay|nhat|em|minh|toi|bi|da|roi|danh|mat|do|that|lac|duoc|o|dau|khong|khong|when|where|lost|found|and|item|items|the|my|please|bao|chi|xem|tin|cung|loai|only|show|reports?|same|kind)\b/g, " ").replace(/\s+/g, " ").trim();
    if (keywords.length >= 2) set("keywords", [keywords.slice(0, 80)], true);
    if (!kind && !category && !keywords) return fail("CLARIFY_MISSING_TOPIC");
  }

  if (previous?.topic === topic) {
    // Only explicitly supplied filters replace prior values; unmatched same-topic filters are retained.
    const currentPriceKeys = Object.keys(filters).filter((key) => /^(?:minRentVnd|minRentInclusive|maxRentVnd|maxRentInclusive|targetRentVnd|minPriceVnd|minPriceInclusive|maxPriceVnd|maxPriceInclusive|targetPriceVnd|priceMode)$/.test(key));
    const mergedFilters = { ...previous.filters };
    if (currentPriceKeys.length) for (const key of Object.keys(mergedFilters)) if (/^(?:minRentVnd|minRentInclusive|maxRentVnd|maxRentInclusive|targetRentVnd|minPriceVnd|minPriceInclusive|maxPriceVnd|maxPriceInclusive|targetPriceVnd|priceMode)$/.test(key) && !(key in filters)) delete mergedFilters[key];
    if (("fromDate" in filters || "toDate" in filters) && !("ongoingOnly" in filters)) delete mergedFilters.ongoingOnly;
    for (const key of ["requiredAmenities", "preferredAmenities"] as const) {
      if (Array.isArray(previous.filters[key]) && Array.isArray(filters[key])) filters[key] = [...new Set([...(previous.filters[key] as Amenity[]), ...(filters[key] as Amenity[])])];
    }
    Object.assign(mergedFilters, filters);
    const mergedHard = new Set(previous.hard.filter((key) => key in mergedFilters));
    const mergedSoft = new Set(previous.soft.filter((key) => key in mergedFilters));
    for (const key of Object.keys(filters)) { mergedHard.delete(key); mergedSoft.delete(key); (hard.includes(key) ? mergedHard : mergedSoft).add(key); }
    if (mergedHard.has("campus") && campus && campusesFound.length > 1) return fail("CLARIFY_CONFLICTING_CAMPUS");
    return { intent: { version: 1, topic, filters: mergedFilters, hard: [...mergedHard], soft: [...mergedSoft] }, clarifyCode: "CLARIFY_MISSING_TOPIC" };
  }
  return { intent: { version: 1, topic, filters, hard, soft }, clarifyCode: "CLARIFY_MISSING_TOPIC" };
}

/** Parse a single clear search clause. `now` is an epoch timestamp in milliseconds (dates use Asia/Ho_Chi_Minh). */
export function parseIntent(text: string, now: number, previous?: Intent): Intent | null {
  return parseIntentResult(text, now, previous).intent;
}

function asText(value: unknown): string | null { return typeof value === "string" && value.trim() ? value.trim() : null; }
function asNumber(value: unknown): number | null { return typeof value === "number" && Number.isSafeInteger(value) ? value : null; }
function sanitizePublicText(value: string): string {
  return value.replace(/<[^>]*>/g, " ").replace(/\p{Cc}/gu, " ")
    .replace(/\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b/gi, "[ẩn]")
    .replace(/(?:\+?84|0)(?:[ .()-]*\d){8,10}/g, "[ẩn số điện thoại]")
    .replace(/\b\d{8,12}\b/g, "[ẩn mã cá nhân]").replace(/\s+/g, " ").trim().slice(0, 160);
}
function campusLabel(campus: Campus): string {
  return campus === "CS1_QUANG_TRUNG" ? "CS1 · Võ Oanh" : campus === "CS2_THU_DUC" ? "CS2 · Thủ Đức" : "CS3 · Tô Ký";
}
function campusFromRow(value: unknown): Campus | undefined {
  const text = normalize(String(value ?? ""));
  if (/(?:^|\b)cs1\b|co so (?:1|mot)|vo oanh/.test(text)) return "CS1_QUANG_TRUNG";
  if (/(?:^|\b)cs2\b|co so (?:2|hai)/.test(text)) return "CS2_THU_DUC";
  if (/(?:^|\b)cs3\b|co so (?:3|ba)|to ky/.test(text)) return "CS3_TO_KY";
  return undefined;
}
function parseArray(value: unknown): unknown[] { return Array.isArray(value) ? value : []; }
function dateOnly(value: string): string { return value.slice(0, 10); }
function dayMatches(day: string, filters: Record<string, unknown>): boolean {
  return !(typeof filters.fromDate === "string" && day < filters.fromDate) && !(typeof filters.toDate === "string" && day > filters.toDate);
}
function hasHard(intent: Intent, key: string): boolean { return intent.hard.includes(key); }
function hasKeyword(value: string, keywords: string[]): boolean { const normalized = normalize(value); return keywords.every((keyword) => normalized.includes(normalize(keyword))); }

function projectRow(intent: Intent, row: Record<string, unknown>, now: number): { item: Item; score: number; eligible: boolean } | null {
  if (!uuidPattern.test(String(row.id ?? ""))) return null;
  const f = intent.filters;
  const title = sanitizePublicText(asText(row.title) ?? "");
  if (!title || /\[ẩn/.test(title)) return null;
  const differences: Difference[] = [];
  let score = 0;
  const alternate = (key: string, matched: boolean, detail: Difference) => {
    if (matched) score += 1;
    else if (hasHard(intent, key)) return false;
    else if (intent.soft.includes(key)) differences.push(detail);
    return true;
  };

  if (intent.topic === "HOUSING_SEARCH") {
    if (row.status !== "OPEN" || !["ROOM_FOR_RENT", "LOOKING_FOR_ROOMMATE"].includes(String(row.type))) return null;
    const campus = campuses.includes(row.campus as Campus) ? row.campus as Campus : null;
    const price = asNumber(row.monthly_rent_vnd);
    const slots = asNumber(row.available_slots);
    if (!campus || price === null || price <= 0 || slots === null || slots <= 0) return null;
    if (f.campus && !alternate("campus", campus === f.campus, "CAMPUS")) return null;
    if (typeof f.location === "string") {
      const found = f.location.startsWith("campus:") ? campus === f.location.slice(7) : normalize(String(row.address_label ?? "")).includes(f.location);
      if (!alternate("location", found, "LOCATION")) return null;
    }
    if (f.minRentVnd !== undefined && (price < (f.minRentVnd as number) || (price === f.minRentVnd && f.minRentInclusive === false))) return null;
    if (f.maxRentVnd !== undefined && (price > (f.maxRentVnd as number) || (price === f.maxRentVnd && f.maxRentInclusive === false))) return null;
    if (f.targetRentVnd !== undefined) {
      const distance = Math.abs(price - (f.targetRentVnd as number)) / Math.max(1, f.targetRentVnd as number);
      score -= distance;
      if (distance > 0) differences.push("PRICE");
    }
    if (f.minSlots !== undefined && slots < (f.minSlots as number)) return null;
    if (f.type && !alternate("type", row.type === f.type, "TYPE")) return null;
    const listingAmenities = parseArray(row.amenities).filter((x): x is Amenity => typeof x === "string" && amenities.includes(x as Amenity));
    const required = (f.requiredAmenities as Amenity[] | undefined) ?? [];
    if (required.some((a) => !listingAmenities.includes(a))) return null;
    const preferred = (f.preferredAmenities as Amenity[] | undefined) ?? [];
    for (const a of preferred) if (listingAmenities.includes(a)) score += 1; else differences.push("AMENITY");
    const item: Item = { id: String(row.id), topic: intent.topic, title, matchType: differences.length ? "ALTERNATIVE" : "EXACT_MATCH", differences, priceVnd: price, campus, location: campusLabel(campus) };
    const kw = (f.keywords as string[] | undefined) ?? [];
    if (kw.length && !hasKeyword(title, kw)) { if (hasHard(intent, "keywords")) return null; if (intent.soft.includes("keywords")) { differences.push("KEYWORDS"); score -= 2; } }
    item.matchType = differences.length ? "ALTERNATIVE" : "EXACT_MATCH";
    return { item, score, eligible: true };
  }

  if (intent.topic === "EVENT_SEARCH") {
    if (!["PUBLISHED", "HAPPENING"].includes(String(row.status))) return null;
    const startAt = asText(row.start_at);
    const endAt = asText(row.end_at);
    const startMs = startAt ? Date.parse(startAt) : NaN;
    const endMs = endAt ? Date.parse(endAt) : NaN;
    if (!Number.isFinite(startMs) || !Number.isFinite(endMs) || endMs <= now || endMs <= startMs) return null;
    const effectiveOngoing = startMs <= now && now < endMs;
    if (row.status === "HAPPENING" && !effectiveOngoing) return null;
    if (f.ongoingOnly && !effectiveOngoing) return null;
    const campusValue = asText(row.campus);
    const campus = campusFromRow(campusValue);
    if (f.campus && !alternate("campus", campus === f.campus, "CAMPUS")) return null;
    if (typeof f.location === "string") {
      const found = f.location.startsWith("campus:") ? campus === f.location.slice(7) : normalize(String(row.location ?? "")).includes(f.location);
      if (!alternate("location", found, "LOCATION")) return null;
    }
    const day = dateOnly(new Date(startMs + 7 * 60 * 60 * 1000).toISOString());
    if ((f.fromDate || f.toDate) && !dayMatches(day, f)) {
      if (hasHard(intent, "fromDate") || hasHard(intent, "toDate")) return null;
      if (intent.soft.includes("fromDate") || intent.soft.includes("toDate")) differences.push("DATE");
    }
    const deadline = row.registration_deadline == null ? startMs : Date.parse(String(row.registration_deadline));
    const max = asNumber(row.max_participants);
    const current = asNumber(row.current_registered);
    const open = startMs > now && Number.isFinite(deadline) && deadline > now && max !== null && current !== null && (max === 0 || current < max);
    if (f.openRegistrationOnly && !open) return null;
    const category = asText(row.category);
    const item: Item = { id: String(row.id), topic: intent.topic, title, matchType: differences.length ? "ALTERNATIVE" : "EXACT_MATCH", differences, ...(campus ? { campus, location: campusLabel(campus) } : {}), startAt: new Date(startMs).toISOString(), endAt: new Date(endMs).toISOString(), registrationOpen: open, ...(category ? { category: sanitizePublicText(category) } : {}) };
    const kw = (f.keywords as string[] | undefined) ?? [];
    if (kw.length && !hasKeyword(`${title} ${category ?? ""}`, kw)) { if (hasHard(intent, "keywords")) return null; if (intent.soft.includes("keywords")) { differences.push("KEYWORDS"); score -= 2; } }
    item.matchType = differences.length ? "ALTERNATIVE" : "EXACT_MATCH";
    return { item, score, eligible: true };
  }

  if (intent.topic === "LOST_FOUND_SEARCH") {
    if (!(["LOST", "FOUND"].includes(String(row.kind))) || row.is_resolved !== false) return null;
    const location = sanitizePublicText(asText(row.location) ?? "");
    const description = sanitizePublicText(asText(row.description) ?? "");
    const category = sanitizePublicText(asText(row.category) ?? "");
    const searchable = `${title} ${description} ${location}`;
    const keywords = (f.keywords as string[] | undefined) ?? [];
    const matched = keywords.some((keyword) => hasKeyword(searchable, keyword.split(" ").filter((part) => part.length >= 3)));
    if (keywords.length && !matched) return null;
    if (f.kind && row.kind !== f.kind) return null;
    if (f.category && row.category !== f.category) return null;
    const item: Item = { id: String(row.id), topic: intent.topic, title, kind: String(row.kind), matchType: "EXACT_MATCH", differences: [], ...(location ? { location } : {}), ...(category ? { category } : {}) };
    return { item, score: matched ? 1 : 0, eligible: true };
  }

  if (row.status !== "AVAILABLE") return null;
  const subject = asText(row.subject);
  const condition = ["NEW", "GOOD", "USED"].includes(String(row.condition)) ? row.condition as BookCondition : null;
  const dealType = row.deal_type === "SALE" || row.deal_type === "EXCHANGE" ? row.deal_type : null;
  const price = row.price_vnd == null ? null : asNumber(row.price_vnd);
  if (!subject || !condition || !dealType || (dealType === "SALE" && (price === null || price <= 0)) || (dealType === "EXCHANGE" && price !== null)) return null;
  if (f.minPriceVnd !== undefined && (price === null || price < (f.minPriceVnd as number) || (price === f.minPriceVnd && f.minPriceInclusive === false))) return null;
  if (f.maxPriceVnd !== undefined && (price === null || price > (f.maxPriceVnd as number) || (price === f.maxPriceVnd && f.maxPriceInclusive === false))) return null;
  if (f.targetPriceVnd !== undefined) {
    if (price === null || price !== f.targetPriceVnd) differences.push("PRICE");
    score -= price === null ? 1 : Math.abs(price - (f.targetPriceVnd as number)) / Math.max(1, f.targetPriceVnd as number);
  }
  if (f.dealType && dealType !== f.dealType) return null;
  if (f.condition && !alternate("condition", condition === f.condition, "CONDITION")) return null;
  if (f.subject && !alternate("subject", normalize(subject) === normalize(String(f.subject)), "SUBJECT")) return null;
  const keywords = (f.keywords as string[] | undefined) ?? [];
  if (f.exactTitle === true && (keywords.length !== 1 || normalize(title) !== normalize(keywords[0]))) return null;
  if (keywords.length) {
    const titleMatch = hasKeyword(title, keywords);
    const subjectMatch = hasKeyword(subject, keywords);
    if (titleMatch) score += 2;
    else if (subjectMatch) { differences.push("KEYWORDS"); score += 1; }
    else if (hasHard(intent, "keywords")) return null;
    else if (intent.soft.includes("keywords")) { differences.push("KEYWORDS"); score -= 2; }
  }
  const item: Item = { id: String(row.id), topic: intent.topic, title, matchType: differences.length ? "ALTERNATIVE" : "EXACT_MATCH", differences, subject: sanitizePublicText(subject), dealType, condition, ...(price !== null ? { priceVnd: price } : {}) };
  return { item, score, eligible: true };
}

/** Validate, filter, project and stably rank raw database rows. */
export function search(intent: Intent, rows: readonly Record<string, unknown>[], now: number): Item[] {
  if (!isIntent(intent) || !Array.isArray(rows) || !Number.isFinite(now)) return [];
  const seen = new Set<string>();
  const candidates: Array<{ item: Item; score: number; index: number }> = [];
  rows.forEach((row, index) => {
    if (!row || typeof row !== "object" || Array.isArray(row)) return;
    const result = projectRow(intent, row, now);
    if (!result || seen.has(result.item.id)) return;
    seen.add(result.item.id);
    result.item.differences = [...new Set(result.item.differences)];
    result.item.matchType = result.item.differences.length ? "ALTERNATIVE" : "EXACT_MATCH";
    candidates.push({ item: result.item, score: result.score, index });
  });
  candidates.sort((a, b) => Number(a.item.matchType === "ALTERNATIVE") - Number(b.item.matchType === "ALTERNATIVE") || a.item.differences.length - b.item.differences.length || b.score - a.score || a.index - b.index);
  return candidates.slice(0, 5).map(({ item }) => item);
}
