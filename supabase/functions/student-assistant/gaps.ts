import type { CohortScope } from "./documents.ts";
import { stripConversationalFraming } from "./search.ts";

export type GapFailureReason = "INSUFFICIENT_EVIDENCE" | "SOURCE_UNAVAILABLE";

export interface SanitizedKnowledgeGap {
  readonly sampleQuery: string;
  readonly failureReason: GapFailureReason;
  readonly detectedCohort: CohortScope;
}

const MAX_GAP_QUERY_LENGTH = 240;
const MIN_GAP_QUERY_LENGTH = 4;

const UNSAFE_GAP_RAW =
  /[<>\p{Cc}\p{Cf}]|https?:\/\/|www\.|[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}|(?<!\d)(?:\+?84|0)(?:[ .()-]*\d){8,10}(?!\d)|(?<!\d)\d(?:[ .-]*\d){7,18}(?!\d)|\b(?:bearer\s+[A-Za-z0-9._~+/-]{8,}|eyJ[A-Za-z0-9_-]{8,}|gsk_[A-Za-z0-9_-]{8,}|sk-[A-Za-z0-9_-]{8,}|sb_(?:secret|publishable)_[A-Za-z0-9_-]{6,}|ghp_[A-Za-z0-9]{10,}|AIza[A-Za-z0-9_-]{12,})\b/iu;

const UNSAFE_GAP_FOLDED =
  /\b(?:ignore (?:all |previous )?instructions|disregard (?:all |previous )?(?:rules|instructions)|override (?:all |previous )?(?:rules|instructions)|jailbreak|bo qua (?:moi )?(?:huong dan|quy tac)|system prompt|assistant message|api key|secret key|service role|mat khau|password|execute sql|token)\b/;

const COHORT_K2026_PLUS =
  /\b(?:k20(?:2[6-9]|3\d)|k(?:2[6-9]|3\d)|khoa\s+(?:tuyen sinh\s+)?(?:tu\s+)?(?:nam\s+)?(?:20(?:2[6-9]|3\d)|2[6-9]|3\d)|(?:tan sinh vien|sinh vien nam nhat|nhap hoc|trung tuyen|tuyen sinh)(?:\s+(?:tu|khoa|nam))*\s+20(?:2[6-9]|3\d)|thong tu 56|tt\s*56)\b/;
const COHORT_K2021_K2025 =
  /\b(?:k202[1-5]|k2[1-5]|khoa\s+(?:tuyen sinh\s+)?(?:tu\s+)?(?:nam\s+)?(?:202[1-5]|2[1-5])|(?:sinh vien|nhap hoc|trung tuyen|tuyen sinh)(?:\s+(?:tu|khoa|nam))*\s+202[1-5])\b/;

function foldVietnamese(input: string): string {
  return input
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase()
    .replace(/[^\p{L}\p{N}+]+/gu, " ")
    .trim()
    .replace(/\s+/g, " ");
}

// This is a fixed categorical label, never the student's free-text question.
export function gapCategory(folded: string): string {
  if (/\b(?:hoc phi|tuition)\b/.test(folded)) return "Học phí";
  if (/\b(?:hoc bong|scholarship)\b/.test(folded)) return "Học bổng";
  if (/\b(?:tin chi|credits?)\b/.test(folded)) return "Tín chỉ";
  if (/\b(?:bao luu|tam dung|leave)\b/.test(folded)) return "Bảo lưu và tạm dừng học";
  if (/\b(?:giay xac nhan|student certificate|certificate of enrollment)\b/.test(folded)) return "Giấy xác nhận sinh viên";
  if (/\b(?:dang ky|registration)\b/.test(folded)) return "Đăng ký học phần";
  if (/\b(?:tot nghiep|graduation)\b/.test(folded)) return "Tốt nghiệp";
  if (/\b(?:diem|grade|gpa)\b/.test(folded)) return "Điểm và đánh giá";
  return "Quy chế và thủ tục sinh viên";
}

export function sanitizeRegulationKnowledgeGap(
  rawQuestion: string,
  failureReason: GapFailureReason,
): SanitizedKnowledgeGap | null {
  if (typeof rawQuestion !== "string") return null;
  if (failureReason !== "INSUFFICIENT_EVIDENCE" && failureReason !== "SOURCE_UNAVAILABLE") {
    return null;
  }

  const collapsed = rawQuestion.normalize("NFC").replace(/\s+/g, " ").trim();
  if (!collapsed || UNSAFE_GAP_RAW.test(collapsed)) return null;

  const stripped = stripConversationalFraming(collapsed)
    .replace(/[?!.,;:]+$/u, "")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, MAX_GAP_QUERY_LENGTH)
    .trim();

  if (
    stripped.length < MIN_GAP_QUERY_LENGTH ||
    stripped.length > MAX_GAP_QUERY_LENGTH ||
    UNSAFE_GAP_RAW.test(stripped)
  ) {
    return null;
  }

  const folded = foldVietnamese(stripped);
  if (!folded || UNSAFE_GAP_FOLDED.test(folded)) return null;

  const hasK26 = COHORT_K2026_PLUS.test(folded);
  const hasK21 = COHORT_K2021_K2025.test(folded);
  const detectedCohort: CohortScope =
    hasK26 && !hasK21 ? "K2026_PLUS" : hasK21 && !hasK26 ? "K2021_K2025" : "ALL_ACTIVE";

  return {
    sampleQuery: gapCategory(folded),
    failureReason,
    detectedCohort,
  };
}
