export type EventPhaseStatus =
  | "DRAFT"
  | "PUBLISHED"
  | "HAPPENING"
  | "COMPLETED"
  | "CANCELLED";

/**
 * Trạng thái hiển thị theo giờ thực tế: cron tự chuyển trạng thái có thể chậm
 * hoặc chưa được cài, nên trang chi tiết tự suy ra "đang diễn ra/đã kết thúc".
 * DRAFT, CANCELLED và COMPLETED (kết thúc thủ công) luôn giữ nguyên.
 */
export function getEffectiveEventStatus(
  status: string,
  startMs: number,
  endMs: number,
  now: number = Date.now()
): EventPhaseStatus {
  const current = status as EventPhaseStatus;
  if (current !== "PUBLISHED" && current !== "HAPPENING") return current;
  if (!Number.isFinite(startMs) || !Number.isFinite(endMs)) return current;
  if (now >= endMs) return "COMPLETED";
  if (now >= startMs) return "HAPPENING";
  return current;
}

/** null = chưa đặt hạn riêng: đăng ký đóng khi sự kiện bắt đầu. */
export function getRegistrationEndsAt(
  deadlineMs: number | null | undefined,
  startMs: number
): number {
  return Number.isFinite(deadlineMs) ? (deadlineMs as number) : startMs;
}

/** Điểm danh mở trước giờ bắt đầu 30 phút và đóng sau giờ bắt đầu 30 phút. */
export function getCheckInWindow(
  startMs: number
): { from: number; to: number } | null {
  if (!Number.isFinite(startMs)) return null;
  const graceMs = 30 * 60 * 1000;
  return { from: startMs - graceMs, to: startMs + graceMs };
}

