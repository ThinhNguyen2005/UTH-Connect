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
  if (!tuition && !context) return null;
  const text = data.clarificationText;
  return typeof text === "string" && text.trim().length > 0 && text.length <= 360 && !UNSAFE_TEXT.test(text) ? text.trim() : null;
}
