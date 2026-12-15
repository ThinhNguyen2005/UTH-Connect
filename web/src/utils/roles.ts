export type AppUserRole = "admin" | "lecturer" | "organizer" | "student";

export function normalizeRole(role: string | null | undefined): AppUserRole {
  const normalized = (role ?? "").trim().toLowerCase();
  if (
    normalized === "admin" ||
    normalized === "lecturer" ||
    normalized === "organizer" ||
    normalized === "student"
  ) {
    return normalized;
  }
  return "student";
}

export function canManageEvents(
  role: AppUserRole | string | null | undefined
): boolean {
  const r = normalizeRole(role);
  return r === "organizer" || r === "admin";
}

export function canScanStudentTickets(
  role: AppUserRole | string | null | undefined
): boolean {
  return canManageEvents(role);
}

export function canPublishAnnouncements(
  role: AppUserRole | string | null | undefined
): boolean {
  const r = normalizeRole(role);
  return r === "lecturer" || r === "admin";
}

export function canAccessAdminConsole(
  role: AppUserRole | string | null | undefined
): boolean {
  return normalizeRole(role) === "admin";
}

export function canAccessAdminRoute(
  role: AppUserRole | string | null | undefined,
  pathname: string | null | undefined
): boolean {
  const r = normalizeRole(role);
  const cleanPath = (pathname ?? "").replace(/\/+$/, "") || "/";
  if (r === "admin") return true;
  if (r === "lecturer") return cleanPath === "/admin/announcements";
  if (r === "organizer") return cleanPath === "/admin/events";
  return false;
}

export interface RoleMetadata {
  label: string;
  shortLabel: string;
  summary: string;
  badgeClass: string;
  workspaceHref: string | null;
  workspaceLabel: string | null;
}

export const ROLE_META: Record<AppUserRole, RoleMetadata> = {
  student: {
    label: "Sinh viên UTH",
    shortLabel: "Sinh viên",
    summary:
      "Đăng ký sự kiện, mở vé QR & tự điểm danh; xem thông báo, đăng tin trọ, chợ sách và gửi báo cáo sự cố cá nhân.",
    badgeClass: "bg-emerald-50 text-emerald-700",
    workspaceHref: null,
    workspaceLabel: null,
  },
  organizer: {
    label: "Ban tổ chức sự kiện",
    shortLabel: "Ban tổ chức",
    summary:
      "Tạo, sửa, xuất bản sự kiện của mình; phát QR điểm danh sự kiện, quét vé QR sinh viên & xuất CSV danh sách tham gia.",
    badgeClass: "bg-amber-50 text-amber-800",
    workspaceHref: "/admin/events",
    workspaceLabel: "Quản lý Sự kiện BTC",
  },
  lecturer: {
    label: "Giảng viên",
    shortLabel: "Giảng viên",
    summary:
      "Phát hành thông báo học vụ / lịch thi toàn trường và gửi thông báo cá nhân theo MSSV/Email tới sinh viên.",
    badgeClass: "bg-sky-50 text-sky-800",
    workspaceHref: "/admin/announcements",
    workspaceLabel: "Phát hành Thông báo",
  },
  admin: {
    label: "Quản trị viên (Admin)",
    shortLabel: "Quản trị viên",
    summary:
      "Toàn quyền quản trị RBAC, duyệt MSSV, kiểm duyệt tin trọ / chợ sách, xử lý sự cố và giám sát hệ thống toàn trường.",
    badgeClass: "bg-red-50 text-red-700",
    workspaceHref: "/admin",
    workspaceLabel: "Admin Console",
  },
};

export function getRoleWorkspaceHref(
  role: AppUserRole | string | null | undefined
): string {
  return ROLE_META[normalizeRole(role)].workspaceHref ?? "/";
}

export function getPostLoginRedirect(
  role: AppUserRole | string | null | undefined,
  isVerified: boolean,
  verificationPath = "/student-verification"
): string {
  const r = normalizeRole(role);
  if (r === "admin") return getRoleWorkspaceHref("admin");
  if (!isVerified) return verificationPath;
  return getRoleWorkspaceHref(r);
}
