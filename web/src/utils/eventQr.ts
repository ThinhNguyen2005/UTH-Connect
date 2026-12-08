export type ScannedQrKind =
  | { kind: "event"; token: string }
  | { kind: "student_ticket"; token: string }
  | { kind: "unrecognized" };

export type QrErrorCode =
  | "INVALID_QR"
  | "QR_EXPIRED"
  | "EVENT_QR_EXPIRED"
  | "CHECKIN_NOT_OPEN"
  | "CHECKIN_NOT_STARTED"
  | "CHECKIN_CLOSED"
  | "ALREADY_CHECKED_IN"
  | "NOT_REGISTERED"
  | "REGISTRATION_CANCELLED"
  | "TICKET_UNAVAILABLE"
  | "STUDENT_NOT_VERIFIED"
  | "EVENT_NOT_FOUND"
  | "EVENT_NOT_PUBLISHED"
  | "EVENT_CANCELLED"
  | "EVENT_COMPLETED"
  | "EVENT_FULL"
  | "REGISTRATION_CLOSED"
  | "FORBIDDEN"
  | "AUTH_REQUIRED"
  | "WRONG_QR_TYPE_FOR_STUDENT"
  | "WRONG_QR_TYPE_FOR_ORGANIZER"
  | "EVENT_QR_RPC_MISSING"
  | "NETWORK"
  | "UNKNOWN";

export interface EventCheckInQrPayload {
  token: string;
  event_id: string;
  event_title: string;
  expires_at: string;
  ttl_seconds: number;
}

export type TwoWayScanResult =
  | {
      outcome: "checked_in";
      eventTitle?: string;
      checkedInAt: string;
      direction: "student_self" | "organizer_scan";
    }
  | {
      outcome: "already_checked_in";
      eventTitle?: string;
      checkedInAt: string;
      direction: "student_self" | "organizer_scan";
    }
  | {
      outcome: "error";
      code: QrErrorCode;
      message: string;
    };

export interface RpcCapableClient {
  rpc: (
    fn: string,
    args: Record<string, unknown>
  ) => PromiseLike<{ data: unknown; error: unknown }>;
}

const MAX_TOKEN_LENGTH = 350;
const UUID_REGEX = /^[0-9a-fA-F-]{36}$/;
const EPOCH_REGEX = /^[0-9]{10,11}$/;
const NONCE_HEX_REGEX = /^[0-9a-fA-F]{32}$/;
const HMAC_HEX_REGEX = /^[0-9a-fA-F]{64}$/;

export function classifyScannedQr(raw: string): ScannedQrKind {
  const trimmed = raw.trim();
  if (!trimmed || trimmed.length > MAX_TOKEN_LENGTH) {
    return { kind: "unrecognized" };
  }
  const parts = trimmed.split(".");

  if (
    parts.length === 5 &&
    parts[0] === "EVQR" &&
    UUID_REGEX.test(parts[1]) &&
    EPOCH_REGEX.test(parts[2]) &&
    NONCE_HEX_REGEX.test(parts[3]) &&
    HMAC_HEX_REGEX.test(parts[4])
  ) {
    return { kind: "event", token: trimmed };
  }

  if (
    parts.length === 3 &&
    UUID_REGEX.test(parts[0]) &&
    UUID_REGEX.test(parts[1]) &&
    HMAC_HEX_REGEX.test(parts[2])
  ) {
    return { kind: "student_ticket", token: trimmed };
  }

  if (
    parts.length === 5 &&
    UUID_REGEX.test(parts[0]) &&
    UUID_REGEX.test(parts[1]) &&
    EPOCH_REGEX.test(parts[2]) &&
    NONCE_HEX_REGEX.test(parts[3]) &&
    HMAC_HEX_REGEX.test(parts[4])
  ) {
    return { kind: "student_ticket", token: trimmed };
  }

  return { kind: "unrecognized" };
}

const KNOWN_ERROR_TOKENS: Exclude<QrErrorCode, "NETWORK" | "UNKNOWN" | "EVENT_QR_RPC_MISSING">[] = [
  "WRONG_QR_TYPE_FOR_ORGANIZER",
  "WRONG_QR_TYPE_FOR_STUDENT",
  "REGISTRATION_CANCELLED",
  "STUDENT_NOT_VERIFIED",
  "EVENT_NOT_PUBLISHED",
  "CHECKIN_NOT_STARTED",
  "REGISTRATION_CLOSED",
  "ALREADY_CHECKED_IN",
  "TICKET_UNAVAILABLE",
  "EVENT_QR_EXPIRED",
  "CHECKIN_NOT_OPEN",
  "EVENT_CANCELLED",
  "EVENT_COMPLETED",
  "EVENT_NOT_FOUND",
  "CHECKIN_CLOSED",
  "NOT_REGISTERED",
  "AUTH_REQUIRED",
  "EVENT_FULL",
  "INVALID_QR",
  "QR_EXPIRED",
  "FORBIDDEN",
].sort((a, b) => b.length - a.length) as Exclude<
  QrErrorCode,
  "NETWORK" | "UNKNOWN" | "EVENT_QR_RPC_MISSING"
>[];

function extractRawErrorText(rawError: unknown): string {
  if (!rawError) return "";
  if (typeof rawError === "string") return rawError;
  if (rawError instanceof Error) return rawError.message || "";
  if (typeof rawError === "object") {
    const obj = rawError as Record<string, unknown>;
    return [obj.code, obj.message, obj.details, obj.hint, obj.error_description]
      .filter((v): v is string => typeof v === "string" && v.trim().length > 0)
      .join(" ");
  }
  return String(rawError);
}

export function parseQrErrorCode(rawError: unknown): QrErrorCode {
  const rawText = extractRawErrorText(rawError);
  if (!rawText) return "UNKNOWN";
  const upper = rawText.toUpperCase();

  for (const token of KNOWN_ERROR_TOKENS) {
    if (upper.includes(token)) return token;
  }

  if (upper.includes("PGRST202") || upper.includes("COULD NOT FIND THE FUNCTION")) {
    return "EVENT_QR_RPC_MISSING";
  }

  if (
    upper.includes("FAILED TO FETCH") ||
    upper.includes("NETWORKERROR") ||
    upper.includes("NETWORK REQUEST FAILED") ||
    upper.includes("ERR_INTERNET_DISCONNECTED")
  ) {
    return "NETWORK";
  }

  return "UNKNOWN";
}

export function formatQrErrorMessage(code: QrErrorCode, fallback?: string): string {
  switch (code) {
    case "INVALID_QR":
      return "Mã QR không hợp lệ: không thuộc hệ thống điểm danh UTH Connect hoặc mã đã bị thay đổi.";
    case "QR_EXPIRED":
      return "Mã QR vé đã hết hạn — nhờ sinh viên mở lại vé để lấy mã mới.";
    case "EVENT_QR_EXPIRED":
      return "Mã QR sự kiện đã hết hạn — hãy yêu cầu Ban tổ chức làm mới mã QR rồi quét lại.";
    case "CHECKIN_NOT_OPEN":
      return "Chưa tới giờ điểm danh: chỉ quét được từ 30 phút trước khi bắt đầu đến 30 phút sau khi kết thúc.";
    case "CHECKIN_NOT_STARTED":
      return "Chưa tới giờ điểm danh — cổng điểm danh mở từ 30 phút trước giờ bắt đầu sự kiện.";
    case "CHECKIN_CLOSED":
      return "Đã hết thời gian điểm danh (quá 30 phút sau khi sự kiện kết thúc).";
    case "ALREADY_CHECKED_IN":
      return "Sinh viên này đã điểm danh cho sự kiện rồi.";
    case "NOT_REGISTERED":
      return "Sinh viên chưa đăng ký sự kiện này nên không thể điểm danh.";
    case "REGISTRATION_CANCELLED":
      return "Bạn đã hủy đăng ký sự kiện này trước đó nên không thể điểm danh.";
    case "TICKET_UNAVAILABLE":
      return "Vé không còn hiệu lực hoặc sự kiện chưa được xuất bản.";
    case "STUDENT_NOT_VERIFIED":
      return "Tài khoản chưa xác nhận mã số sinh viên nên chưa thể điểm danh.";
    case "EVENT_NOT_FOUND":
      return "Không tìm thấy sự kiện — có thể sự kiện đã bị xoá.";
    case "EVENT_NOT_PUBLISHED":
      return "Sự kiện đang ở trạng thái bản nháp, chưa xuất bản nên chưa thể tạo mã hoặc điểm danh.";
    case "EVENT_CANCELLED":
      return "Sự kiện này đã bị hủy nên không thể tạo mã hoặc điểm danh.";
    case "EVENT_COMPLETED":
      return "Sự kiện đã kết thúc nên đã đóng điểm danh.";
    case "EVENT_FULL":
      return "Sự kiện đã hết chỗ, không nhận thêm đăng ký.";
    case "REGISTRATION_CLOSED":
      return "Đăng ký cho sự kiện này đã đóng.";
    case "FORBIDDEN":
      return "Tài khoản của bạn không có quyền thực hiện thao tác này.";
    case "AUTH_REQUIRED":
      return "Phiên đăng nhập đã hết hạn — hãy đăng nhập lại rồi thử lại.";
    case "WRONG_QR_TYPE_FOR_STUDENT":
      return "Đây là mã QR vé sinh viên (dành cho Ban tổ chức quét). Hãy quét mã QR sự kiện do Ban tổ chức chiếu để tự điểm danh.";
    case "WRONG_QR_TYPE_FOR_ORGANIZER":
      return "Đây là mã QR sự kiện dành cho sinh viên tự quét, không phải mã vé của sinh viên.";
    case "EVENT_QR_RPC_MISSING":
      return "Máy chủ Supabase chưa cập nhật hàm QR sự kiện (cần chạy migration mới nhất).";
    case "NETWORK":
      return "Không kết nối được máy chủ. Kiểm tra kết nối mạng rồi thử lại.";
    case "UNKNOWN":
      return fallback?.trim() || "Đã xảy ra lỗi không xác định khi xử lý mã QR.";
  }
}

export function formatCheckInTimeVN(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString("vi-VN", {
    timeZone: "Asia/Ho_Chi_Minh",
    hour: "2-digit",
    minute: "2-digit",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  });
}

export async function executeTwoWayQrScan(
  client: RpcCapableClient,
  rawToken: string,
  userRole: string
): Promise<TwoWayScanResult> {
  const classified = classifyScannedQr(rawToken);
  if (classified.kind === "unrecognized") {
    return {
      outcome: "error",
      code: "INVALID_QR",
      message: formatQrErrorMessage("INVALID_QR"),
    };
  }

  const normalizedRole = (userRole || "student").toLowerCase();
  const isEventStaff = normalizedRole === "organizer" || normalizedRole === "admin";
  if (classified.kind === "student_ticket" && !isEventStaff) {
    return {
      outcome: "error",
      code: "WRONG_QR_TYPE_FOR_STUDENT",
      message: formatQrErrorMessage("WRONG_QR_TYPE_FOR_STUDENT"),
    };
  }

  const direction =
    classified.kind === "event" ? "student_self" : "organizer_scan";
  const rpcName =
    classified.kind === "event"
      ? "self_check_in_event_qr"
      : "check_in_ticket_qr_with_result";

  try {
    const { data, error } = await client.rpc(rpcName, {
      p_token: classified.token,
    });
    if (error) {
      const code = parseQrErrorCode(error);
      return {
        outcome: "error",
        code,
        message: formatQrErrorMessage(code, extractRawErrorText(error)),
      };
    }

    const payload = data !== null && typeof data === "object" && !Array.isArray(data)
      ? data
      : {};
    const status = "status" in payload ? payload.status : undefined;
    const checkedInAt =
      "checked_in_at" in payload && typeof payload.checked_in_at === "string"
        ? payload.checked_in_at
        : "";
    const eventTitle =
      "event_title" in payload && typeof payload.event_title === "string"
        ? payload.event_title
        : undefined;

    if (status === "CHECKED_IN") {
      return {
        outcome: "checked_in",
        eventTitle,
        checkedInAt,
        direction,
      };
    }
    if (status === "ALREADY_CHECKED_IN") {
      return {
        outcome: "already_checked_in",
        eventTitle,
        checkedInAt,
        direction,
      };
    }

    return {
      outcome: "error",
      code: "UNKNOWN",
      message: "Phản hồi điểm danh từ máy chủ không hợp lệ.",
    };
  } catch (err) {
    const code = parseQrErrorCode(err);
    return {
      outcome: "error",
      code,
      message: formatQrErrorMessage(code, extractRawErrorText(err)),
    };
  }
}
