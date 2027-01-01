import type {
  RidePostSummary,
  RideReportFilter,
  RideReportReason,
  RideReportResolutionStatus,
  RideReportStatus,
} from "../types/rideShare";

const REPORT_FILTERS: readonly RideReportFilter[] = ["OPEN", "REVIEWED", "DISMISSED", "ALL"];

const REASON_LABELS: Record<RideReportReason, string> = {
  HARASSMENT: "Quấy rối / hành vi không phù hợp",
  NO_SHOW: "Không đến điểm hẹn",
  UNSAFE_DRIVING: "Lái xe không an toàn",
  FAKE_INFO: "Thông tin sai sự thật",
  COMMERCIAL: "Dấu hiệu chạy dịch vụ / thương mại",
  OTHER: "Khác",
};

const REPORT_STATUS_LABELS: Record<RideReportStatus, string> = {
  OPEN: "Đang mở",
  REVIEWED: "Đã xử lý",
  DISMISSED: "Đã bỏ qua",
};

const POST_STATUS_LABELS: Record<string, string> = {
  OPEN: "Đang mở",
  MATCHED: "Đã ghép",
  COMPLETED: "Hoàn thành",
  CANCELLED: "Đã hủy",
  EXPIRED: "Hết hạn",
};

export const MATCH_STATUS_LABELS = {
  PENDING: "Chờ xác nhận",
  CONFIRMED: "Đã xác nhận",
  REJECTED: "Đã từ chối",
  CANCELLED: "Đã hủy",
  COMPLETED: "Hoàn thành",
};

export function rideStatusOptions(kind: "posts" | "matches") {
  return kind === "posts" ? POST_STATUS_LABELS : MATCH_STATUS_LABELS;
}

export function canModerateRide(kind: "posts" | "matches", status: string) {
  return kind === "posts" ? status === "OPEN" || status === "MATCHED"
    : status === "PENDING" || status === "CONFIRMED";
}

export function rideParticipants<T>(row: { role: string; author: T; requester: T | null }) {
  return row.role === "DRIVER" ? [row.author, row.requester] : [row.requester, row.author];
}

const CAMPUS_LABELS: Record<string, string> = {
  CS1_QUANG_TRUNG: "CS1 Võ Oanh",
  CS2_THU_DUC: "CS2 Thủ Đức",
  CS3_TO_KY: "CS3 Tô Ký",
};

const DIRECTION_LABELS: Record<string, string> = {
  TO_CAMPUS: "Đến cơ sở",
  FROM_CAMPUS: "Từ cơ sở về",
  CAMPUS_TO_CAMPUS: "Giữa 2 cơ sở",
};

const ROLE_LABELS: Record<string, string> = {
  DRIVER: "Tài xế",
  PASSENGER: "Người đi ghép",
};

export interface BuildResolvePayloadInput {
  reportId?: string;
  status: RideReportResolutionStatus;
  closePost: boolean;
  note?: string | null;
}

export interface ResolveRideReportPayload {
  p_report_id?: string;
  p_status: RideReportResolutionStatus;
  p_close_post: boolean;
  p_note: string;
}

export function normalizeReportFilter(value: unknown): RideReportFilter {
  if (typeof value !== "string") return "OPEN";
  const normalized = value.trim().toUpperCase();
  return (REPORT_FILTERS as readonly string[]).includes(normalized)
    ? (normalized as RideReportFilter)
    : "OPEN";
}

export function reasonLabel(reason: string | null | undefined): string {
  if (!reason) return REASON_LABELS.OTHER;
  const key = reason.trim().toUpperCase() as RideReportReason;
  return REASON_LABELS[key] ?? reason;
}

export function reportStatusLabel(status: string | null | undefined): string {
  if (!status) return "Chưa rõ";
  const key = status.trim().toUpperCase() as RideReportStatus;
  return REPORT_STATUS_LABELS[key] ?? status;
}

export function postStatusLabel(status: string | null | undefined): string {
  if (!status) return "Chưa rõ";
  const key = status.trim().toUpperCase();
  return POST_STATUS_LABELS[key] ?? status;
}

export function campusLabel(code: string | null | undefined): string {
  if (!code || !code.trim()) return "Chưa rõ cơ sở";
  const key = code.trim().toUpperCase();
  return CAMPUS_LABELS[key] ?? code;
}

export function directionLabel(direction: string | null | undefined): string {
  if (!direction) return "Chưa rõ hướng";
  const key = direction.trim().toUpperCase();
  return DIRECTION_LABELS[key] ?? direction;
}

export function roleLabel(role: string | null | undefined): string {
  if (!role) return "Chưa rõ vai trò";
  const key = role.trim().toUpperCase();
  return ROLE_LABELS[key] ?? role;
}

export function formatMatchRate(confirmed: number, total: number): string {
  if (!Number.isFinite(confirmed) || !Number.isFinite(total) || total <= 0) {
    return "—";
  }
  const boundedConfirmed = Math.max(0, Math.min(confirmed, total));
  return `${Math.round((boundedConfirmed / total) * 100)}%`;
}

export function buildResolvePayload(input: BuildResolvePayloadInput): ResolveRideReportPayload {
  const payload: ResolveRideReportPayload = {
    p_status: input.status,
    p_close_post: Boolean(input.closePost),
    p_note: (input.note ?? "").trim(),
  };
  if (typeof input.reportId === "string" && input.reportId.trim().length > 0) {
    payload.p_report_id = input.reportId.trim();
  }
  return payload;
}

export function formatRideTripSummary(
  post:
    | Pick<
        RidePostSummary,
        "area_label" | "direction" | "origin_campus" | "destination_campus"
      >
    | null
    | undefined
): string {
  if (!post) return "Không gắn chuyến";
  const parts: string[] = [];
  if (post.direction === "CAMPUS_TO_CAMPUS") {
    parts.push(`${campusLabel(post.origin_campus)} -> ${campusLabel(post.destination_campus)}`);
  } else if (post.direction === "FROM_CAMPUS") {
    parts.push(`${campusLabel(post.origin_campus)} -> ${post.area_label?.trim() || "Điểm đến"}`);
  } else if (post.direction === "TO_CAMPUS") {
    parts.push(`${post.area_label?.trim() || "Điểm đón"} -> ${campusLabel(post.destination_campus)}`);
  } else if (post.area_label?.trim()) {
    parts.push(post.area_label.trim());
  } else {
    parts.push(campusLabel(post.destination_campus || post.origin_campus));
  }
  return parts.join(" · ");
}

export function formatVietnamTimestamp(value: string | null | undefined): string {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return date.toLocaleString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" });
}

/** The capability never goes into the URL path or query sent to the web server. */
export function tripToken(fragment: string): string | null {
  return /^#[a-f0-9]{64}$/.test(fragment) ? fragment.slice(1) : null;
}

export function incidentVisible(
  issue: { mine: boolean; closed?: string; consent?: string; until?: string },
  now: number,
): boolean {
  return issue.mine && !issue.closed && !!issue.consent && !!issue.until &&
    Date.parse(issue.consent) > now && Date.parse(issue.until) > now;
}
