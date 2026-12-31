const UNSAFE_TEXT = /<[^>]*>|[\p{Cc}\p{Cf}]|https?:\/\/|www\.|[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}|(?:\+?84|0)(?:[ .()\-]*\d){8,10}|\b\d{8,12}\b/iu;

/** Clarification is a non-answer: never accept it on a grounded result or on another domain. */
export function validatedAssistantClarification(data: Record<string, unknown>): string | null {
  if (!Array.isArray(data.items) || data.items.length !== 0 ||
      !Array.isArray(data.citations) || data.citations.length !== 0 ||
      (data.parts != null && (!Array.isArray(data.parts) || data.parts.length !== 0)) ||
      data.aiSummary != null) return null;
  const tuition = data.topic === "UTH_REGULATION" && data.regulationHint === "TUITION_PRICE" &&
    ((data.status === "INSUFFICIENT_EVIDENCE" && data.messageCode === "REGULATION_INSUFFICIENT_EVIDENCE") ||
      (data.status === "SOURCE_UNAVAILABLE" && data.messageCode === "REGULATION_SOURCE_UNAVAILABLE"));
  const context = data.status === "NEEDS_CLARIFICATION" && data.messageCode === "SEARCH_CLARIFY" &&
    typeof data.context === "string" && Boolean(data.context.trim()) && data.context.length <= 3072 &&
    (data.topic == null || ["UTH_REGULATION", "HOUSING_SEARCH", "BOOK_SEARCH", "EVENT_SEARCH", "LOST_FOUND_SEARCH"].includes(String(data.topic)));
  const academic = data.topic === "UTH_REGULATION" && data.regulationHint == null &&
    ((data.status === "NEEDS_CLARIFICATION" && data.messageCode === "SEARCH_CLARIFY") ||
      (data.status === "INSUFFICIENT_EVIDENCE" && data.messageCode === "REGULATION_INSUFFICIENT_EVIDENCE") ||
      (data.status === "SOURCE_UNAVAILABLE" && data.messageCode === "REGULATION_SOURCE_UNAVAILABLE"));
  if (!tuition && !context && !academic) return null;
  const text = data.clarificationText;
  return typeof text === "string" && text.trim().length > 0 && text.length <= 360 && !UNSAFE_TEXT.test(text) ? text.trim() : null;
}

/** A wider answer is allowed only for a grounded, single-part academic
 * response. Other topics keep the original length and evidence requirements. */
export function validatedAssistantSummary(data: Record<string, unknown>, validCitationCount: number): string | null {
  if (!Array.isArray(data.items) || !Array.isArray(data.citations) ||
      !["EXACT_MATCH", "ALTERNATIVES"].includes(String(data.status)) ||
      (data.items.length === 0 && validCitationCount === 0)) return null;
  const academic = data.topic === "UTH_REGULATION" && data.status === "EXACT_MATCH" &&
      data.messageCode === "REGULATION_SOURCE_MATCH" && data.regulationHint == null && data.clarificationText == null && data.items.length === 0 &&
      validCitationCount > 0 && validCitationCount === data.citations.length &&
      (data.parts == null || (Array.isArray(data.parts) && data.parts.length === 0));
  const text = data.aiSummary;
  const limit = academic ? 1000 : 360;
  return typeof text === "string" && text.trim().length > 0 && text.length <= limit && !UNSAFE_TEXT.test(text)
    ? text.trim() : null;
}
