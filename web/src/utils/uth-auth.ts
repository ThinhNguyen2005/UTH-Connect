const studentIdPattern = /^[0-9]{8,12}$/;
const universityEmailPattern = /^[a-z0-9._%+-]+@(?:[a-z0-9-]+\.)+edu\.vn$/i;
const publicOrigin = "https://uth-connect-web.vercel.app";
const vercelPreviewOriginPattern = /^https:\/\/uth-connect(?:-[a-z0-9-]+)?\.vercel\.app$/i;

export const verificationPath = "/student-verification";
export const verificationRetryPath = `${verificationPath}?retry=profile`;
export const profileUnavailableMessage = "Chưa thể kiểm tra hồ sơ. Vui lòng thử lại.";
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
  return inSection(path, "/admin") || inSection(path, "/settings") ||
    path === verificationPath || /^\/[^/]+\/create(?:\/|$)/.test(path);
}

export function hasVerifiedStudentId(profile: {
  student_id?: string | null;
  student_id_verified?: boolean | null;
} | null): boolean {
  return profile?.student_id_verified === true && Boolean(profile.student_id?.trim());
}

export function protectedAuthRedirect(
  path: string,
  user: { email?: string } | null,
  profile: { student_id?: string | null; student_id_verified?: boolean; role?: string } | null,
  needsProfileRetry = false,
): string | null {
  if (!isProtectedAuthPath(path)) return null;
  if (!user) return "/login";
  if (profile?.role === "admin") return path === verificationPath ? "/admin" : null;
  if (!isUniversityEmail(user.email)) return "/login?error=domain_restriction";
  if (needsProfileRetry) return verificationRetryPath;
  if (path === verificationPath) return hasVerifiedStudentId(profile) ? "/" : null;
  if (!hasVerifiedStudentId(profile)) return verificationPath;
  if (inSection(path, "/admin") && profile?.role !== "admin") return "/";
  return null;
}
