import { AuthProvider } from "@refinedev/core";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import {
  hasVerifiedStudentId,
  invalidIdentifierMessage,
  isUniversityEmail,
  normalizeAndValidateUthIdentifier,
  profileUnavailableMessage,
  verificationPath,
  verificationRetryPath,
} from "@/utils/uth-auth";

export type AppUserRole = "admin" | "lecturer" | "organizer" | "student";

export interface AppUserIdentity {
  id: string;
  email: string;
  name: string;
  avatar?: string;
  role: AppUserRole;
  studentId?: string | null;
  studentIdVerified?: boolean;
}

async function loadLiveProfile(userId: string) {
  const { data, error } = await supabaseBrowserClient.from("profiles")
    .select("display_name, avatar_url, role, student_id, student_id_verified")
    .eq("id", userId).maybeSingle();
  if (error) throw error;
  return data;
}

async function getUniversitySession() {
  const { data: { user }, error } = await supabaseBrowserClient.auth.getUser();
  if (error || !user) return null;
  const profile = await loadLiveProfile(user.id).catch(() => null);
  if (!isUniversityEmail(user.email) && profile?.role !== "admin") return null;
  return { user, profile };
}

function normalizeLoginIdentifier(value: string): string | null {
  const trimmed = value.trim().toLowerCase();
  if (!trimmed) return null;
  if (/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
    return trimmed;
  }
  return normalizeAndValidateUthIdentifier(trimmed);
}

function liveRole(role: string | undefined): AppUserRole {
  return role === "admin" || role === "organizer" || role === "lecturer" ? role : "student";
}

export const authProvider: AuthProvider = {
  login: async ({ email, password, providerName }) => {
    try {
      if (providerName === "google") {
        const { data, error } = await supabaseBrowserClient.auth.signInWithOAuth({
          provider: "google",
          options: {
            redirectTo: `${window.location.origin}/auth/callback`,
          },
        });
        if (error) {
          return {
            success: false,
            error: {
              name: "GoogleAuthError",
              message: error.message || "Đăng nhập Google không thành công.",
            },
          };
        }
        if (data?.url) {
          window.location.href = data.url;
          return { success: true };
        }
      }

      if (!email || !password) {
        return {
          success: false,
          error: {
            name: "ValidationError",
            message: "Vui lòng nhập đầy đủ email hoặc MSSV và mật khẩu.",
          },
        };
      }

      const normalizedEmail = normalizeLoginIdentifier(email);
      if (!normalizedEmail) {
        return { success: false, error: { name: "ValidationError", message: invalidIdentifierMessage } };
      }

      const { data, error } = await supabaseBrowserClient.auth.signInWithPassword({
        email: normalizedEmail,
        password,
      });

      if (error) {
        let msg = error.message;
        let errorName = "AuthError";
        if (error.message.includes("Invalid login credentials")) {
          msg = "Tài khoản hoặc mật khẩu không chính xác.";
        } else if (error.message.includes("Email not confirmed")) {
          msg = "Tài khoản chưa được xác nhận email. Vui lòng nhập mã xác thực đã gửi về hộp thư.";
          errorName = "EmailNotConfirmedError";
        } else if (error.status === 429 || error.message.toLowerCase().includes("rate limit")) {
          msg = "Bạn đã thao tác quá nhiều lần. Vui lòng đợi ít phút rồi thử lại.";
        }
        return {
          success: false,
          redirectTo: errorName === "EmailNotConfirmedError"
            ? `/verify-otp?email=${encodeURIComponent(normalizedEmail)}`
            : undefined,
          error: {
            name: errorName,
            message: msg,
          },
        };
      }

      if (data?.user) {
        const profile = await loadLiveProfile(data.user.id);
        const role = liveRole(profile?.role);
        if (!isUniversityEmail(data.user.email) && role !== "admin") {
          await supabaseBrowserClient.auth.signOut({ scope: "local" });
          return {
            success: false,
            error: {
              name: "DomainRestrictionError",
              message: invalidIdentifierMessage,
            },
          };
        }
        return {
          success: true,
          redirectTo: role === "admin" ? "/admin" : (hasVerifiedStudentId(profile) ? "/" : verificationPath),
        };
      }
    } catch (error: any) {
      return {
        success: false,
        error: {
          name: "AuthError",
          message: error?.message || "Đăng nhập thất bại.",
        },
      };
    }

    return {
      success: false,
      error: { message: "Đăng nhập không thành công", name: "AuthError" },
    };
  },

  register: async (params: any) => {
    try {
      const {
        email,
        password,
        name,
        studentId,
        faculty,
        major,
        className,
        phoneNumber,
      } = params || {};

      if (!email || !password) {
        return {
          success: false,
          error: {
            name: "ValidationError",
            message: "Vui lòng nhập email/MSSV và mật khẩu.",
          },
        };
      }

      const cleanEmail = typeof email === "string" ? email.trim().toLowerCase() : "";
      if (!isUniversityEmail(cleanEmail)) {
        return {
          success: false,
          error: {
            name: "ValidationError",
            message: "Vui lòng nhập email sinh viên có đuôi .edu.vn hợp lệ.",
          },
        };
      }
      const normalizedEmail = cleanEmail;

      const cleanStudentId = typeof studentId === "string" ? studentId.trim() : "";
      if (cleanStudentId && !/^[0-9]{8,12}$/.test(cleanStudentId)) {
        return {
          success: false,
          error: {
            name: "ValidationError",
            message: "Mã số sinh viên (MSSV) phải gồm 8–12 chữ số.",
          },
        };
      }

      const derivedStudentId = cleanStudentId || null;

      const { data, error } = await supabaseBrowserClient.auth.signUp({
        email: normalizedEmail,
        password,
        options: {
          data: {
            full_name: name?.trim() || normalizedEmail.split("@")[0],
            display_name: name?.trim() || normalizedEmail.split("@")[0],
            student_id: derivedStudentId,
            studentId: derivedStudentId,
            faculty: faculty?.trim() || null,
            major: major?.trim() || null,
            class_name: className?.trim() || null,
            className: className?.trim() || null,
            phone_number: phoneNumber?.trim() || null,
            phoneNumber: phoneNumber?.trim() || null,
          },
          emailRedirectTo: `${typeof window !== "undefined" ? window.location.origin : ""}/auth/callback`,
        },
      });

      if (error) {
        let msg = error.message;
        if (error.message.includes("User already registered")) {
          msg = "Email này đã được đăng ký tài khoản.";
        } else if (error.message.includes("Password should be at least")) {
          msg = "Mật khẩu phải có tối thiểu 6 ký tự.";
        } else if (error.status === 429 || error.message.toLowerCase().includes("rate limit")) {
          msg = "Bạn đã gửi quá nhiều yêu cầu xác thực. Vui lòng đợi ít phút rồi thử lại.";
        } else if (error.message.includes("DOMAIN_RESTRICTION")) {
          msg = "Chỉ chấp nhận địa chỉ email thuộc hệ thống giáo dục .edu.vn.";
        }
        return {
          success: false,
          error: {
            name: "RegisterError",
            message: msg,
          },
        };
      }

      if (data?.user && Array.isArray(data.user.identities) && data.user.identities.length === 0) {
        return {
          success: false,
          error: {
            name: "RegisterError",
            message: "Email này đã được đăng ký. Vui lòng đăng nhập hoặc chọn Quên mật khẩu.",
          },
        };
      }

      if (data?.session) {
        let redirectTo = verificationPath;
        try {
          const profile = await loadLiveProfile(data.session.user.id);
          if (hasVerifiedStudentId(profile)) redirectTo = "/";
        } catch {
          redirectTo = verificationRetryPath;
        }
        return { success: true, redirectTo };
      }

      return {
        success: true,
        redirectTo: `/verify-otp?email=${encodeURIComponent(normalizedEmail)}&sent=1`,
      };
    } catch (err: any) {
      return {
        success: false,
        error: {
          name: "RegisterError",
          message: err?.message || "Đăng ký không thành công.",
        },
      };
    }
  },

  logout: async () => {
    const { error } = await supabaseBrowserClient.auth.signOut();
    if (error) return { success: false, error };
    return {
      success: true,
      redirectTo: "/login",
    };
  },

  check: async () => {
    try {
      const session = await getUniversitySession();
      if (!session) {
        return {
          authenticated: false,
          logout: true,
          redirectTo: "/login",
        };
      }
      if (session.profile?.role !== "admin" && !hasVerifiedStudentId(session.profile)) {
        return { authenticated: false, redirectTo: verificationPath };
      }
      return { authenticated: true };
    } catch {
      return {
        authenticated: false,
        redirectTo: verificationRetryPath,
        error: new Error(profileUnavailableMessage),
      };
    }
  },

  onError: async (error) => {
    if (error?.status === 401 || error?.status === 403) {
      return {
        logout: true,
        redirectTo: "/login",
        error,
      };
    }
    return { error };
  },

  getPermissions: async (): Promise<AppUserRole | null> => {
    const session = await getUniversitySession();
    if (!session) return null;
    if (session.profile?.role !== "admin" && !hasVerifiedStudentId(session.profile)) return null;
    return liveRole(session.profile?.role);
  },

  getIdentity: async (): Promise<AppUserIdentity | null> => {
    const session = await getUniversitySession();
    if (!session) return null;
    const { user, profile } = session;
    if (profile?.role !== "admin" && !hasVerifiedStudentId(profile)) return null;
    return {
      id: user.id,
      email: user.email || "",
      name:
        profile?.display_name ||
        user.user_metadata?.full_name ||
        user.user_metadata?.name ||
        user.email?.split("@")[0] ||
        "Người dùng",
      avatar:
        profile?.avatar_url ||
        user.user_metadata?.avatar_url ||
        user.user_metadata?.picture,
      role: liveRole(profile?.role),
      studentId: profile?.student_id ?? null,
      studentIdVerified: Boolean(profile?.student_id_verified),
    };
  },
};
