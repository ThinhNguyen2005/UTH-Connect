import { normalizeEventCampus } from "./eventAdmin";

export type IncidentSeverity = "CRITICAL" | "HIGH" | "MEDIUM" | "LOW";

export type IncidentStatus =
  | "SUBMITTED"
  | "ACKNOWLEDGED"
  | "IN_PROGRESS"
  | "RESOLVED"
  | "REOPENED"
  | "CLOSED"
  | "REJECTED"
  | "DUPLICATE"
  | "CANCELLED";

export type IncidentStatusGroup =
  | "ALL"
  | "OPEN"
  | "SUBMITTED"
  | "PROCESSING"
  | "RESOLVED"
  | "CLOSED_OTHER";

export interface IncidentRecord {
  id: string;
  code: string;
  campus: string;
  room_code: string;
  location_detail: string | null;
  category: string;
  severity: string;
  title: string;
  description: string;
  image_paths: string[];
  resolution_image_paths?: string[];
  is_anonymous_public?: boolean;
  status: string;
  row_version: number;
  reporter_id: string;
  resolution_note?: string | null;
  rejection_reason?: string | null;
  duplicate_of_id?: string | null;
  created_at: string;
  updated_at?: string;
  resolved_at?: string | null;
}

export interface PublicUrlStorageLike {
  from: (bucket: string) => {
    getPublicUrl: (path: string) => { data: { publicUrl: string } };
  };
}

export const INCIDENT_OPEN_STATUSES: IncidentStatus[] = [
  "SUBMITTED",
  "ACKNOWLEDGED",
  "IN_PROGRESS",
  "REOPENED",
];

export const INCIDENT_SELECT_COLUMNS =
  "id,code,campus,room_code,location_detail,category,severity,title,description,image_paths,resolution_image_paths,is_anonymous_public,status,row_version,reporter_id,resolution_note,rejection_reason,duplicate_of_id,created_at,updated_at,resolved_at";

export const INCIDENT_STATUS_META: Record<
  string,
  { label: string; badgeClass: string; isOpen: boolean }
> = {
  SUBMITTED: {
    label: "Mới gửi",
    badgeClass: "bg-violet-50 text-violet-900 ring-1 ring-inset ring-violet-200",
    isOpen: true,
  },
  ACKNOWLEDGED: {
    label: "Đã tiếp nhận",
    badgeClass: "bg-uth-navy-subtle text-uth-navy",
    isOpen: true,
  },
  IN_PROGRESS: {
    label: "Đang xử lý",
    badgeClass: "bg-cyan-50 text-cyan-950 ring-1 ring-inset ring-cyan-200",
    isOpen: true,
  },
  REOPENED: {
    label: "Mở lại",
    badgeClass: "bg-orange-50 text-orange-900 ring-1 ring-inset ring-orange-200",
    isOpen: true,
  },
  RESOLVED: {
    label: "Đã khắc phục",
    badgeClass: "bg-emerald-50 text-emerald-800",
    isOpen: false,
  },
  CLOSED: {
    label: "Đã đóng",
    badgeClass: "bg-slate-100 text-slate-600",
    isOpen: false,
  },
  REJECTED: {
    label: "Từ chối",
    badgeClass: "bg-red-50 text-red-700",
    isOpen: false,
  },
  DUPLICATE: {
    label: "Trùng lặp",
    badgeClass: "bg-slate-100 text-slate-600",
    isOpen: false,
  },
  CANCELLED: {
    label: "Đã hủy",
    badgeClass: "bg-slate-100 text-slate-600",
    isOpen: false,
  },
};

export const INCIDENT_SEVERITY_META: Record<
  string,
  { label: string; badgeClass: string; rank: number }
> = {
  CRITICAL: {
    label: "Khẩn cấp",
    badgeClass: "bg-red-50 text-red-900 ring-1 ring-inset ring-red-200",
    rank: 4,
  },
  HIGH: {
    label: "Cao",
    badgeClass: "bg-orange-100 text-orange-950 ring-1 ring-inset ring-orange-300",
    rank: 3,
  },
  MEDIUM: {
    label: "Trung bình",
    badgeClass: "bg-blue-50 text-blue-950 ring-1 ring-inset ring-blue-200",
    rank: 2,
  },
  LOW: {
    label: "Thấp",
    badgeClass: "bg-slate-100 text-slate-800 ring-1 ring-inset ring-slate-300",
    rank: 1,
  },
};

export const INCIDENT_SEVERITY_ORDER: IncidentSeverity[] = [
  "CRITICAL",
  "HIGH",
  "MEDIUM",
  "LOW",
];

export const INCIDENT_CATEGORY_LABEL: Record<string, string> = {
  DOOR_LOCK: "Cửa & Khóa",
  ELECTRICAL: "Điện & Đèn",
  WATER_PLUMBING: "Nước & Đường ống",
  AC_FAN: "Máy lạnh & Quạt",
  PROJECTOR_IT: "Máy chiếu & CNTT",
  FURNITURE: "Bàn ghế & Nội thất",
  HYGIENE: "Vệ sinh",
  SAFETY: "An toàn",
  OTHER: "Khác",
};

export const INCIDENT_RESOLUTION_PRESETS = [
  "Đã sửa chữa, thiết bị hoạt động bình thường.",
  "Đã thay mới vật tư / thiết bị hư hỏng.",
  "Đã kiểm tra và xử lý xong hiện trường.",
] as const;

export const INCIDENT_REJECTION_PRESETS = [
  "Không thuộc phạm vi cơ sở vật chất trường.",
  "Thông tin vị trí / thiết bị chưa đủ để xác minh.",
  "Đã kiểm tra thực tế, thiết bị hoạt động bình thường.",
] as const;

const UUID_PATTERN =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isValidIncidentUuid(value: unknown): value is string {
  return typeof value === "string" && UUID_PATTERN.test(value);
}

export function getIncidentStatusMeta(status: string) {
  return (
    INCIDENT_STATUS_META[status] ?? {
      label: status,
      badgeClass: "bg-slate-100 text-slate-600",
      isOpen: false,
    }
  );
}

export function getIncidentSeverityMeta(severity: string) {
  return (
    INCIDENT_SEVERITY_META[severity] ?? {
      label: severity,
      badgeClass: "bg-slate-100 text-slate-600",
      rank: 0,
    }
  );
}

export function getIncidentCategoryLabel(category: string | null | undefined): string {
  if (!category) return "Khác";
  return INCIDENT_CATEGORY_LABEL[category] ?? category;
}

export function getQuickIncidentAction(
  status: string
): { targetStatus: "ACKNOWLEDGED" | "IN_PROGRESS"; label: string } | null {
  if (status === "SUBMITTED") {
    return { targetStatus: "ACKNOWLEDGED", label: "Tiếp nhận" };
  }
  if (status === "ACKNOWLEDGED" || status === "REOPENED") {
    return { targetStatus: "IN_PROGRESS", label: "Bắt đầu xử lý" };
  }
  return null;
}

const SAFE_OBJECT_KEY = /^[0-9a-f-]+\/[0-9a-f-]+\.(?:webp|png|jpe?g)$/i;

export function isSafeIncidentImagePath(path: unknown): path is string {
  return (
    typeof path === "string" &&
    !path.includes("..") &&
    SAFE_OBJECT_KEY.test(path)
  );
}

export function resolveIncidentImageUrls(
  storage: PublicUrlStorageLike,
  paths: unknown
): string[] {
  if (!Array.isArray(paths)) return [];
  const bucket = storage.from("media_uploads");
  return paths
    .filter((path): path is string => isSafeIncidentImagePath(path))
    .map((path) => bucket.getPublicUrl(path).data.publicUrl)
    .filter(Boolean);
}

export function formatIncidentDateTime(iso: string | null | undefined): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleString("vi-VN", {
    timeZone: "Asia/Ho_Chi_Minh",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function matchesStatusGroup(
  status: string,
  group: IncidentStatusGroup
): boolean {
  switch (group) {
    case "ALL":
      return true;
    case "OPEN":
      return getIncidentStatusMeta(status).isOpen;
    case "SUBMITTED":
      return status === "SUBMITTED";
    case "PROCESSING":
      return (
        status === "ACKNOWLEDGED" ||
        status === "IN_PROGRESS" ||
        status === "REOPENED"
      );
    case "RESOLVED":
      return status === "RESOLVED" || status === "CLOSED";
    case "CLOSED_OTHER":
      return (
        status === "REJECTED" ||
        status === "DUPLICATE" ||
        status === "CANCELLED"
      );
  }
}

export interface IncidentFilterCriteria {
  severity: "ALL" | IncidentSeverity;
  statusGroup: IncidentStatusGroup;
  campus: string;
  search: string;
}

function toTimestampMs(iso: string | null | undefined): number {
  if (!iso) return 0;
  const parsed = Date.parse(iso);
  return Number.isFinite(parsed) ? parsed : 0;
}

export function filterAndSortIncidents(
  items: IncidentRecord[],
  criteria: IncidentFilterCriteria
): IncidentRecord[] {
  const query = criteria.search.trim().toLocaleLowerCase("vi");
  const campusFilter = criteria.campus.trim();

  const filtered = items.filter((item) => {
    if (criteria.severity !== "ALL" && item.severity !== criteria.severity) {
      return false;
    }
    if (!matchesStatusGroup(item.status, criteria.statusGroup)) {
      return false;
    }
    if (campusFilter && campusFilter !== "ALL") {
      const trimmedCampus = (item.campus ?? "").trim();
      const matchesCampus =
        trimmedCampus === campusFilter ||
        normalizeEventCampus(trimmedCampus) === campusFilter;
      if (!matchesCampus) return false;
    }
    if (!query) return true;
    const haystack = [
      item.code,
      item.campus,
      item.room_code,
      item.location_detail ?? "",
      item.title,
      getIncidentCategoryLabel(item.category),
      getIncidentSeverityMeta(item.severity).label,
    ]
      .join(" ")
      .toLocaleLowerCase("vi");
    return haystack.includes(query);
  });

  return filtered.sort((a, b) => {
    const aOpen = getIncidentStatusMeta(a.status).isOpen ? 1 : 0;
    const bOpen = getIncidentStatusMeta(b.status).isOpen ? 1 : 0;
    if (aOpen !== bOpen) return bOpen - aOpen;

    if (aOpen === 1) {
      const rankDiff =
        getIncidentSeverityMeta(b.severity).rank -
        getIncidentSeverityMeta(a.severity).rank;
      if (rankDiff !== 0) return rankDiff;
    }

    return toTimestampMs(b.created_at) - toTimestampMs(a.created_at);
  });
}

// Excel treats fields beginning with formula characters as executable formulas.
export function csvCell(value: unknown): string {
  const str = value == null ? "" : String(value);
  const safe = /^[\s\u0000-\u001f]*[=+@-]/.test(str) ? `'${str}` : str;
  return `"${safe.replace(/"/g, '""')}"`;
}

export function buildIncidentsCsv(items: IncidentRecord[]): string {
  const rows = [
    [
      "Mã phiếu",
      "Cơ sở",
      "Phòng",
      "Hạng mục",
      "Tiêu đề",
      "Mức độ",
      "Trạng thái",
      "Thời gian gửi",
    ],
    ...items.map((item) => [
      item.code,
      item.campus,
      item.room_code,
      getIncidentCategoryLabel(item.category),
      item.title,
      getIncidentSeverityMeta(item.severity).label,
      getIncidentStatusMeta(item.status).label,
      item.created_at,
    ]),
  ];
  return "\ufeff" + rows.map((row) => row.map(csvCell).join(",")).join("\r\n");
}

function extractErrorUpper(rawError: unknown): string {
  const text =
    rawError instanceof Error
      ? rawError.message
      : typeof rawError === "object" && rawError !== null && "message" in rawError
      ? String((rawError as { message: unknown }).message)
      : String(rawError ?? "");
  return text.toUpperCase();
}

export function isIncidentConflictError(rawError: unknown): boolean {
  return extractErrorUpper(rawError).includes("INCIDENT_CONFLICT");
}

export function describeIncidentAdminError(rawError: unknown): string {
  const upper = extractErrorUpper(rawError);

  if (upper.includes("INCIDENT_CONFLICT")) {
    return "Phiếu vừa được cập nhật bởi quản trị viên hoặc người gửi khác. Đã tải lại dữ liệu mới nhất.";
  }
  if (upper.includes("INCIDENT_NOTE_TOO_LONG")) {
    return "Ghi chú xử lý không được vượt quá 1000 ký tự.";
  }
  if (upper.includes("INCIDENT_NOTE_REQUIRED")) {
    return "Vui lòng chọn hoặc nhập ghi chú xử lý.";
  }
  if (upper.includes("INCIDENT_INVALID_DUPLICATE")) {
    return "Vui lòng chọn phiếu gốc hợp lệ để gộp trùng.";
  }
  if (upper.includes("INCIDENT_INVALID_TRANSITION")) {
    return "Trạng thái phiếu đã thay đổi nên không thể thực hiện thao tác này.";
  }
  if (
    upper.includes("INCIDENT_FORBIDDEN") ||
    upper.includes("INCIDENT_UNAUTHENTICATED")
  ) {
    return "Bạn không có quyền thực hiện thao tác này.";
  }
  if (upper.includes("INCIDENT_NOT_FOUND")) {
    return "Không tìm thấy phiếu báo cáo sự cố.";
  }
  return "Không cập nhật được trạng thái. Vui lòng thử lại.";
}

export type IncidentListViewState =
  | "loading"
  | "error"
  | "empty"
  | "filtered_empty"
  | "content";

export function resolveIncidentListViewState(params: {
  loading: boolean;
  hasLoadedOnce: boolean;
  totalCount: number;
  filteredCount: number;
  loadError: string | null;
}): IncidentListViewState {
  const { loading, hasLoadedOnce, totalCount, filteredCount, loadError } = params;
  if (loading && totalCount === 0) return "loading";
  if (loadError && totalCount === 0) return "error";
  if (totalCount === 0) return hasLoadedOnce ? "empty" : "loading";
  if (filteredCount === 0) return "filtered_empty";
  return "content";
}
