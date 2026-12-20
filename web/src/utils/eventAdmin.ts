export type CanonicalCampus = "CS1" | "CS2" | "CS3";

export function normalizeEventCampus(
  raw: string | null | undefined
): CanonicalCampus | null {
  if (!raw) return null;
  const normalized = raw
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/gi, "d")
    .toLowerCase()
    .trim();
  const match = normalized.match(
    /^(?:cs|co\s*so|ca|campus)?\s*([123])(?=$|[\s_(\-,.:/])/
  );
  if (!match) return null;
  return `CS${match[1]}` as CanonicalCampus;
}

export function resolveInitialEventCampus(
  mode: "create" | "edit",
  rawCampus: string | null | undefined
): string {
  if (mode === "create") {
    return "CS1";
  }
  return (rawCampus ?? "").trim();
}

export type AdminEventStatus =
  | "DRAFT"
  | "PUBLISHED"
  | "HAPPENING"
  | "COMPLETED"
  | "CANCELLED";

export function upsertAdminEvent<T extends { id: string; start_at: string }>(
  events: T[],
  updated: T,
): T[] {
  return [...events.filter((event) => event.id !== updated.id), updated].sort(
    (left, right) =>
      right.start_at.localeCompare(left.start_at) || left.id.localeCompare(right.id),
  );
}

export interface EventFormValues {
  title: string;
  description: string;
  location: string;
  campus: string;
  startAt: string;
  endAt: string;
  maxParticipants: number;
  bannerUrl: string;
  registrationDeadline: string;
}

export interface EventStatusAction {
  label: string;
  status: AdminEventStatus;
  tone: "primary" | "neutral" | "danger";
}

const NO_ACTIONS: EventStatusAction[] = [];

export function getEventStatusActions(status: string): EventStatusAction[] {
  switch (status) {
    case "DRAFT":
      return [
        { label: "Xuất bản", status: "PUBLISHED", tone: "primary" },
        { label: "Hủy", status: "CANCELLED", tone: "danger" },
      ];
    case "PUBLISHED":
      return [
        { label: "Bắt đầu", status: "HAPPENING", tone: "primary" },
        { label: "Hủy", status: "CANCELLED", tone: "danger" },
      ];
    case "HAPPENING":
      return [
        { label: "Kết thúc", status: "COMPLETED", tone: "neutral" },
        { label: "Hủy", status: "CANCELLED", tone: "danger" },
      ];
    default:
      return NO_ACTIONS;
  }
}

export function isEventEditable(status: string): boolean {
  return status !== "COMPLETED" && status !== "CANCELLED";
}

export type EventUtilityActionId = "qr" | "roster" | "edit" | "csv";

export interface EventRowActionPlan {
  primaryAction: EventStatusAction | null;
  inlineUtilities: EventUtilityActionId[];
  menuUtilities: EventUtilityActionId[];
  cancelAction: EventStatusAction | null;
}

export function getEventRowActionPlan(status: string): EventRowActionPlan {
  const statusActions = getEventStatusActions(status);
  const primaryAction =
    statusActions.find((action) => action.tone !== "danger") ?? null;
  const cancelAction =
    statusActions.find((action) => action.tone === "danger") ?? null;

  const utilities: EventUtilityActionId[] = [];
  if (status === "PUBLISHED" || status === "HAPPENING") {
    utilities.push("qr");
  }
  if (status !== "DRAFT") {
    utilities.push("roster");
  }
  if (isEventEditable(status)) {
    utilities.push("edit");
  }
  if (
    status === "PUBLISHED" ||
    status === "HAPPENING" ||
    status === "COMPLETED"
  ) {
    utilities.push("csv");
  }

  if (primaryAction || cancelAction) {
    return {
      primaryAction,
      inlineUtilities: [],
      menuUtilities: utilities,
      cancelAction,
    };
  }

  return {
    primaryAction: null,
    inlineUtilities: utilities,
    menuUtilities: [],
    cancelAction: null,
  };
}

export function filterAdminEvents<
  T extends { title: string; status: string; campus?: string | null },
>(
  events: T[],
  filters: { status: string; campus: string; search: string }
): T[] {
  const term = filters.search.trim().toLowerCase();
  return events.filter((event) => {
    if (filters.status !== "ALL" && event.status !== filters.status) {
      return false;
    }
    if (
      filters.campus !== "ALL" &&
      normalizeEventCampus(event.campus) !== filters.campus
    ) {
      return false;
    }
    if (term && !event.title.toLowerCase().includes(term)) {
      return false;
    }
    return true;
  });
}

export function countAdminEventsByStatus<
  T extends { title: string; status: string; campus?: string | null },
>(
  events: T[],
  filters: { campus: string; search: string }
): Record<"ALL" | AdminEventStatus, number> {
  const scoped = filterAdminEvents(events, {
    status: "ALL",
    campus: filters.campus,
    search: filters.search,
  });
  const counts: Record<"ALL" | AdminEventStatus, number> = {
    ALL: scoped.length,
    DRAFT: 0,
    PUBLISHED: 0,
    HAPPENING: 0,
    COMPLETED: 0,
    CANCELLED: 0,
  };
  for (const event of scoped) {
    if (event.status in counts && event.status !== "ALL") {
      counts[event.status as AdminEventStatus] += 1;
    }
  }
  return counts;
}

export function validateEventForm(
  values: EventFormValues,
  options: { requireFutureStart: boolean; requireBanner?: boolean; now?: Date }
): string | null {
  if (values.title.trim().length < 3) {
    return "Tên sự kiện phải có ít nhất 3 ký tự.";
  }
  if (values.location.trim().length === 0) {
    return "Vui lòng nhập địa điểm tổ chức.";
  }
  if (values.campus.trim().length === 0) {
    return "Vui lòng chọn cơ sở tổ chức.";
  }

  const startMs = Date.parse(values.startAt);
  const endMs = Date.parse(values.endAt);
  if (Number.isNaN(startMs) || Number.isNaN(endMs)) {
    return "Thời gian sự kiện không hợp lệ.";
  }
  if (endMs <= startMs) {
    return "Thời gian kết thúc phải sau thời gian bắt đầu.";
  }
  const deadlineText = values.registrationDeadline.trim();
  if (deadlineText.length > 0) {
    const deadlineMs = Date.parse(deadlineText);
    if (Number.isNaN(deadlineMs)) {
      return "Hạn đăng ký không hợp lệ.";
    }
    if (deadlineMs >= startMs) {
      return "Hạn đăng ký phải trước thời gian bắt đầu.";
    }
  }
  if (!Number.isFinite(values.maxParticipants) || values.maxParticipants < 0) {
    return "Sức chứa không được âm.";
  }
  if (options.requireFutureStart) {
    const nowMs = (options.now ?? new Date()).getTime();
    if (startMs <= nowMs) {
      return "Thời gian bắt đầu phải ở tương lai để xuất bản sự kiện.";
    }
  }
  if (options.requireBanner && values.bannerUrl.trim().length === 0) {
    return "Vui lòng chọn ảnh bìa cho sự kiện trước khi xuất bản.";
  }
  return null;
}

export function toCreateEventRpcArgs(
  values: EventFormValues
): Record<string, unknown> {
  return {
    p_title: values.title.trim(),
    p_description: values.description.trim(),
    p_location: values.location.trim(),
    p_campus: values.campus.trim(),
    p_start_at: new Date(values.startAt).toISOString(),
    p_end_at: new Date(values.endAt).toISOString(),
    p_max_participants: Number(values.maxParticipants),
    p_banner_url: values.bannerUrl.trim() || null,
    p_registration_deadline: values.registrationDeadline.trim()
      ? new Date(values.registrationDeadline).toISOString()
      : null,
  };
}

export function toEditEventRpcArgs(
  eventId: string,
  values: EventFormValues
): Record<string, unknown> {
  return {
    p_event_id: eventId,
    ...toCreateEventRpcArgs(values),
  };
}

export type EventRpcCaller = (
  fn: "create_event" | "edit_event" | "set_event_status",
  args: Record<string, unknown>
) => Promise<{ data: unknown; error: unknown }>;

export interface PersistEventOptions {
  mode: "create" | "edit";
  eventId: string | null;
  values: EventFormValues;
  publish: boolean;
}

export interface PersistEventResult {
  eventId: string | null;
  error: string | null;
}

export async function persistEvent(
  rpc: EventRpcCaller,
  options: PersistEventOptions
): Promise<PersistEventResult> {
  const { mode, values, publish } = options;
  let eventId = options.eventId;

  if (mode === "edit") {
    if (!eventId) return { eventId: null, error: "Không tìm thấy sự kiện." };
    const { error } = await rpc("edit_event", toEditEventRpcArgs(eventId, values));
    return { eventId, error: error ? describeEventAdminError(error) : null };
  }

  if (!eventId) {
    const { data, error } = await rpc("create_event", toCreateEventRpcArgs(values));
    if (error || typeof data !== "string" || !data) {
      return { eventId: null, error: describeEventAdminError(error) };
    }
    eventId = data;
  } else {
    // Draft đã tồn tại (ví dụ lần publish trước lỗi): ghi đè giá trị mới nhất
    // trước khi publish để bản nháp không giữ dữ liệu cũ.
    const { error } = await rpc("edit_event", toEditEventRpcArgs(eventId, values));
    if (error) return { eventId, error: describeEventAdminError(error) };
  }

  if (publish) {
    const { error } = await rpc("set_event_status", {
      p_event_id: eventId,
      p_status: "PUBLISHED",
    });
    if (error) return { eventId, error: describeEventAdminError(error) };
  }

  return { eventId, error: null };
}

const ERROR_FALLBACK =
  "Đã xảy ra lỗi khi cập nhật sự kiện. Vui lòng thử lại.";

function extractErrorText(rawError: unknown): string {
  if (!rawError) return "";
  if (typeof rawError === "string") return rawError;
  if (rawError instanceof Error) return rawError.message || "";
  if (typeof rawError === "object") {
    const obj = rawError as Record<string, unknown>;
    return [obj.code, obj.message, obj.details, obj.hint]
      .filter((value): value is string => typeof value === "string")
      .join(" ");
  }
  return String(rawError);
}

export function describeEventAdminError(rawError: unknown): string {
  const text = extractErrorText(rawError).toUpperCase();
  if (!text) return ERROR_FALLBACK;

  if (text.includes("INVALID_EVENT_TRANSITION")) {
    return "Không thể chuyển trạng thái sự kiện theo hướng này.";
  }
  if (text.includes("EVENT_ALREADY_STARTED")) {
    return "Sự kiện đã bắt đầu nên không thể xuất bản.";
  }
  if (text.includes("EVENT_IMAGE_REQUIRED")) {
    return "Vui lòng thêm ảnh bìa trước khi xuất bản sự kiện.";
  }
  if (text.includes("EVENT_LOCKED")) {
    return "Sự kiện đã kết thúc hoặc đã hủy nên không thể chỉnh sửa.";
  }
  if (text.includes("INVALID_EVENT")) {
    return "Thông tin sự kiện không hợp lệ. Vui lòng kiểm tra lại.";
  }
  if (text.includes("EVENT_NOT_FOUND")) {
    return "Không tìm thấy sự kiện.";
  }
  if (text.includes("FORBIDDEN")) {
    return "Bạn không có quyền thực hiện thao tác này.";
  }
  if (text.includes("AUTH_REQUIRED")) {
    return "Vui lòng đăng nhập lại để tiếp tục.";
  }
  if (
    text.includes("PGRST202") ||
    text.includes("COULD NOT FIND THE FUNCTION")
  ) {
    return "Máy chủ chưa cài đặt chức năng quản lý sự kiện. Vui lòng liên hệ quản trị viên.";
  }
  return ERROR_FALLBACK;
}
