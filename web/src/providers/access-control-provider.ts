import { AccessControlProvider } from "@refinedev/core";
import { authProvider, AppUserRole } from "./auth-provider";

export const accessControlProvider: AccessControlProvider = {
  can: async ({ resource, action, params }) => {
    const role = (await authProvider.getPermissions?.()) as
      | AppUserRole
      | null
      | undefined;

    if (!role) {
      return {
        can: false,
        reason: "Vui lòng đăng nhập để tiếp tục.",
      };
    }

    // 1. Super Admin: full access
    if (role === "admin") {
      return { can: true };
    }

    // 2. Organizer: manages own events and event attendance/QR only
    if (role === "organizer") {
      if (
        resource === "users" ||
        resource === "profiles" ||
        resource === "user_roles" ||
        resource === "student_verification_requests" ||
        resource === "reports"
      ) {
        return {
          can: false,
          reason:
            "Chỉ Quản trị viên (Admin) mới có quyền quản lý người dùng, duyệt MSSV và xuất báo cáo tổng hợp.",
        };
      }

      if (resource === "events" || resource === "registrations" || resource === "attendance") {
        return { can: true };
      }

      if (resource === "notifications") {
        if (action === "list" || action === "show") return { can: true };
        return {
          can: false,
          reason:
            "Ban tổ chức chỉ quản lý sự kiện và điểm danh; quyền đăng thông báo toàn trường thuộc Giảng viên và Quản trị viên.",
        };
      }

      if (resource === "housing_posts" || resource === "book_listings" || resource === "incident_reports") {
        if (
          action === "list" ||
          action === "show" ||
          action === "create" ||
          action === "edit" ||
          action === "delete"
        ) {
          return { can: true };
        }
      }

      if (action === "list" || action === "show") {
        return { can: true };
      }
      return { can: false, reason: "Bạn không có quyền thực hiện thao tác này." };
    }

    // 3. Lecturer: publishes campus-wide & targeted academic announcements only
    if (role === "lecturer") {
      if (
        resource === "users" ||
        resource === "profiles" ||
        resource === "user_roles" ||
        resource === "student_verification_requests" ||
        resource === "reports"
      ) {
        return {
          can: false,
          reason:
            "Chỉ Quản trị viên (Admin) mới có quyền quản lý người dùng, duyệt MSSV và xuất báo cáo tổng hợp.",
        };
      }

      if (resource === "notifications") {
        return { can: true };
      }

      if (resource === "events") {
        if (action === "list" || action === "show") return { can: true };
        return {
          can: false,
          reason:
            "Giảng viên không tạo hoặc chỉnh sửa sự kiện CLB; quyền này thuộc Ban tổ chức và Quản trị viên.",
        };
      }

      if (resource === "housing_posts" || resource === "book_listings" || resource === "incident_reports") {
        if (
          action === "list" ||
          action === "show" ||
          action === "create" ||
          action === "edit" ||
          action === "delete"
        ) {
          return { can: true };
        }
      }

      if (action === "list" || action === "show") {
        return { can: true };
      }
      return { can: false, reason: "Bạn không có quyền thực hiện thao tác này." };
    }

    // 3. Student:
    if (role === "student") {
      // Notifications & Events: Read-only
      if (resource === "notifications" || resource === "events") {
        if (action === "list" || action === "show") return { can: true };
        return {
          can: false,
          reason: "Sinh viên không có quyền đăng hoặc chỉnh sửa thông báo / sự kiện của trường.",
        };
      }

      // Housing Posts: Can view, create, edit own
      if (resource === "housing_posts") {
        if (action === "list" || action === "show" || action === "create") return { can: true };
        if (action === "edit" || action === "delete") {
          // Handled by RLS on database or params.id check
          return { can: true };
        }
      }

      // Book Listings: Can view, create, edit, delete own
      if (resource === "book_listings") {
        if (action === "list" || action === "show" || action === "create") return { can: true };
        if (action === "edit" || action === "delete") {
          // Handled by RLS on database
          return { can: true };
        }
      }

      // Users / Admin settings: Blocked completely
      if (resource === "users" || resource === "profiles" || resource === "user_roles" || resource === "student_verification_requests") {
        return {
          can: false,
          reason: "Khu vực này chỉ dành riêng cho Ban Quản trị.",
        };
      }
    }

    // Fail-closed: deny any undeclared resource/action pair by default.
    return {
      can: false,
      reason: "Bạn không có quyền thực hiện thao tác này.",
    };
  },
};
