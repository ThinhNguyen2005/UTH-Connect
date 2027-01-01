const studentIdPattern = /^[0-9]{8,12}$/;
const universityEmailPattern = /^[a-z0-9._%+-]+@(?:[a-z0-9-]+\.)+edu\.vn$/i;
const publicOrigin = "https://uth-connect-web.vercel.app";
const vercelPreviewOriginPattern = /^https:\/\/uth-connect(?:-[a-z0-9-]+)?\.vercel\.app$/i;

export const verificationPath = "/student-verification";
export const verificationRetryPath = `${verificationPath}?retry=profile`;
export const profileUnavailableMessage = "Chưa thể kiểm tra hồ sơ. Vui lòng thử lại.";
export const forbiddenErrorMessage = "Không có quyền thực hiện thao tác này.";
export const invalidIdentifierMessage = "Vui lòng nhập email sinh viên (.edu.vn) hoặc MSSV gồm 8–12 số.";

export function isUniversityEmail(value: string | undefined): boolean {
  return universityEmailPattern.test(value?.trim() ?? "");
}

export function normalizeAndValidateUthIdentifier(value: unknown): string | null {
  if (typeof value !== "string") return null;
  const identifier = value.trim().toLowerCase();
  if (studentIdPattern.test(identifier)) return `${identifier}@ut.edu.vn`;
  return isUniversityEmail(identifier) ? identifier : null;
}

export function trustedSiteOrigin(requestOrigin: string): string {
  const configured = process.env.NEXT_PUBLIC_SITE_URL;
  if (configured) return new URL(configured).origin;
  const request = new URL(requestOrigin);
  if (process.env.NODE_ENV === "development" &&
      ["localhost", "127.0.0.1", "[::1]"].includes(request.hostname)) {
    return request.origin;
  }
  if (vercelPreviewOriginPattern.test(request.origin)) {
    return request.origin;
  }
  return publicOrigin;
}

export function safeAuthDestination(value: string | null): string {
  if (!value?.startsWith("/")) return "/";
  try {
    const decoded = decodeURIComponent(value);
    const hasUnsafeCharacter = [...decoded].some((character) =>
      character === "\\" || character.charCodeAt(0) < 32 || character.charCodeAt(0) === 127
    );
    if (decoded.startsWith("//") || hasUnsafeCharacter) return "/";
    const target = new URL(value, publicOrigin);
    if (target.origin !== publicOrigin || target.pathname.startsWith("//")) return "/";
    return target.pathname + target.search + target.hash;
  } catch {
    return "/";
  }
}

export function acceptsLegacyAuthCallback(path: string): boolean {
  return path === "/" || path === "/login";
}

function inSection(path: string, section: string): boolean {
  return path === section || path.startsWith(`${section}/`);
}

export function isProtectedAuthPath(path: string): boolean {
  return !publicAuthPaths.has(cleanPathname(path));
}

export function hasVerifiedStudentId(profile: {
  student_id?: string | null;
  student_id_verified?: boolean | null;
} | null): boolean {
  return profile?.student_id_verified === true && Boolean(profile.student_id?.trim());
}

// Keep in sync with normalizeRole / canManageEvents / canPublishAnnouncements in roles.ts
// (uth-auth.ts stays dependency-free so Node ESM tests can import it directly).
function normalizeAuthRole(role: string | null | undefined): string {
  const normalized = (role ?? "").trim().toLowerCase();
  if (
    normalized === "admin" ||
    normalized === "organizer" ||
    normalized === "student"
  ) {
    return normalized;
  }
  return "student";
}

const authLoopPaths = new Set([
  "/login",
  "/staff-login",
  "/register",
  "/forgot-password",
  "/reset-password",
  "/verify-otp",
  "/verify-email",
  verificationPath,
  "/auth/callback",
]);
// Only the link viewer shell is public. The guest capability is verified by shared_ride.
const publicAuthPaths = new Set(["/trip", ...[...authLoopPaths].filter((path) => path !== verificationPath)]);

function cleanPathname(destination: string): string {
  return destination.split("#")[0].split("?")[0].replace(/\/+$/, "") || "/";
}

export function extractRequestedDestination(value: string | null | undefined): string | null {
  if (!value) return null;
  const trimmed = value.trim();
  if (!trimmed.startsWith("/")) return null;
  const safe = safeAuthDestination(trimmed);
  if (safe === "/" && trimmed !== "/") return null;
  if (authLoopPaths.has(cleanPathname(safe))) return null;
  return safe;
}

export function buildLoginRedirect(pathname: string, search = ""): string {
  const raw = search
    ? `${pathname}${search.startsWith("?") ? search : `?${search}`}`
    : pathname;
  const candidate = extractRequestedDestination(raw);
  const candidatePath = candidate ? cleanPathname(candidate) : "/";
  const staffDestination =
    inSection(candidatePath, "/admin") ||
    inSection(candidatePath, "/events/create") ||
    inSection(candidatePath, "/notifications/create");
  const loginPath = staffDestination ? "/staff-login" : "/login";
  if (!candidate || candidate === "/") return loginPath;
  return `${loginPath}?redirect=${encodeURIComponent(candidate)}`;
}

export function roleMatchesLoginAudience(
  role: string | null | undefined,
  audience: "student" | "staff",
): boolean {
  const rawRole = (role ?? "").trim().toLowerCase();
  // Databases may still return the legacy enum value before the migration runs.
  const normalized = rawRole === "lecturer" ? "student" : rawRole;
  return audience === "student"
    ? normalized === "student"
    : ["admin", "organizer"].includes(normalized);
}

export function isPendingStudentSignup(
  role: string | null | undefined,
  audience: "student" | "staff",
  type: string | null,
): boolean {
  return audience === "student" &&
    (type === "signup" || type === "email") &&
    !role?.trim();
}

export function canAccessDestinationForRole(
  role: string | null | undefined,
  destination: string,
): boolean {
  const safe = extractRequestedDestination(destination);
  if (!safe) return false;
  const normalizedRole = normalizeAuthRole(role);
  if (normalizedRole === "admin") return true;
  const path = cleanPathname(safe);
  if (inSection(path, "/admin")) {
    return (
      (normalizedRole === "organizer" && ["/admin/events", "/admin/announcements"].includes(path))
    );
  }
  if (inSection(path, "/events/create")) {
    return normalizedRole === "organizer";
  }
  if (inSection(path, "/notifications/create")) {
    return normalizedRole === "organizer";
  }
  return true;
}

export function resolveAuthorizedDestination(
  role: string | null | undefined,
  verifiedStudentId: boolean,
  requestedDestination: string | null | undefined,
  fallbackDestination: string,
): string {
  const normalizedRole = normalizeAuthRole(role);
  const safeRequested = extractRequestedDestination(requestedDestination);
  if (normalizedRole === "admin") {
    return safeRequested ?? fallbackDestination;
  }
  if (!verifiedStudentId) {
    return fallbackDestination;
  }
  if (safeRequested && canAccessDestinationForRole(normalizedRole, safeRequested)) {
    return safeRequested;
  }
  return fallbackDestination;
}

export function resolvePostAuthDestination(
  role: string | null | undefined,
  verifiedStudentId: boolean,
  requestedDestination: string | null | undefined,
  fallbackVerificationPath = verificationPath,
): string {
  const normalizedRole = normalizeAuthRole(role);
  const defaultWorkspace =
    normalizedRole === "admin"
      ? "/admin"
      : normalizedRole === "organizer"
        ? "/admin/events"
        : "/";
  const fallback =
    normalizedRole === "admin" || verifiedStudentId
      ? defaultWorkspace
      : fallbackVerificationPath;
  return resolveAuthorizedDestination(
    normalizedRole,
    verifiedStudentId,
    requestedDestination,
    fallback,
  );
}

export function protectedAuthRedirect(
  path: string,
  user: { email?: string } | null,
  profile: { student_id?: string | null; student_id_verified?: boolean; role?: string } | null,
  needsProfileRetry = false,
): string | null {
  if (!isProtectedAuthPath(path)) return null;
  if (!user) return "/login";
  const role = normalizeAuthRole(profile?.role);
  if (role === "admin") return path === verificationPath ? "/admin" : null;
  if (!isUniversityEmail(user.email)) return "/login?error=domain_restriction";
  if (needsProfileRetry) return verificationRetryPath;
  if (path === verificationPath) return hasVerifiedStudentId(profile) ? "/" : null;
  if (!hasVerifiedStudentId(profile)) return verificationPath;
  const cleanPath = path.replace(/\/+$/, "") || "/";
  if (inSection(cleanPath, "/admin")) {
    if (role === "organizer" && ["/admin/events", "/admin/announcements"].includes(cleanPath)) return null;
    return "/";
  }
  if (inSection(cleanPath, "/events/create")) {
    return role === "organizer" ? null : "/";
  }
  if (inSection(cleanPath, "/notifications/create")) {
    return role === "organizer" ? null : "/";
  }
  return null;
}

function extractHttpStatus(error: unknown): number | null {
  if (error === null || typeof error !== "object") return null;
  const record = error as { status?: unknown; statusCode?: unknown };
  if (typeof record.status === "number") return record.status;
  if (typeof record.statusCode === "number") return record.statusCode;
  return null;
}

export function resolveAuthProviderError<T>(error: T): {
  logout?: boolean;
  redirectTo?: string;
  error: T | Error;
} {
  const status = extractHttpStatus(error);
  if (status === 401) {
    return {
      logout: true,
      redirectTo: "/login",
      error,
    };
  }
  if (status === 403) {
    const forbiddenError = Object.assign(new Error(forbiddenErrorMessage), {
      name: "ForbiddenError",
      status: 403,
      statusCode: 403,
      cause: error,
    });
    return { error: forbiddenError };
  }
  return { error };
}
