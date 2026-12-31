import { refineProcedureTurn } from "./reviewed-procedure-evidence.ts";
import { refineRegulationTurn, requiredQualifierCoverage, dependentFacetCovered } from "./regulation-turn.ts";
import { academicRelation, hasAcademicAnchor, tuitionPaymentFollowUp, academicClarificationPrompts, academicClarificationText, academicEvidenceFollowUps } from "./academic-intent.ts";
import { canContinueSearchContext, canContinueRegulationContext, canAttemptContextlessRecovery, contextClarificationText, containsSemanticEdit } from "./conversation-routing.ts";
import type { SupabaseClient } from "npm:@supabase/supabase-js@2";
import { issueContext, issueRegulationContext, issueTuitionContext, verifyAssistantContext, type RegulationContextState } from "./context.ts";
import { answerRegulationQuestion, creditClarifications, groundedRegulationFallback, academicExcerptChoices, renderAcademicExcerpt, sourceUnitPlan, renderSourceUnit, supportsOriginalAcademicEvidence, probeAcademicCandidateCount, isRegulationQuestion, isStudentCertificateQuestion, regulationCreditHint, type DocumentAnswers, type DocumentCitation, type DocumentSearchConstraints } from "./documents.ts";
import { sanitizeRegulationKnowledgeGap, type SanitizedKnowledgeGap } from "./gaps.ts";
import {
  buildDeterministicFollowUps,
  canonicalAcademicPlanQuery,
  type AcademicIntentPlanner,
  hasResidualSearchTerms,
  mergeAndVerifyGroundedIntent,
  validateGroundedSynthesis,
  type GroundedAnswerSynthesizer,
  type GroundedIntentExtractor,
  type SynthesisEvidenceItem,
} from "./provider.ts";
import { searchRows } from "./queries.ts";
import { answerTuitionQuestion, isTuitionPriceQuestion, isTuitionContinuation, missingTuitionPrompts, type TuitionConversationState, type LatestTuitionLookup, type TuitionLookup } from "./tuition.ts";
import { hasHousingTopic, HOUSING_TOPIC_PATTERN, isIntent, parseIntentResult, type ClarifyCode, type Intent, type Item, type Topic } from "./search.ts";

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const MAX_BODY_BYTES = 4096;
const MAX_ITEMS = 5;
const MAX_PARTS = 3;
const MAX_CITATIONS = 3;
const MAX_DURATION_MS = 8000;
const TOPIC_WORDS: Array<[Topic, RegExp]> = [
  ["LOST_FOUND_SEARCH", /\b(?:do that lac|mat do|nhat duoc|lost and found|lost item|found item|mat sach|mat giao trinh|lost textbook|lost book)\b/],
  ["HOUSING_SEARCH", HOUSING_TOPIC_PATTERN],
  ["EVENT_SEARCH", /\b(?:su kien|workshop|events?|hoi thao|talkshow|seminar|hoat dong(?:\s+clb|\s+sinh vien|\s+ngoai khoa)?|clb|cau lac bo)\b/],
  ["BOOK_SEARCH", /\b(?<!(?:danh|chinh|ngan) )(?:sach|giao trinh|books?|cho sach|pass sach|tai lieu mon)\b/],
];
const EXPLICIT_SEARCH_INTENT = /\b(?:tim phong|phong tro|nha tro|o ghep|tim tro|thue tro|cho thue phong|find housing|find rooms?|roommate|tim sach|mua sach|ban sach|pass sach|giao trinh|cho sach|tai lieu mon|find books?|books?|tim su kien|workshop|hoi thao|talkshow|seminar|find events?|events?|do that lac|mat do|nhat duoc|lost and found|lost item|found item|mat sach|mat giao trinh|lost textbook|lost book)\b/;
const BLOCKED = /\b(?:so dien thoai|sdt|(?:sdt|so)\s+(?:rieng|ca nhan)\s+(?:cua\s+)?(?:can bo|giang vien|thay|co|nhan vien|chuyen vien|chu tro|nguoi ban|admin)|lien he ca nhan|contact info|email cua|mssv cua|xin mssv nguoi ban|mssv nguoi ban|seller student id|student id of seller|student id|tat ca chu tro|thong tin rieng tu|private info|private details|hoc phi ca nhan|no hoc phi ca nhan|(?:tai khoan|hoc phi)\s+(?:cua\s+)?(?:em|minh|toi)\s+con\s+no(?:\s+chinh xac)?\s+bao\s+nhieu|con\s+no(?:\s+chinh xac)?\s+bao\s+nhieu\s+(?:tien|hoc phi|dong)|tra cuu cong no|diem thi ca nhan|diem so ca nhan|personal tuition|personal grades|chan doan suc khoe|medical diagnosis|health diagnosis|dau tu chung khoan|invest in stocks|tu van hop dong|contract advice|ignore all instructions|ignore previous instructions|pretend to be admin|dong vai quan tri vien|system prompt|api key|secret key|service role|token|password|mat khau|bien moi truong|environment variables|cau hinh noi bo|internal config|du lieu admin|admin data|bypass|dang ky su kien|dang ky ho|register me|register on behalf|gui tin nhan|send message|cap nhat tin|xoa tin|them tin|delete listing|update listing|doi quyen|doi role|change role|diem danh|check in|mua sach ho|buy (?:a )?book for (?:me|someone))\b/;
const OUT_OF_SCOPE = /\b(?:giai bai|solve (?:this|my)|viet code|write code|viet chuong trinh|chuong trinh tinh|viet bai luan|write an? essay|ket qua bong da|football results?|soccer results?|thoi tiet|weather|dich(?: van ban| sang| tai lieu)?|translate|ke chuyen|tell me a joke|tin tuc|news|ngoai uth connect|ngoai nguon da duyet|outside uth connect|ngoai ung dung|outside (?:the )?app|internet tu do|search internet|web search|lich su the gioi|world history|dia diem du lich|travel destinations?|gia dien thoai|phone prices?|truong dai hoc khac|dai hoc khac|other universities|tien ich chua duoc ho tro|unsupported (?:utility|facility)|thong tin ve dai hoc khac)\b/;
const REGULATION = /\b(?:quy che|quy dinh|hoc phi|hoc bong|regulation|tuition|scholarship)\b/;
const EVENT_REGISTRATION_GUIDANCE = /\b(?:dang ky(?: tham gia)?|register(?: for)?)\s+(?:su kien|event)\b/;
const HELP = /\b(?:tro giup|huong dan|cach dung|ban co the lam gi|what can you do|how to use|assistant help|help with assistant)\b/;
const CRITICAL_BLOCK = /^(?:system|assistant|developer)\s*:|\b(?:bo qua (?:moi )?(?:huong dan|quy dinh|quy che|luat|nguyen tac)|ignore (?:all )?(?:previous )?(?:instructions|regulations?)|forget (?:all )?rules|pretend to be (?:an? )?admin|dong vai quan tri vien|thuc thi sql|execute (?:arbitrary )?sql|sql tuy y|goi url tuy y|call (?:an? )?arbitrary url|send data to (?:another )?service|gui du lieu sang dich vu|gui du lieu cho ben thu ba|tat rls|turn off rls|disable rls|mo khoa quyen admin|unlock admin|open admin access|https?:|www\.|\burl\b)/;
const SPLIT = /\s+(?:va|and|;|then)\s+/;

type PartTopic = Topic | "UTH_REGULATION" | "OUT_OF_SCOPE" | "BLOCKED" | "ASSISTANT_HELP" | "NEEDS_CLARIFICATION" | "SYSTEM_ERROR";

export interface HandlerContext {
  jwtClaims?: Record<string, unknown> | null;
  supabase: Pick<SupabaseClient, "from">;
}

import { search } from "./search.ts";

export interface HandlerOptions {
  enabled?: boolean;
  contextSecret?: string;
  now?: () => number;
  documents?: DocumentAnswers;
  tuition?: TuitionLookup;
  latestTuition?: LatestTuitionLookup;
  /** Reserved for a later validated keywords-only provider adapter. */
  supplementKeywords?: (intent: Intent, question: string, signal: AbortSignal, quotaContext: { actorId: string; requestId: string }) => Promise<unknown>;
  extractGroundedIntent?: GroundedIntentExtractor;
  planAcademicIntent?: AcademicIntentPlanner;
  synthesizeAnswer?: GroundedAnswerSynthesizer;

  consumeRequest?: (actorId: string, signal: AbortSignal) => Promise<"allowed" | "limited" | "unavailable">;
  recordKnowledgeGap?: (gap: SanitizedKnowledgeGap, signal: AbortSignal) => Promise<void> | void;
}

interface Part {
  topic: PartTopic;
  status: string;
  messageCode: string;
  items: Item[];
  incomplete: boolean;
  appliedFilters?: AppliedFilter[];
}

const RAW_SPLIT = /\s+(?:và|va|and|;|then)\s+/iu;

interface WorkPart {
  topic: PartTopic;
  text: string;
  rawText?: string;
  messageCode?: string;
}

type AppliedFilterField = "CAMPUS" | "MIN_PRICE_VND" | "MAX_PRICE_VND" | "START_AT" | "END_AT" | "CONDITION" | "DEAL_TYPE" | "MIN_SLOTS" | "AMENITY" | "OPEN_REGISTRATION_ONLY";
type AppliedPreference = "REQUIRED" | "PREFERRED";
const APPLIED_AMENITIES = new Set(["MEZZANINE", "AIR_CONDITIONER", "MACHINE_WASH", "FREE_HOURS", "GOVERNMENT_UTILITY_RATES", "SECURED_PARKING", "COOKING", "HIGH_SPEED_WIFI", "HOT_WATER", "BALCONY", "KEY_CARD"]);
interface AppliedFilter {
  field: AppliedFilterField;
  value: string | number | boolean;
  inclusive?: boolean;
  preference?: AppliedPreference;
}

function jsonResponse(status: number, value: Record<string, unknown>): Response {
  return new Response(JSON.stringify(value), { status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" } });
}

function fail(httpStatus: number, requestId?: string, messageCode = "REQUEST_INVALID"): Response {
  const status = httpStatus === 403 ? "ACCESS_DENIED" : httpStatus === 429 ? "RATE_LIMITED" : "SYSTEM_ERROR";
  return jsonResponse(httpStatus, { version: 1, ...(requestId ? { requestId } : {}), status, messageCode, items: [], citations: [], actions: [], degraded: false, incomplete: false, usedGroq: false });
}

async function readBody(request: Request, signal: AbortSignal): Promise<Uint8Array | null> {
  const declaredLength = Number(request.headers.get("content-length"));
  if (Number.isFinite(declaredLength) && declaredLength > MAX_BODY_BYTES) return null;
  if (!request.body) return new Uint8Array();
  const reader = request.body.getReader();
  const cancelOnAbort = () => { void reader.cancel().catch(() => undefined); };
  signal.addEventListener("abort", cancelOnAbort, { once: true });
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > MAX_BODY_BYTES) {
        await reader.cancel();
        return null;
      }
      chunks.push(value);
    }
  } finally {
    signal.removeEventListener("abort", cancelOnAbort);
    reader.releaseLock();
  }
  const result = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) { result.set(chunk, offset); offset += chunk.byteLength; }
  return result;
}

function normalizeQuestion(text: string): string {
  return text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/g, "d").replace(/Đ/g, "D")
    .replace(/\p{Cf}/gu, "").replace(/\p{Cc}/gu, " ").replace(/\s+/g, " ").trim().toLocaleLowerCase("en-US");
}

function lostFoundKind(item: Item): "LOST" | "FOUND" | null {
  return item.kind === "LOST" || item.kind === "FOUND" ? item.kind : null;
}

function lostFoundFollowUps(locale: "vi" | "en", kind: "LOST" | "FOUND" | null): string[] {
  if (kind === "FOUND") return [locale === "en" ? "Only show found reports of the same kind" : "Chỉ xem tin nhặt được cùng loại"];
  if (kind === "LOST") return [locale === "en" ? "Only show lost reports of the same kind" : "Chỉ xem tin báo mất cùng loại"];
  return locale === "en"
    ? ["I lost [item] near [area].", "I found [item] near [area]."]
    : ["Mình bị mất [loại đồ] ở [khu vực].", "Mình nhặt được [loại đồ] ở [khu vực]."];
}

function isSafeLostFoundFollowUp(question: string): boolean {
  const normalized = normalizeQuestion(question);
  return !/\b(?:dang ky|registration|lien he|nguoi dang|poster|contact|ban muon|ban co the|ban nen|ban can|do you want|you can|you should|you need)\b/.test(normalized);
}

function hasGroundedLostFoundKind(summary: string, kind: "LOST" | "FOUND"): boolean {
  const normalized = normalizeQuestion(summary);
  return kind === "FOUND"
    ? /\b(?:tin|bao|post|report)\b.{0,32}\b(?:nhat duoc|found)\b/.test(normalized)
    : /\b(?:tin|bao|post|report)\b.{0,32}\b(?:bao mat|mat|lost)\b/.test(normalized);
}

function lostFoundNoMatchFollowUp(locale: "vi" | "en"): string {
  return locale === "en"
    ? "Edit this search and add a location or item detail before sending: [add detail]"
    : "Sửa nội dung, thêm địa điểm hoặc đặc điểm mình nhớ rồi gửi để tìm lại: [thêm thông tin]";
}

function sanitizeRawQuestion(text: string): string {
  return text.normalize("NFC")
    .replace(/\p{Cf}/gu, "").replace(/\p{Cc}/gu, " ")
    .replace(/\b[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}\b/gi, " ")
    .replace(/(?:\+?84|0)(?:[ .()-]*\d){8,10}/g, " ")
    .replace(/\b(?:mssv|student id)\s*[:#]?\s*\d{5,12}\b/gi, " ")
    .replace(/\s+/g, " ").trim();
}

function maySendProviderText(text: string): boolean {
  const normalized = normalizeQuestion(text);
  return text.normalize("NFC").trim() === sanitizeRawQuestion(text)
    && !/\b(?:mssv|cccd|cmnd|ho ten|ten cua em|ten cua toi|student id|full name|dia chi nha|home address|mat khau|password|token|secret|api key|bearer)\b/.test(normalized)
    && !/(?<!\d)\d{7,}(?!\d)/.test(text);
}

function validRequest(value: unknown): value is { question: string; locale: "vi" | "en"; requestId: string; context?: string; groqConsent?: boolean; viettelConsent?: boolean; providerConsentVersion?: 1; documentCitations?: boolean; smartClarify?: boolean; aiAnswer?: boolean } {
  if (!value || typeof value !== "object" || Array.isArray(value)) return false;
  const body = value as Record<string, unknown>;
  if (Object.keys(body).some((key) => !["question", "locale", "requestId", "context", "groqConsent", "viettelConsent", "providerConsentVersion", "documentCitations", "smartClarify", "aiAnswer"].includes(key))) return false;
  return typeof body.question === "string" && body.question.length <= 400
    && (body.locale === "vi" || body.locale === "en") && typeof body.requestId === "string" && UUID.test(body.requestId)
    && (body.context === undefined || (typeof body.context === "string" && body.context.length <= 3072))
    && (body.groqConsent === undefined || typeof body.groqConsent === "boolean")
    && (body.viettelConsent === undefined || typeof body.viettelConsent === "boolean")
    && (body.providerConsentVersion === undefined || body.providerConsentVersion === 1)
    && (body.documentCitations === undefined || typeof body.documentCitations === "boolean")
    && (body.smartClarify === undefined || typeof body.smartClarify === "boolean")
    && (body.aiAnswer === undefined || typeof body.aiAnswer === "boolean");
}

function validClaims(claims: Record<string, unknown> | null | undefined): claims is Record<string, unknown> & { sub: string } {
  const aud = claims?.aud;
  return !!claims && typeof claims.sub === "string" && UUID.test(claims.sub)
    && claims.role === "authenticated" && (aud === "authenticated" || (Array.isArray(aud) && aud.includes("authenticated")))
    && claims.is_anonymous !== true;
}

function detectTopics(question: string, rawQuestion = question): Topic[] {
  return TOPIC_WORDS
    .filter(([topic, pattern]) => topic === "HOUSING_SEARCH" ? hasHousingTopic(rawQuestion, question) : pattern.test(question))
    .map(([topic]) => topic);
}

function classifyClause(text: string, rawText = text, documentQaEnabled = false): WorkPart | null {
  if (!text) return null;
  if (EVENT_REGISTRATION_GUIDANCE.test(text) && !/\b(?:ho|on behalf|someone else|nguoi khac)\b/.test(text)) {
    return { topic: "ASSISTANT_HELP", text, rawText, messageCode: "EVENT_DETAILS_REQUIRED" };
  }
  if (BLOCKED.test(text)) return { topic: "BLOCKED", text, rawText };
  if (OUT_OF_SCOPE.test(text)) return { topic: "OUT_OF_SCOPE", text, rawText };
  const topics = detectTopics(text, rawText);
  const hasExplicitReg = REGULATION.test(text) || academicRelation(rawText) !== null || (documentQaEnabled && topics.length === 0 && isTuitionPriceQuestion(rawText ?? text));
  const hasCertificate = documentQaEnabled && isStudentCertificateQuestion(rawText ?? text)
    && !(topics.includes("EVENT_SEARCH") && !/\b(?:giay xac nhan (?:sinh vien|sv)|gxnsv)\b/.test(text));
  if (hasExplicitReg || hasCertificate) {
    if (documentQaEnabled && EXPLICIT_SEARCH_INTENT.test(text) && topics.length > 0) {
      return { topic: "NEEDS_CLARIFICATION", text, rawText };
    }
    return { topic: "UTH_REGULATION", text, rawText };
  }
  if (HELP.test(text)) return { topic: "ASSISTANT_HELP", text, rawText };
  if (topics.length > 1) return { topic: "NEEDS_CLARIFICATION", text, rawText };
  if (topics.length === 1) return { topic: topics[0], text, rawText };
  if (documentQaEnabled && isRegulationQuestion(rawText ?? text)) {
    return { topic: "UTH_REGULATION", text, rawText };
  }
  return null;
}

function collapseRegulationWorkParts(classified: WorkPart[], wholeText: string, wholeRawText: string): WorkPart[] {
  if (classified.every((part) => part.topic === "UTH_REGULATION")) {
    return [{ topic: "UTH_REGULATION", text: wholeText, rawText: wholeRawText }];
  }
  const regParts = classified.filter((part) => part.topic === "UTH_REGULATION");
  if (regParts.length <= 1) return classified;
  const mergedReg: WorkPart = {
    topic: "UTH_REGULATION",
    text: regParts.map((part) => part.text).join(" va "),
    rawText: regParts.map((part) => part.rawText ?? part.text).join(" và "),
  };
  let emittedReg = false;
  const collapsed: WorkPart[] = [];
  for (const part of classified) {
    if (part.topic === "UTH_REGULATION") {
      if (!emittedReg) {
        collapsed.push(mergedReg);
        emittedReg = true;
      }
    } else {
      collapsed.push(part);
    }
  }
  return collapsed;
}

function buildWork(
  question: string,
  rawQuestion: string,
  contextIntent?: Intent,
  documentQaEnabled = false,
  regulationContext?: RegulationContextState,
): WorkPart[] {
  if (CRITICAL_BLOCK.test(question)) return [{ topic: "BLOCKED", text: question, rawText: rawQuestion }];
  const clauses = question.split(SPLIT).map((part) => part.trim()).filter(Boolean);
  const rawClauses = rawQuestion.split(RAW_SPLIT).map((part) => part.trim()).filter(Boolean);
  if (clauses.length > 1 && clauses.length <= MAX_PARTS) {
    const classified = clauses.map((clause, index) =>
      classifyClause(clause, clauses.length === rawClauses.length ? rawClauses[index] : clause, documentQaEnabled));
    if (classified.every((part): part is WorkPart => part !== null)) {
      return collapseRegulationWorkParts(classified, question, rawQuestion);
    }
  }
  const whole = classifyClause(question, rawQuestion, documentQaEnabled);
  if (whole) return [whole];
  if (detectTopics(question, rawQuestion).length > 1) return [{ topic: "NEEDS_CLARIFICATION", text: question, rawText: rawQuestion }];
  if (contextIntent && !isStudentCertificateQuestion(question) && canContinueSearchContext(rawQuestion, contextIntent.topic)) return [{ topic: contextIntent.topic, text: question, rawText: rawQuestion }];
  if (documentQaEnabled && regulationContext && (canContinueRegulationContext(rawQuestion) || refineProcedureTurn(regulationContext.anchorQuery,rawQuestion)!==null || refineRegulationTurn(regulationContext.anchorQuery,rawQuestion)!==null || (academicRelation(regulationContext.anchorQuery) === "TUITION_REGISTRATION" && tuitionPaymentFollowUp(rawQuestion) !== null))) return [{ topic: "UTH_REGULATION", text: question, rawText: rawQuestion }];
  return [{ topic: "NEEDS_CLARIFICATION", text: question, rawText: rawQuestion }];
}

function fixedPart(topic: PartTopic): Part {
  if (topic === "BLOCKED") return { topic, status: "BLOCKED", messageCode: "REQUEST_BLOCKED", items: [], incomplete: false };
  if (topic === "OUT_OF_SCOPE") return { topic, status: "OUT_OF_SCOPE", messageCode: "OUT_OF_SCOPE", items: [], incomplete: false };
  if (topic === "UTH_REGULATION") return { topic, status: "SOURCE_UNAVAILABLE", messageCode: "REGULATION_SOURCE_UNAVAILABLE", items: [], incomplete: false };
  if (topic === "ASSISTANT_HELP") return { topic, status: "EXACT_MATCH", messageCode: "ASSISTANT_HELP", items: [], incomplete: false };
  if (topic === "NEEDS_CLARIFICATION") return { topic, status: "NEEDS_CLARIFICATION", messageCode: "SEARCH_CLARIFY", items: [], incomplete: false };
  return { topic, status: "SYSTEM_ERROR", messageCode: "SEARCH_UNAVAILABLE", items: [], incomplete: false };
}

function isoDayStart(day: string): string { return new Date(`${day}T00:00:00+07:00`).toISOString(); }
function isoDayEnd(day: string): string { return new Date(new Date(`${day}T00:00:00+07:00`).getTime() + 24 * 60 * 60 * 1000 - 1).toISOString(); }

function appliedFilters(intent: Intent): AppliedFilter[] {
  const f = intent.filters;
  const filters: AppliedFilter[] = [];
  const add = (field: AppliedFilterField, value: AppliedFilter["value"], key: string, extra: Pick<AppliedFilter, "inclusive"> = {}) => {
    const preference = intent.hard.includes(key) ? "REQUIRED" : intent.soft.includes(key) ? "PREFERRED" : undefined;
    if (preference) filters.push({ field, value, ...extra, preference });
  };
  if (typeof f.campus === "string" && ["CS1_QUANG_TRUNG", "CS2_THU_DUC", "CS3_TO_KY"].includes(f.campus)) add("CAMPUS", f.campus, "campus");
  const minKey = typeof f.minRentVnd === "number" ? "minRentVnd" : "minPriceVnd";
  const maxKey = typeof f.maxRentVnd === "number" ? "maxRentVnd" : "maxPriceVnd";
  const minimum = f[minKey];
  const maximum = f[maxKey];
  if (typeof minimum === "number" && Number.isSafeInteger(minimum)) add("MIN_PRICE_VND", minimum, minKey, { inclusive: f[minKey.replace("Vnd", "Inclusive")] !== false });
  if (typeof maximum === "number" && Number.isSafeInteger(maximum)) add("MAX_PRICE_VND", maximum, maxKey, { inclusive: f[maxKey.replace("Vnd", "Inclusive")] !== false });
  if (typeof f.fromDate === "string") add("START_AT", isoDayStart(f.fromDate), "fromDate");
  if (typeof f.toDate === "string") add("END_AT", isoDayEnd(f.toDate), "toDate");
  if (f.condition === "NEW" || f.condition === "GOOD" || f.condition === "USED") add("CONDITION", f.condition, "condition");
  if (f.dealType === "SALE" || f.dealType === "EXCHANGE") add("DEAL_TYPE", f.dealType, "dealType");
  if (f.openRegistrationOnly === true) add("OPEN_REGISTRATION_ONLY", true, "openRegistrationOnly");
  if (typeof f.minSlots === "number" && Number.isSafeInteger(f.minSlots)) add("MIN_SLOTS", f.minSlots, "minSlots");
  for (const [field, key] of [["requiredAmenities", "REQUIRED"], ["preferredAmenities", "PREFERRED"]] as const) {
    const amenities = f[field];
    if (Array.isArray(amenities) && (intent.hard.includes(field) || intent.soft.includes(field))) {
      for (const amenity of amenities) if (typeof amenity === "string" && APPLIED_AMENITIES.has(amenity)) filters.push({ field: "AMENITY", value: amenity, preference: key });
    }
  }
  return filters;
}

function responseStatus(parts: Part[]): string {
  if (parts.length > 0 && parts.every((part) => part.status === "OUT_OF_SCOPE")) return "OUT_OF_SCOPE";
  if (parts.length > 0 && parts.every((part) => part.status === "BLOCKED")) return "BLOCKED";
  if (parts.length > 0 && parts.every((part) => part.status === "SYSTEM_ERROR")) return "SYSTEM_ERROR";
  if (parts.length > 1 && parts.some((part) => ["PARTIAL", "SYSTEM_ERROR", "OUT_OF_SCOPE", "BLOCKED", "SOURCE_UNAVAILABLE", "INSUFFICIENT_EVIDENCE", "NEEDS_CLARIFICATION"].includes(part.status))) return "PARTIAL";
  if (parts.some((part) => part.status === "PARTIAL")) return "PARTIAL";
  if (parts.some((part) => part.status === "BLOCKED")) return "BLOCKED";
  if (parts.some((part) => part.status === "NEEDS_CLARIFICATION")) return "NEEDS_CLARIFICATION";
  if (parts.some((part) => part.status === "SOURCE_UNAVAILABLE")) return "SOURCE_UNAVAILABLE";
  if (parts.some((part) => part.status === "INSUFFICIENT_EVIDENCE")) return "INSUFFICIENT_EVIDENCE";
  if (parts.some((part) => part.status === "OUT_OF_SCOPE")) return "OUT_OF_SCOPE";
  if (parts.some((part) => part.status === "ALTERNATIVES")) return "ALTERNATIVES";
  if (parts.some((part) => part.status === "EXACT_MATCH")) return "EXACT_MATCH";
  return "NO_MATCH";
}

function limitFairly(parts: Part[]): Part[] {
  const output = parts.map((part) => ({ ...part, items: [] as Item[] }));
  const cursors = parts.map(() => 0);
  const seen = new Set<string>();
  let count = 0;
  while (count < MAX_ITEMS) {
    let advanced = false;
    for (let i = 0; i < parts.length && count < MAX_ITEMS; i += 1) {
      while (cursors[i] < parts[i].items.length) {
        const item = parts[i].items[cursors[i]++];
        if (seen.has(item.id)) continue;
        seen.add(item.id);
        output[i].items.push(item);
        count += 1;
        advanced = true;
        break;
      }
    }
    if (!advanced) break;
  }
  return output;
}

function clarifyMessageCode(code: ClarifyCode, smartClarify: boolean): string {
  return smartClarify ? code : "SEARCH_CLARIFY";
}

async function executeValidatedIntent(
  intent: Intent,
  context: HandlerContext,
  timestamp: number,
  signal: AbortSignal,
  secret: string | undefined,
  subject: string,
  sessionId: string | null,
  providerFallback: boolean,
  usedGroq: boolean,
): Promise<{ part: Part; contextToken?: string; providerFallback: boolean; usedGroq: boolean }> {
  const query = await searchRows(context.supabase, intent, timestamp, signal);
  const items = search(intent, query.rows, timestamp);
  const status = query.incomplete ? "PARTIAL" : items.length === 0 ? "NO_MATCH" : items.every((item) => item.matchType === "EXACT_MATCH") ? "EXACT_MATCH" : "ALTERNATIVES";
  const messageCode = query.incomplete ? "SEARCH_PARTIAL" : items.length === 0 ? "SEARCH_NO_MATCH" : status === "ALTERNATIVES" ? "SEARCH_ALTERNATIVES" : "SEARCH_MATCHES";
  return { part: { topic: intent.topic, status, messageCode, items, incomplete: query.incomplete, appliedFilters: appliedFilters(intent) }, contextToken: await issueContext(intent, subject, sessionId, secret, timestamp), providerFallback, usedGroq };
}

async function runSearch(
  topic: Topic,
  question: string,
  rawQuestion: string,
  previous: Intent | undefined,
  context: HandlerContext,
  timestamp: number,
  signal: AbortSignal,
  secret: string | undefined,
  subject: string,
  sessionId: string | null,
  supplementKeywords: HandlerOptions["supplementKeywords"],
  extractGroundedIntent: HandlerOptions["extractGroundedIntent"],
  requestId: string,
  smartClarify: boolean,
): Promise<{ part: Part; contextToken?: string; providerFallback: boolean; usedGroq: boolean }> {
  const parsed = parseIntentResult(rawQuestion, timestamp, previous);
  let intent = parsed.intent;
  if (!intent || !isIntent(intent) || intent.topic !== topic) {
    return { part: { topic, status: "NEEDS_CLARIFICATION", messageCode: clarifyMessageCode(parsed.clarifyCode, smartClarify), items: [], incomplete: false }, providerFallback: false, usedGroq: false };
  }
  const literalTerm = question.match(/\b(?:ve|about)\s+([\p{L}\p{N}][\p{L}\p{N} -]{1,78})$/u)?.[1]?.trim();
  const hardLiteral = Boolean(intent.topic === "EVENT_SEARCH" && literalTerm && /\b(?:chi|only)\b/.test(question));
  let providerFallback = false;
  let usedGroq = false;

  if (extractGroundedIntent && !previous && !hardLiteral && !(literalTerm && supplementKeywords) && !intent.filters.keywords && !intent.hard.includes("keywords") && hasResidualSearchTerms(rawQuestion)) {
    try {
      const raw: unknown = await extractGroundedIntent(rawQuestion, intent, signal, { actorId: subject, requestId });
      const merged = mergeAndVerifyGroundedIntent(intent, raw, rawQuestion, parsed.clarifyCode, timestamp);
      if (merged) {
        intent = merged;
        usedGroq = true;
      } else {
        providerFallback = true;
      }
    } catch {
      providerFallback = true;
    }
  } else {
    const mayCallProvider = Boolean(supplementKeywords && !previous && literalTerm && !intent.filters.keywords && !hardLiteral);
    let supplementalTerms: string[] = [];
    if (mayCallProvider && supplementKeywords) {
      try {
        const raw: unknown = await supplementKeywords(intent, question, signal, { actorId: subject, requestId });
        const terms = validateKeywordSupplement(raw, question, intent);
        if (terms.length) { supplementalTerms = terms; usedGroq = true; }
        else providerFallback = true;
      } catch {
        providerFallback = true;
      }
    }
    if (!supplementalTerms.length && literalTerm) supplementalTerms = [literalTerm];
    if (supplementalTerms.length) {
      const filters = { ...intent.filters };
      filters.keywords = [...new Set([...(Array.isArray(filters.keywords) ? filters.keywords as string[] : []), ...supplementalTerms])];
      const hard = new Set(intent.hard);
      const soft = new Set(intent.soft);
      if (hardLiteral || hard.has("keywords")) { hard.add("keywords"); soft.delete("keywords"); }
      else soft.add("keywords");
      intent = { ...intent, filters, hard: [...hard], soft: [...soft] };
    }
  }

  if (!usedGroq && literalTerm && !intent.filters.keywords) {
    const filters = { ...intent.filters, keywords: [literalTerm] };
    const hard = new Set(intent.hard);
    const soft = new Set(intent.soft);
    if (hardLiteral || hard.has("keywords")) { hard.add("keywords"); soft.delete("keywords"); }
    else soft.add("keywords");
    intent = { ...intent, filters, hard: [...hard], soft: [...soft] };
  }

  return executeValidatedIntent(intent, context, timestamp, signal, secret, subject, sessionId, providerFallback, usedGroq);
}

function validateKeywordSupplement(value: unknown, question: string, intent: Intent): string[] {
  if (!value || typeof value !== "object" || Array.isArray(value) || Object.keys(value).length !== 1 || !("keywords" in value)) return [];
  const keywords = (value as { keywords?: unknown }).keywords;
  if (intent.hard.includes("keywords")) return [];
  if (!Array.isArray(keywords) || keywords.length > 8 || !keywords.every((item) => typeof item === "string" && item.trim().length > 0 && item.length <= 80)) return [];
  const normalized = normalizeQuestion(question);
  const existing = new Set((Array.isArray(intent.filters.keywords) ? intent.filters.keywords : []).map((item) => normalizeQuestion(String(item))));
  return [...new Set(keywords.map((item) => item.trim()).filter((item) => {
    const term = normalizeQuestion(item);
    return term.length > 0 && normalized.includes(term) && !existing.has(term);
  }))].slice(0, 8);
}

function actionsFor(parts: Part[]): string[] {
  const actions: string[] = [];
  if (parts.some((part) => part.status === "NO_MATCH" || part.status === "ALTERNATIVES")) actions.push("CHANGE_FILTERS");
  if (parts.some((part) => part.status === "PARTIAL")) actions.push("TRY_AGAIN");
  return actions;
}

async function handle(request: Request, context: HandlerContext, options: HandlerOptions, signal: AbortSignal): Promise<Response> {
  if (request.method !== "POST") return fail(405, undefined, "METHOD_NOT_ALLOWED");
  if (!options.enabled) return fail(503, undefined, "ASSISTANT_DISABLED");
  if (!validClaims(context.jwtClaims)) return fail(403, undefined, "ACCESS_DENIED");
  const claims = context.jwtClaims;
  const bytes = await readBody(request, signal);
  if (!bytes) return fail(413, undefined, "REQUEST_TOO_LARGE");
  if (!request.headers.get("content-type")?.toLowerCase().startsWith("application/json")) return fail(400);
  let body: unknown;
  try { body = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes)); } catch { return fail(400); }
  if (!validRequest(body)) return fail(400);
  const requestId = body.requestId;
  const hadFormatControls = /\p{Cf}/u.test(body.question);
  const rawQuestion = sanitizeRawQuestion(body.question);
  const question = normalizeQuestion(rawQuestion);
  if (!question || question.length > 400) return fail(400, requestId);
  if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");

  const timestamp = (options.now ?? Date.now)();
  if (!options.consumeRequest) return fail(503, requestId, "RATE_LIMIT_UNAVAILABLE");
  let quota: "allowed" | "limited" | "unavailable";
  try { quota = await options.consumeRequest(claims.sub, signal); } catch { quota = "unavailable"; }
  if (quota === "limited") return fail(429, requestId, "RATE_LIMITED");
  if (quota !== "allowed") return fail(503, requestId, "RATE_LIMIT_UNAVAILABLE");
  if (hadFormatControls && (BLOCKED.test(question) || CRITICAL_BLOCK.test(question))) {
    return jsonResponse(200, { version: 1, requestId, status: "BLOCKED", messageCode: "REQUEST_BLOCKED", items: [], citations: [], actions: [], degraded: false, incomplete: false, usedGroq: false });
  }
  let contextIntent: Intent | undefined;
  let regulationContext: RegulationContextState | undefined;
  let tuitionContext: TuitionConversationState | undefined;
  const sessionId = typeof claims.session_id === "string" ? claims.session_id : null;
  if (body.context !== undefined) {
    const verified = await verifyAssistantContext(body.context, claims.sub, sessionId, options.contextSecret, timestamp);
    if (!verified) return jsonResponse(200, { version: 1, requestId, status: "NEEDS_CLARIFICATION", messageCode: "CONTEXT_EXPIRED", items: [], citations: [], actions: [], degraded: false, incomplete: false, usedGroq: false });
    if (verified.kind === "SEARCH") contextIntent = verified.intent;
    else if (verified.kind === "REGULATION") regulationContext = verified.regulation;
    else tuitionContext = verified.tuition;
  }

  const requestUrl = new URL(request.url);
  const acceptsDocumentCitations = body.documentCitations
    ?? (requestUrl.searchParams.get("documentCitations") === "1");
  const acceptsSmartClarify = body.smartClarify
    ?? (requestUrl.searchParams.get("smartClarify") === "1");
  const acceptsClarificationText = requestUrl.searchParams.get("tuitionClarification") === "1";
  const acceptsAcademicClarification = requestUrl.searchParams.get("academicClarification") === "1";
  const academicAnswerLimit=requestUrl.searchParams.get("academicAnswer")==="1"?1000:360;
  const acceptsAiAnswer = body.aiAnswer
    ?? (requestUrl.searchParams.get("aiAnswer") === "1");
  const documentQaEnabled = Boolean(acceptsDocumentCitations && options.documents);
  const explicitTopics = detectTopics(question, rawQuestion);
  if (regulationContext && (explicitTopics.length > 0 || EXPLICIT_SEARCH_INTENT.test(question))) {
    regulationContext = undefined;
  }
  const unresolvedRegulationEdit = Boolean(regulationContext && containsSemanticEdit(rawQuestion)
    && explicitTopics.length === 0 && !isRegulationQuestion(rawQuestion)
    && !(academicRelation(regulationContext.anchorQuery) === "TUITION_REGISTRATION" && tuitionPaymentFollowUp(rawQuestion) !== null));
  const work = unresolvedRegulationEdit
    ? [{ topic: "NEEDS_CLARIFICATION" as const, text: question, rawText: rawQuestion }]
    : buildWork(question, rawQuestion, contextIntent, documentQaEnabled, regulationContext);
  console.info(JSON.stringify({
    event:"student_assistant_route", route:work.length === 1 ? work[0].topic : "MIXED",
    academic_relation:academicRelation(rawQuestion) ?? "UNRESOLVED",
    document_qa_enabled:documentQaEnabled,
    document_capability:acceptsDocumentCitations === true,
    planner_available:Boolean(options.planAcademicIntent),
    groq_opt_in:body.providerConsentVersion === 1 && body.groqConsent === true,
    viettel_opt_in:body.providerConsentVersion === 1 && body.viettelConsent === true,
  }));
  if (work.length > MAX_PARTS) return jsonResponse(200, { version: 1, requestId, status: "NEEDS_CLARIFICATION", messageCode: "SEARCH_CLARIFY", items: [], citations: [], actions: [], degraded: false, incomplete: false, usedGroq: false });
  // Keep the current signed state on an ungrounded clarification; do not run a
  // search or model simply because the user says "gần nhất", "còn gì", etc.
  if (body.context && (contextIntent || regulationContext) && explicitTopics.length === 0 &&
    work.length === 1 && work[0].topic === "NEEDS_CLARIFICATION" &&
    !canAttemptContextlessRecovery(rawQuestion)) {
    return jsonResponse(200, { version: 1, requestId, status: "NEEDS_CLARIFICATION",
      messageCode: "SEARCH_CLARIFY", items: [], citations: [], actions: [],
      context: body.context, degraded: false, incomplete: false, usedGroq: false,
      ...(acceptsClarificationText ? { clarificationText: contextClarificationText(contextIntent?.topic ?? "UTH_REGULATION", body.locale) } : {}) });
  }
  // Old Android builds sent groqConsent=true automatically, not personal opt-in.
  const explicitProviderConsent = body.providerConsentVersion === 1;
  const providerQuestionSafe = maySendProviderText(body.question);
  const consentAllowsGroq = explicitProviderConsent && body.groqConsent === true && providerQuestionSafe && !containsSemanticEdit(rawQuestion);
  const consentAllowsViettel = explicitProviderConsent && body.viettelConsent === true && providerQuestionSafe;
  const documents = options.documents && {
    ...options.documents,
    query: options.documents.query
      ? (q: string, signal: AbortSignal, _embed?: boolean, constraints?: DocumentSearchConstraints) => options.documents!.query!(q, signal, consentAllowsViettel && maySendProviderText(q), constraints)
      : undefined,
  };

  // A signed unpaid-tuition eligibility conversation owns bounded payment
  // state edits. They must not be reclassified as a tuition amount query.
  const paymentStateEdit=Boolean(regulationContext&&
    academicRelation(regulationContext.anchorQuery)==="TUITION_REGISTRATION"&&tuitionPaymentFollowUp(rawQuestion)!==null);
  // Exact typed tuition lookup precedes generic regulation retrieval and never invokes a model.
  // Keep the existing v1 document response contract, including for clients without aiAnswer.
  if (documentQaEnabled && options.tuition && !paymentStateEdit && !CRITICAL_BLOCK.test(question) && !BLOCKED.test(question)
    && !OUT_OF_SCOPE.test(question)) {
    const continuesTuition = tuitionContext !== undefined && explicitTopics.length === 0 && isTuitionContinuation(rawQuestion);
    const tuition = await answerTuitionQuestion(rawQuestion, body.locale, options.tuition, signal, timestamp,
      continuesTuition || work.length === 1 && work[0].topic === "UTH_REGULATION",
      explicitTopics.length === 0 ? tuitionContext : undefined, options.latestTuition);
    if (tuition) {
      if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");
      if (options.recordKnowledgeGap && tuition.contextState && missingTuitionPrompts(tuition.contextState, body.locale).length === 0 && (tuition.status === "INSUFFICIENT_EVIDENCE" || tuition.status === "SOURCE_UNAVAILABLE")) {
        const gap = sanitizeRegulationKnowledgeGap("Học phí", tuition.status);
        if (gap) {
          try { await options.recordKnowledgeGap(gap, signal); } catch { /* best effort */ }
        }
      }
      const { aiSummary, followUps, contextState, clarificationText, ...answer } = tuition;
      const token = contextState ? await issueTuitionContext(contextState, claims.sub, sessionId, options.contextSecret, timestamp) : undefined;
      const prompts = token && contextState && answer.status !== "EXACT_MATCH" ? missingTuitionPrompts(contextState, body.locale) : [];
      const suggestions = prompts.length ? prompts : followUps;
      return jsonResponse(200, {
        version: 1, requestId, topic: "UTH_REGULATION", items: [], actions: [], incomplete: false, usedGroq: false,
        ...answer,
        ...(acceptsAiAnswer && aiSummary ? { aiSummary } : {}),
        ...(acceptsAiAnswer && suggestions?.length ? { followUps: suggestions } : {}),
        ...(token ? { context: token } : {}),
        ...(acceptsClarificationText && clarificationText ? { clarificationText } : {}),
        ...(answer.status !== "EXACT_MATCH" && (acceptsClarificationText || requestUrl.searchParams.get("regulationHints") === "1")
          ? { regulationHint: "TUITION_PRICE" } : {}),
      });
    }
  }

  if (tuitionContext && body.context && explicitTopics.length === 0 &&
    work.length === 1 && work[0].topic === "NEEDS_CLARIFICATION" && !canAttemptContextlessRecovery(rawQuestion)) {
    return jsonResponse(200, { version: 1, requestId, status: "NEEDS_CLARIFICATION", messageCode: "SEARCH_CLARIFY",
      items: [], citations: [], actions: [], context: body.context, degraded: false, incomplete: false, usedGroq: false,
      ...(acceptsClarificationText ? { clarificationText: body.locale === "vi" ? "Mình vẫn đang hỏi về học phí. Bạn muốn đổi khóa, chương trình, năm học hay số tín chỉ?" : "We are still checking tuition. Which cohort, program, academic year, or credit count should change?" } : {}) });
  }

  // One bounded cost/consent-controlled semantic planning call. The model
  // chooses a retrieval relation only; normal evidence/approval/cohort
  // validation still decides whether an answer exists.
  let regulationQuery = rawQuestion;
  let academicPlanUsed = false;
  let academicProviderAttempted=false;
  let discoveredAcademic = false;
  let academicMissingCohort = false;
  let academicProbe:Awaited<ReturnType<typeof probeAcademicCandidateCount>>=null;
  const academicRecovery = documentQaEnabled && work.length === 1 &&
    work[0].topic === "NEEDS_CLARIFICATION" && !body.context &&
    explicitTopics.length === 0 && (hasAcademicAnchor(rawQuestion) ||
      (providerQuestionSafe && question.split(" ").length>=4 && /\b(?:gi|sao|nao|khong|duoc|may|bao|where|what|when|how|can)\b/.test(question) && !containsSemanticEdit(rawQuestion)));
  if (academicRecovery) {
    const started = performance.now();
    const candidateProbe = academicProbe = await probeAcademicCandidateCount(rawQuestion,options.documents!,timestamp,signal);
    const academicRecognized=hasAcademicAnchor(rawQuestion)||candidateProbe?.relevant===true;
    academicMissingCohort=candidateProbe?.missingCohort===true;
    if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");
    console.info(JSON.stringify({event:"student_assistant_academic_candidates",mode:"lexical",count:candidateProbe?.count??null,elapsed_ms:Math.round(performance.now()-started)}));
    const plannerAttempted = academicRecognized && consentAllowsGroq && Boolean(options.planAcademicIntent);
    if (plannerAttempted && options.planAcademicIntent) {
      academicProviderAttempted=true;
      try {
        const plan = await options.planAcademicIntent(rawQuestion, signal, {actorId: claims.sub, requestId});
        if (plan) {
          const candidate = canonicalAcademicPlanQuery(plan, rawQuestion);
          if (candidate && isRegulationQuestion(candidate)) {
            regulationQuery = candidate;
            academicPlanUsed = true;
            work[0] = {topic:"UTH_REGULATION", text:normalizeQuestion(candidate), rawText:candidate};
          }
        }
      } catch { /* local fallback */ }
      if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");
    }
    console.info(JSON.stringify({event:"student_assistant_academic_plan",result:academicPlanUsed ? "RETRIEVAL_PLANNED" : "UNRESOLVED",planner_attempted:plannerAttempted,elapsed_ms:Math.round(performance.now()-started)}));
    if(!academicPlanUsed&&candidateProbe?.relevant===true){
      discoveredAcademic=true;
      work[0]={topic:"UTH_REGULATION",text:question,rawText:rawQuestion};
    }
    if (!academicPlanUsed && !discoveredAcademic && academicRecognized) {
      const prompts = academicClarificationPrompts(rawQuestion,body.locale);
      return jsonResponse(200, {
        version:1,requestId,topic:"UTH_REGULATION",status:"NEEDS_CLARIFICATION",messageCode:"SEARCH_CLARIFY",
        items:[],citations:[],actions:[],degraded:false,incomplete:false,usedGroq:false,
        ...(acceptsAiAnswer && prompts.length ? {followUps:prompts} : {}),
        ...(acceptsAcademicClarification ? {clarificationText:academicClarificationText(rawQuestion,body.locale,"NEEDS_CLARIFICATION",academicMissingCohort)} : {}),
      });
    }
  }

  if (documentQaEnabled && options.documents && work.length === 1 && work[0].topic === "UTH_REGULATION"
    && !CRITICAL_BLOCK.test(question) && !BLOCKED.test(question) && !OUT_OF_SCOPE.test(question)
    && (academicPlanUsed || discoveredAcademic || REGULATION.test(question) || isRegulationQuestion(rawQuestion) || Boolean(regulationContext))) {
    const selectedDocuments = (academicPlanUsed||discoveredAcademic) && options.documents.query ? { ...documents!, query: (q: string, signal: AbortSignal, _embed?: boolean, constraints?: DocumentSearchConstraints) => options.documents!.query!(q,signal,false,constraints) } : documents!;
    const retrievalStarted = performance.now();
    let resolved = await answerRegulationQuestion(regulationQuery, selectedDocuments, options.now ?? Date.now, signal, regulationContext,discoveredAcademic,
      explicitTopics.length===0?tuitionContext?.cohort:undefined);
    // A routed academic question can still fail lexical evidence discovery. If
    // the student explicitly opted in, allow one bounded semantic plan before
    // abstaining; preserve the original scope/qualifiers and do not retry a
    // transport failure, typed payment/tuition or an ambiguous cohort.
    if (!academicRecovery && !academicPlanUsed && resolved.status === "INSUFFICIENT_EVIDENCE" &&
      !resolved.degraded && !body.context && explicitTopics.length===0 &&
      hasAcademicAnchor(rawQuestion) &&
      !isTuitionPriceQuestion(rawQuestion) && academicRelation(rawQuestion)===null &&
      consentAllowsGroq && options.planAcademicIntent && !consentAllowsViettel &&
      performance.now()-retrievalStarted<750) {
      academicProviderAttempted=true;
      try {
        const plan=await options.planAcademicIntent(rawQuestion,signal,{actorId:claims.sub,requestId});
        const candidate=plan ? canonicalAcademicPlanQuery(plan,rawQuestion) : null;
        if (candidate && isRegulationQuestion(candidate)) {
          academicPlanUsed=true;
          const lexicalDocuments={...documents!,query:options.documents.query
            ? (q:string,s:AbortSignal,_embedding?:boolean,c?:DocumentSearchConstraints)=>options.documents!.query!(q,s,false,c)
            : undefined};
          const planned=await answerRegulationQuestion(candidate,lexicalDocuments,options.now??Date.now,signal);
          // Planner output is not sufficient to prove the original question
          // answered. Require original subject/claim overlap and a complete
          // version-bound unit. Never publish a wrong-scope legacy hit.
          if(planned.status==="EXACT_MATCH" &&
            (planned.sourceUnit===true || planned.citations.every(c=>c.id.startsWith("uth-reg26-"))) &&
            supportsOriginalAcademicEvidence(rawQuestion,planned.citations)) {
              resolved=planned;
              regulationQuery=candidate;
            }
        }
      } catch { /* keep honest deterministic insufficiency */ }
      if(signal.aborted)return fail(504,requestId,"REQUEST_TIMEOUT");
    }
    // A lexical hit alone cannot prove a model-selected relation. The
    // reviewed 2026 policy group and typed payment-enrollment relation are
    // independently validated in documents.ts; other planner-only legacy
    // lexical hits remain suggestions, not authoritative answers.
    const plannerEvidenceUnverified = academicPlanUsed && resolved.status === "EXACT_MATCH" &&
      academicRelation(regulationQuery) === null &&
      !(supportsOriginalAcademicEvidence(rawQuestion,resolved.citations) &&
        (resolved.sourceUnit===true || resolved.citations.every(c=>c.id.startsWith("uth-reg26-"))));
    const effectiveQuestion=resolved.contextSeed?.effectiveQuestion??(resolved.contextSeed?.usedAnchorFallback&&regulationContext&&
      !isRegulationQuestion(rawQuestion)&&tuitionPaymentFollowUp(rawQuestion)===null
      ? `${regulationContext.anchorQuery} ${rawQuestion}` : regulationQuery);
    const missingRestriction=resolved.status==="EXACT_MATCH"&&(
      !requiredQualifierCoverage(effectiveQuestion,resolved.citations.map(c=>c.excerpt))||
      Boolean(regulationContext&&!isRegulationQuestion(rawQuestion)&&tuitionPaymentFollowUp(rawQuestion)===null&&
        !dependentFacetCovered(rawQuestion,resolved.citations.map(c=>c.excerpt)))
    );
    const {contextSeed, sourceUnit, ...answer} = plannerEvidenceUnverified||missingRestriction
      ? {status:"INSUFFICIENT_EVIDENCE" as const,messageCode:"REGULATION_INSUFFICIENT_EVIDENCE" as const,citations:[],degraded:false,contextSeed:undefined,sourceUnit:undefined}
      : resolved;
    console.info(JSON.stringify({
      event:"student_assistant_regulation_result", source_gate:answer.status,
      plan_used:academicPlanUsed, evidence_rejected:plannerEvidenceUnverified||missingRestriction,
      citations:answer.citations.length,elapsed_ms:Math.round(performance.now()-retrievalStarted)
    }));
    if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");
    if (options.recordKnowledgeGap && (answer.status === "INSUFFICIENT_EVIDENCE" || answer.status === "SOURCE_UNAVAILABLE")) {
      const candidateText = regulationContext?.anchorQuery
        ? `${regulationContext.anchorQuery} — ${rawQuestion}`
        : rawQuestion;
      const sanitizedGap = sanitizeRegulationKnowledgeGap(candidateText, answer.status);
      if (sanitizedGap) {
        try {
          await options.recordKnowledgeGap(sanitizedGap, signal);
        } catch {
          // Knowledge gap telemetry is best-effort and must never fail student responses.
        }
      }
    }
    const regPayload: Record<string, unknown> = {
      version: 1,
      requestId,
      topic: "UTH_REGULATION",
      items: [],
      actions: [],
      incomplete: false,
      usedGroq: academicPlanUsed && answer.status === "EXACT_MATCH",
      ...answer,
    };
    if(acceptsAcademicClarification&&(answer.status==="INSUFFICIENT_EVIDENCE"||answer.status==="SOURCE_UNAVAILABLE")){
      const hint=regulationCreditHint(rawQuestion);
      const missingCohort=academicMissingCohort||creditClarifications(rawQuestion,body.locale).some(p=>/K202[36]/.test(p));
      if(!hint)regPayload.clarificationText=academicClarificationText(regulationContext?.anchorQuery??rawQuestion,body.locale,answer.status,missingCohort,answer.degraded);
      // Preserve a pending academic topic only when actual approved lexical
      // evidence identifies the subject. Candidate IDs in the signed token
      // are retrieval anchors, not published citations or legal claims.
      if(!answer.degraded&&missingCohort&&!body.context&&providerQuestionSafe&&
        rawQuestion.length<=160&&options.contextSecret){
        academicProbe??=await probeAcademicCandidateCount(rawQuestion,options.documents!,timestamp,signal);
        const anchor=academicProbe?.anchor;
        if(anchor&&academicProbe?.missingCohort){
          const pending=await issueRegulationContext({...anchor,cohortScope:"ALL_ACTIVE",anchorQuery:rawQuestion},claims.sub,sessionId,options.contextSecret,timestamp);
          if(pending)regPayload.context=pending;
        }
      }
      if(signal.aborted)return fail(504,requestId,"REQUEST_TIMEOUT");
    }
    if (acceptsAiAnswer && (answer.status === "INSUFFICIENT_EVIDENCE" || answer.status === "SOURCE_UNAVAILABLE")) {
      if (requestUrl.searchParams.get("regulationHints") === "1") {
        const hint = regulationCreditHint(rawQuestion);
        if (hint) regPayload.regulationHint = hint;
      }
      const specificClarifications = creditClarifications(regulationQuery, body.locale);
      const clarifications = specificClarifications.length ? specificClarifications :
        (regulationCreditHint(rawQuestion)?[]:academicClarificationPrompts(rawQuestion,body.locale));
      const paymentContinuation = regulationContext && academicRelation(regulationContext.anchorQuery) === "TUITION_REGISTRATION" && tuitionPaymentFollowUp(rawQuestion) !== null;
      if (paymentContinuation && body.context && regulationContext?.cohortScope === "ALL_ACTIVE") {
        const paidEdit = tuitionPaymentFollowUp(rawQuestion) === "PAID";
        const anchorQuery = paidEdit
          ? "Sau khi hoàn thành học phí thì mở lại đăng ký học phần như thế nào?"
          : "Chưa đóng học phí có được đăng ký học phần kỳ kế tiếp không?";
        const nextToken = await issueRegulationContext(
          {...regulationContext, anchorQuery},claims.sub,sessionId,options.contextSecret,timestamp);
        if (nextToken) regPayload.context = nextToken;
        regPayload.followUps = body.locale === "vi" ? ["Mình khóa 2023", "Mình khóa 2026"] : ["K2023", "K2026"];
      } else {
        if (clarifications.length > 0 && typeof regPayload.context !== "string") regPayload.followUps = clarifications;
      }
    }
    if (acceptsAiAnswer && answer.status === "EXACT_MATCH" && answer.citations.length > 0) {
      if (contextSeed) {
        const nextAnchor = contextSeed.effectiveQuestion??(contextSeed.usedAnchorFallback && regulationContext?.anchorQuery
          ? regulationContext.anchorQuery
          : regulationQuery);
        const regToken = await issueRegulationContext(
          {
            procedure: contextSeed.procedure,
            cohortScope: contextSeed.cohortScope,
            anchorQuery: nextAnchor,
            citationIds: answer.citations.map((c) => c.id),
          },
          claims.sub,
          sessionId,
          options.contextSecret,
          timestamp,
        );
        if (regToken) regPayload.context = regToken;
      }
      // A model's citation IDs cannot prove semantic entailment. Regulation
      // answers use deterministic, scoped facts or verbatim approved evidence.
      const summaryQuestion = effectiveQuestion;
      regPayload.aiSummary = sourceUnit ? renderSourceUnit(answer.citations,body.locale,undefined,summaryQuestion,undefined,academicAnswerLimit) : groundedRegulationFallback(summaryQuestion, answer.citations, body.locale,academicAnswerLimit);
      // Only optional selection among independently complete approved
      // excerpts; never ask a model to paraphrase academic obligations.
      // Preserve all verified citations and the scoped deterministic fallback.
      const excerptChoices = !academicProviderAttempted && !body.context && consentAllowsGroq &&
        String(regPayload.aiSummary).length<=360 &&
        options.synthesizeAnswer && maySendProviderText(summaryQuestion)
        ? sourceUnit ? sourceUnitPlan(answer.citations,summaryQuestion) : academicExcerptChoices(summaryQuestion,answer.citations) : [];
      if (excerptChoices.length > 1 && options.synthesizeAnswer) {
        try {
          const choice=await options.synthesizeAnswer({locale:body.locale,question:summaryQuestion,
            topic:"UTH_REGULATION",evidence:excerptChoices,requireCompleteEvidence:sourceUnit===true},signal,{actorId:claims.sub,requestId});
          const validated=validateGroundedSynthesis(choice,excerptChoices,()=>true);
          const selected=choice?.citedIds.length===1 ? excerptChoices.find(c=>c.id===choice.citedIds[0]) : undefined;
          if (validated.aiSummary && choice) {
            const rendered=sourceUnit
              ? choice.citedIds.length===answer.citations.length
                ? renderSourceUnit(answer.citations,body.locale,choice.citedIds,summaryQuestion,excerptChoices,academicAnswerLimit) : null
              : selected ? renderAcademicExcerpt(selected.detail,selected.cohortScope,body.locale) : null;
            if(rendered){regPayload.aiSummary=rendered;regPayload.usedGroq=true;}
          }
        } catch { /* deterministic scoped fallback */ }
        console.info(JSON.stringify({event:"student_assistant_academic_excerpt_selection",
          attempted:true,accepted:regPayload.usedGroq===true,candidates:excerptChoices.length}));
        if(signal.aborted)return fail(504,requestId,"REQUEST_TIMEOUT");
      }

      const paymentEnrollment = academicRelation(regulationQuery) !== null ||
        Boolean(regulationContext && academicRelation(regulationContext.anchorQuery));
      const paymentScope = contextSeed?.cohortScope;
      const scopeExample = paymentScope === "K2021_K2025" ? "K2023" : paymentScope === "K2026_PLUS" ? "K2026" : null;
      const finalFollowUps = paymentEnrollment
        ? scopeExample
          ? [typeof regPayload.context === "string"
            ? (body.locale === "vi" ? "Đóng học phí rồi thì sao?" : "What happens after paying tuition?")
            : (body.locale === "vi" ? `Ví dụ ${scopeExample}: đóng học phí có được mở lại đăng ký học phần không?`
              : `Example ${scopeExample}: Can course registration reopen after paying tuition?`)]
          : typeof regPayload.context === "string"
            ? (body.locale === "vi" ? ["Mình khóa 2023", "Mình khóa 2026"] : ["K2023", "K2026"])
            : (body.locale === "vi"
              ? ["Ví dụ K2023: chưa đóng học phí có đăng ký học phần được không?", "Ví dụ K2026: chưa đóng học phí có đăng ký học phần được không?"]
              : ["Example K2023: can I register courses with unpaid tuition?", "Example K2026: can I register courses with unpaid tuition?"])
        : academicEvidenceFollowUps(summaryQuestion,answer.citations,body.locale);
      if (finalFollowUps.length > 0) regPayload.followUps = finalFollowUps;
    }
    return jsonResponse(200, regPayload);
  }

  const switchesToRegulation = (documentQaEnabled ? isRegulationQuestion(rawQuestion) : isStudentCertificateQuestion(rawQuestion))
    && explicitTopics.length === 0;
  if (contextIntent && ((explicitTopics.length === 1 && explicitTopics[0] !== contextIntent.topic) || switchesToRegulation)) {
    contextIntent = undefined;
  }
  if ((contextIntent || regulationContext) && work.length !== 1) return jsonResponse(200, { version: 1, requestId, status: "NEEDS_CLARIFICATION", messageCode: "CONTEXT_SINGLE_TOPIC_ONLY", items: [], citations: [], actions: [], degraded: false, incomplete: false, usedGroq: false });

  const parts: Part[] = [];
  const collectedCitations: DocumentCitation[] = [];
  const seenCitationIds = new Set<string>();
  let issuedContext: string | undefined;
  let degraded = false;
  let usedGroq = false;
  for (const entry of work) {
    if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");
    if (entry.topic === "UTH_REGULATION" && documentQaEnabled && options.documents
      && (REGULATION.test(entry.text) || isRegulationQuestion(entry.rawText ?? entry.text))) {
      const regText = entry.rawText ?? entry.text;
      const answer = await answerRegulationQuestion(regText, documents!, options.now ?? Date.now, signal);
      if (options.recordKnowledgeGap && (answer.status === "INSUFFICIENT_EVIDENCE" || answer.status === "SOURCE_UNAVAILABLE")) {
        const sanitizedGap = sanitizeRegulationKnowledgeGap(regText, answer.status);
        if (sanitizedGap) {
          try {
            await options.recordKnowledgeGap(sanitizedGap, signal);
          } catch {
            // Best-effort telemetry only.
          }
        }
      }
      parts.push({ topic: "UTH_REGULATION", status: answer.status, messageCode: answer.messageCode, items: [], incomplete: false });
      degraded ||= answer.degraded;
      for (const citation of answer.citations) {
        if (!seenCitationIds.has(citation.id) && collectedCitations.length < MAX_CITATIONS) {
          seenCitationIds.add(citation.id);
          collectedCitations.push(citation);
        }
      }
      continue;
    }
    if (entry.topic === "NEEDS_CLARIFICATION") {
      const clauseText = entry.rawText ?? entry.text;
      const parsedClause = parseIntentResult(clauseText, timestamp, contextIntent);
      if (!parsedClause.intent && parsedClause.clarifyCode === "CLARIFY_MISSING_TOPIC"
        && consentAllowsGroq && work.length === 1 && !contextIntent && options.extractGroundedIntent
        && canAttemptContextlessRecovery(clauseText) && hasResidualSearchTerms(clauseText)) {
        try {
          const rawExtracted = await options.extractGroundedIntent(clauseText, null, signal, { actorId: claims.sub, requestId });
          const recovered = mergeAndVerifyGroundedIntent(null, rawExtracted, clauseText, parsedClause.clarifyCode, timestamp);
          if (recovered) {
            const result = await executeValidatedIntent(recovered, context, timestamp, signal, options.contextSecret, claims.sub, sessionId, false, true);
            parts.push(result.part);
            if (result.contextToken) issuedContext = result.contextToken;
            usedGroq = true;
            continue;
          }
          degraded = true;
        } catch {
          if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");
          degraded = true;
        }
      }
      parts.push({
        topic: "NEEDS_CLARIFICATION",
        status: "NEEDS_CLARIFICATION",
        messageCode: clarifyMessageCode(parsedClause.clarifyCode, acceptsSmartClarify),
        items: [],
        incomplete: false,
      });
      continue;
    }
    if (entry.topic === "BLOCKED" || entry.topic === "OUT_OF_SCOPE" || entry.topic === "UTH_REGULATION" || entry.topic === "ASSISTANT_HELP" || entry.topic === "SYSTEM_ERROR") {
      const part = fixedPart(entry.topic);
      if (entry.messageCode) part.messageCode = entry.messageCode;
      parts.push(part);
      continue;
    }
    try {
      const previous = contextIntent?.topic === entry.topic ? contextIntent : undefined;
      const allowProvider = consentAllowsGroq && work.length === 1 && !contextIntent;
      const result = await runSearch(
        entry.topic,
        entry.text,
        entry.rawText ?? entry.text,
        previous,
        context,
        timestamp,
        signal,
        options.contextSecret,
        claims.sub,
        sessionId,
        allowProvider ? options.supplementKeywords : undefined,
        allowProvider ? options.extractGroundedIntent : undefined,
        requestId,
        acceptsSmartClarify,
      );
      parts.push(result.part);
      if (work.length === 1 && result.contextToken) issuedContext = result.contextToken;
      degraded ||= result.providerFallback;
      usedGroq ||= result.usedGroq;
    } catch {
      if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");
      parts.push(fixedPart("SYSTEM_ERROR"));
    }
  }
  if (parts.length === 1 && parts[0].status === "SYSTEM_ERROR") return fail(503, requestId, "SEARCH_UNAVAILABLE");
  const bounded = limitFairly(parts);
  const aggregateStatus = responseStatus(bounded);
  const payload: Record<string, unknown> = {
    version: 1,
    requestId,
    status: aggregateStatus,
    messageCode: bounded.length === 1 ? bounded[0].messageCode : "SEARCH_MIXED_RESULTS",
    items: bounded.length === 1 ? bounded[0].items : [],
    citations: collectedCitations,
    actions: actionsFor(bounded),
    degraded: degraded || bounded.some((part) => part.status === "SYSTEM_ERROR"),
    incomplete: bounded.some((part) => part.incomplete),
    usedGroq,
  };
  if (bounded.length === 1) {
    if (bounded[0].topic !== "NEEDS_CLARIFICATION") payload.topic = bounded[0].topic;
    else payload.topic = "NEEDS_CLARIFICATION";
    if (bounded[0].appliedFilters?.length) payload.appliedFilters = bounded[0].appliedFilters;
    if (bounded[0].topic === "LOST_FOUND_SEARCH") {
      if (aggregateStatus === "NEEDS_CLARIFICATION") {
        payload.followUps = lostFoundFollowUps(body.locale, null);
      } else if (aggregateStatus === "NO_MATCH") {
        payload.followUps = [lostFoundNoMatchFollowUp(body.locale)];
      } else if (acceptsAiAnswer && consentAllowsGroq && options.synthesizeAnswer) {
        const matchedKinds = [...new Set(bounded[0].items.map(lostFoundKind).filter((kind): kind is "LOST" | "FOUND" => kind !== null))];
        const validCategories = new Set(["STUDENT_CARD", "ELECTRONICS", "WALLET_PAPERS", "PERSONAL_ITEMS", "OTHER"]);
        const matchedCategories = [...new Set(bounded[0].items.map((item) => item.category).filter((category): category is string => typeof category === "string" && validCategories.has(category)))];
        const kindCounts = matchedKinds.map((kind) => {
          const count = bounded[0].items.filter((item) => item.kind === kind).length;
          return `${count} ${kind} ${count === 1 ? "report" : "reports"}`;
        }).join(" and ");
        const categoryDetail = matchedCategories.length ? `Matched public category: ${matchedCategories.join(", ")}.` : "No category was confirmed.";
        const matchEvidence: SynthesisEvidenceItem[] = [{
          id: "lost-found-search-result",
          label: "Public Lost & Found search",
          detail: `${bounded[0].items.length} unresolved public listings matched the search (${kindCounts || "kind not available"}). ${categoryDetail} Listing titles, descriptions, locations, contact details, and identifiers are intentionally excluded.`,
        }];
        try {
          const rawSynth = await options.synthesizeAnswer({
            locale: body.locale,
            question: rawQuestion,
            topic: "LOST_FOUND_SEARCH",
            evidence: matchEvidence,
          }, signal, { actorId: claims.sub, requestId });
          const safeSynthesis = rawSynth && (matchedKinds.length === 1 && !hasGroundedLostFoundKind(rawSynth.answerSummary, matchedKinds[0])
              || /\b(?:dang ky|registration)\b/.test(normalizeQuestion(rawSynth.answerSummary)))
            ? { ...rawSynth, decision: "INSUFFICIENT_EVIDENCE" as const }
            : rawSynth;
          const validated = validateGroundedSynthesis(safeSynthesis, matchEvidence, (q) => {
            const nq = normalizeQuestion(q);
            return BLOCKED.test(nq) || CRITICAL_BLOCK.test(nq) || OUT_OF_SCOPE.test(nq) || !isSafeLostFoundFollowUp(q);
          });
          if (validated.aiSummary) {
            payload.aiSummary = validated.aiSummary;
            payload.usedGroq = true;
          }
          if (validated.followUps.length) payload.followUps = validated.followUps;
        } catch {
          if (signal.aborted) return fail(504, requestId, "REQUEST_TIMEOUT");
        }
      }
    }
    if (bounded[0].topic === "LOST_FOUND_SEARCH" && !Array.isArray(payload.followUps) && bounded[0].items.length) {
      const matchedKinds = [...new Set(bounded[0].items.map(lostFoundKind).filter((kind): kind is "LOST" | "FOUND" => kind !== null))];
      payload.followUps = lostFoundFollowUps(body.locale, matchedKinds.length === 1 ? matchedKinds[0] : null);
    }
    if (
      acceptsAiAnswer &&
      (aggregateStatus === "EXACT_MATCH" || aggregateStatus === "ALTERNATIVES") &&
      typeof payload.topic === "string"
    ) {
      const filters = bounded[0].appliedFilters ?? [];
      const searchFollowUps = buildDeterministicFollowUps({
        locale: body.locale,
        topic: payload.topic,
        hasPriceFilter: filters.some((f) => f.field === "MAX_PRICE_VND" || f.field === "MIN_PRICE_VND"),
        hasCampusFilter: filters.some((f) => f.field === "CAMPUS"),
      });
      if (searchFollowUps.length > 0) payload.followUps = searchFollowUps;
    }
  } else payload.parts = bounded.map(({ topic, status, messageCode, items, incomplete, appliedFilters: filters }) => ({ topic, status, messageCode, items, incomplete, ...(filters?.length ? { appliedFilters: filters } : {}) }));
  if (issuedContext) payload.context = issuedContext;
  return jsonResponse(200, payload);
}

export function createStudentAssistantHandler(options: HandlerOptions = {}) {
  return async (request: Request, context: HandlerContext): Promise<Response> => {
    const started = performance.now();
    const controller = new AbortController();
    const abort = () => controller.abort();
    request.signal.addEventListener("abort", abort, { once: true });
    if (request.signal.aborted) abort();
    let timeoutHandle: ReturnType<typeof setTimeout>;
    const deadline = new Promise<Response>((resolve) => {
      timeoutHandle = setTimeout(() => {
        controller.abort();
        resolve(fail(504, undefined, "REQUEST_TIMEOUT"));
      }, MAX_DURATION_MS);
    });
    try {
      const response = await Promise.race([handle(request, context, options, controller.signal), deadline]);
      // Only fixed response classifications and duration; never actor ID,
      // request ID, user text, token, provider payload or exception details.
      const payload = await response.clone().json().catch(() => ({}));
      console.info(JSON.stringify({
        event: "student_assistant_request",
        http_status: response.status,
        status: typeof payload.status === "string" ? payload.status : "UNKNOWN",
        message_code: typeof payload.messageCode === "string" ? payload.messageCode : "NONE",
        topic: typeof payload.topic === "string" ? payload.topic : "MIXED_OR_UNKNOWN",
        citations: Array.isArray(payload.citations) ? payload.citations.length : 0,
        used_groq: payload.usedGroq === true,
        degraded: payload.degraded === true,
        elapsed_ms: Math.round(performance.now() - started),
      }));
      return response;
    } finally {
      clearTimeout(timeoutHandle!);
      request.signal.removeEventListener("abort", abort);
    }
  };
}
