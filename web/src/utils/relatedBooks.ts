import type { BookListingSummary } from "@/types/books";

export interface RelatedBookCandidate extends BookListingSummary {
  is_hidden?: boolean;
}

export const RELATED_BOOK_BASE_COLUMNS =
  "id,owner_user_id,title,subject,condition,deal_type,price_vnd,description,seller_name,image_path,status,created_at";

export const RELATED_BOOK_COLUMNS_WITH_HIDDEN =
  `${RELATED_BOOK_BASE_COLUMNS},is_hidden`;

export function isMissingIsHiddenColumnError(error: unknown): boolean {
  if (!error || typeof error !== "object") return false;
  const record = error as { code?: unknown; message?: unknown; details?: unknown };
  const code = typeof record.code === "string" ? record.code : "";
  const message = typeof record.message === "string" ? record.message : "";
  const details = typeof record.details === "string" ? record.details : "";
  const combined = `${message} ${details}`.toLowerCase();
  if (!combined.includes("is_hidden")) return false;
  return (
    code === "42703" ||
    code === "PGRST204" ||
    combined.includes("does not exist") ||
    combined.includes("could not find")
  );
}

function normalizeVietnamese(text: string): string {
  return text
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase()
    .trim();
}

function tokenize(text: string): Set<string> {
  const normalized = normalizeVietnamese(text);
  const words = normalized.split(/[^a-z0-9]+/).filter((word) => word.length >= 2);
  return new Set(words);
}

function scoreCandidate(
  current: Pick<BookListingSummary, "subject" | "title" | "deal_type">,
  candidate: RelatedBookCandidate
): number {
  let score = 0;

  const currentSubject = normalizeVietnamese(current.subject || "");
  const candidateSubject = normalizeVietnamese(candidate.subject || "");

  if (currentSubject && candidateSubject) {
    if (candidateSubject === currentSubject) {
      score += 100;
    } else if (
      candidateSubject.includes(currentSubject) ||
      currentSubject.includes(candidateSubject)
    ) {
      score += 60;
    } else {
      const currentSubjectTokens = tokenize(current.subject || "");
      const candidateSubjectTokens = tokenize(candidate.subject || "");
      let overlap = 0;
      currentSubjectTokens.forEach((token) => {
        if (candidateSubjectTokens.has(token)) overlap += 1;
      });
      score += Math.min(overlap * 20, 40);
    }
  }

  const currentTitleTokens = tokenize(current.title || "");
  const candidateTitleTokens = tokenize(candidate.title || "");
  let titleOverlap = 0;
  currentTitleTokens.forEach((token) => {
    if (candidateTitleTokens.has(token)) titleOverlap += 1;
  });
  score += Math.min(titleOverlap * 8, 24);

  if (candidate.deal_type === current.deal_type) {
    score += 10;
  }

  return score;
}

/**
 * Selects related books for a book detail page:
 * - Excludes the current book, hidden books, and sold books.
 * - Prioritizes same subject, then subject/title keyword overlap, then deal type, then newest.
 * - Falls back to other available books so recommendations remain populated.
 */
export function selectRelatedBooks(
  current: Pick<BookListingSummary, "id" | "subject" | "title" | "deal_type">,
  candidates: RelatedBookCandidate[],
  limit = 4
): BookListingSummary[] {
  if (limit <= 0) return [];

  const eligible = candidates.filter(
    (item) =>
      item.id !== current.id &&
      item.status === "AVAILABLE" &&
      item.is_hidden !== true
  );

  return eligible
    .map((item) => ({
      item,
      score: scoreCandidate(current, item),
      createdMs: Date.parse(item.created_at) || 0,
    }))
    .sort((a, b) => {
      if (b.score !== a.score) return b.score - a.score;
      return b.createdMs - a.createdMs;
    })
    .slice(0, limit)
    .map(({ item }) => item);
}
