import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { test } from "node:test";
import {
  acceptsLegacyAuthCallback,
  buildLoginRedirect,
  isPendingStudentSignup,
  normalizeAndValidateUthIdentifier,
  protectedAuthRedirect,
  isProtectedAuthPath,
  roleMatchesLoginAudience,
  resolveAuthProviderError,
  resolvePostAuthDestination,
  safeAuthDestination,
  trustedSiteOrigin,
} from "./src/utils/uth-auth.ts";

test("callback accepts only an internal redirect destination", () => {
  assert.equal(safeAuthDestination("/settings/security?tab=password"), "/settings/security?tab=password");
  for (const destination of ["https://example.invalid", "//example.invalid", "/\\example.invalid", "/.//example.invalid", "/%2foutside", "/%00", null]) {
    assert.equal(safeAuthDestination(destination), "/");
  }
});

test("normalizes .edu.vn domains and 8–12 digit student IDs", () => {
  assert.equal(normalizeAndValidateUthIdentifier(" 12345678 "), "12345678@ut.edu.vn");
  assert.equal(normalizeAndValidateUthIdentifier("Student@UTH.EDU.VN"), "student@uth.edu.vn");
  assert.equal(normalizeAndValidateUthIdentifier("sv@sv.ut.edu.vn"), "sv@sv.ut.edu.vn");
  assert.equal(normalizeAndValidateUthIdentifier("student@hcmut.edu.vn"), "student@hcmut.edu.vn");
  assert.equal(normalizeAndValidateUthIdentifier("student@example.invalid"), null);
  assert.equal(normalizeAndValidateUthIdentifier("1234567"), null);
});

test("trustedSiteOrigin preserves UTH Connect Vercel preview origins", () => {
  assert.equal(
    trustedSiteOrigin("https://uth-connect-web-git-main-nguyenthinhk52005-5982.vercel.app"),
    "https://uth-connect-web-git-main-nguyenthinhk52005-5982.vercel.app",
  );
  assert.equal(
    trustedSiteOrigin("https://evil.example"),
    "https://uth-connect-web.vercel.app",
  );
});

test("middleware uses live role and verification state for protected routes", () => {
  const user = { email: "student@ut.edu.vn", app_metadata: { role: "admin" } };
  const verified = { student_id: "12345678", student_id_verified: true };
  assert.equal(protectedAuthRedirect("/admin/users", null, null), "/login");
  assert.equal(protectedAuthRedirect("/events", null, null), "/login");
  assert.equal(protectedAuthRedirect("/notifications", null, null), "/login");
  assert.equal(protectedAuthRedirect("/books", null, null), "/login");
  assert.equal(protectedAuthRedirect("/staff-login", null, null), null);
  assert.equal(protectedAuthRedirect("/student-verification", null, null), "/login");
  assert.equal(protectedAuthRedirect("/events/create", user, null), "/student-verification");
  assert.equal(protectedAuthRedirect("/student-verification", user, null), null);
  assert.equal(protectedAuthRedirect("/settings/security", user, verified), null);
  assert.equal(protectedAuthRedirect("/admin/users", user, { ...verified, role: "student" }), "/");
  assert.equal(protectedAuthRedirect("/admin/events", user, { ...verified, role: "student" }), "/");
  assert.equal(protectedAuthRedirect("/admin/announcements", user, { ...verified, role: "student" }), "/");
  assert.equal(protectedAuthRedirect("/admin/events", user, { ...verified, role: "organizer" }), null);
  assert.equal(protectedAuthRedirect("/admin/events/", user, { ...verified, role: "organizer" }), null);
  assert.equal(protectedAuthRedirect("/admin/announcements", user, { ...verified, role: "organizer" }), null);
  assert.equal(protectedAuthRedirect("/admin/users", user, { ...verified, role: "organizer" }), "/");
  assert.equal(protectedAuthRedirect("/admin/announcements", user, { ...verified, role: "lecturer" }), "/");
  assert.equal(protectedAuthRedirect("/admin/announcements/", user, { ...verified, role: "lecturer" }), "/");
  assert.equal(protectedAuthRedirect("/admin/events", user, { ...verified, role: "lecturer" }), "/");
  assert.equal(protectedAuthRedirect("/admin", user, { ...verified, role: "lecturer" }), "/");
  assert.equal(protectedAuthRedirect("/admin/users", user, { ...verified, role: "admin" }), null);

  // /events/create strictly permits organizer and admin
  assert.equal(protectedAuthRedirect("/events/create", null, null), "/login");
  assert.equal(protectedAuthRedirect("/events/create/", null, null), "/login");
  assert.equal(protectedAuthRedirect("/events/create", user, { student_id: "12345678", student_id_verified: false, role: "organizer" }), "/student-verification");
  assert.equal(protectedAuthRedirect("/events/create", user, { ...verified, role: "student" }), "/");
  assert.equal(protectedAuthRedirect("/events/create/", user, { ...verified, role: "student" }), "/");
  assert.equal(protectedAuthRedirect("/events/create", user, { ...verified, role: "lecturer" }), "/");
  assert.equal(protectedAuthRedirect("/events/create/", user, { ...verified, role: "lecturer" }), "/");
  assert.equal(protectedAuthRedirect("/events/create", user, { ...verified, role: "organizer" }), null);
  assert.equal(protectedAuthRedirect("/events/create/", user, { ...verified, role: "organizer" }), null);
  assert.equal(protectedAuthRedirect("/events/create", user, { ...verified, role: "admin" }), null);
  assert.equal(protectedAuthRedirect("/events/create/", user, { ...verified, role: "admin" }), null);

  // /notifications/create permits organizers and admins.
  assert.equal(protectedAuthRedirect("/notifications/create", null, null), "/login");
  assert.equal(protectedAuthRedirect("/notifications/create/", null, null), "/login");
  assert.equal(protectedAuthRedirect("/notifications/create", user, { student_id: "12345678", student_id_verified: false, role: "lecturer" }), "/student-verification");
  assert.equal(protectedAuthRedirect("/notifications/create", user, { ...verified, role: "student" }), "/");
  assert.equal(protectedAuthRedirect("/notifications/create/", user, { ...verified, role: "student" }), "/");
  assert.equal(protectedAuthRedirect("/notifications/create", user, { ...verified, role: "organizer" }), null);
  assert.equal(protectedAuthRedirect("/notifications/create/", user, { ...verified, role: "organizer" }), null);
  assert.equal(protectedAuthRedirect("/notifications/create", user, { ...verified, role: "lecturer" }), "/");
  assert.equal(protectedAuthRedirect("/notifications/create/", user, { ...verified, role: "lecturer" }), "/");
  assert.equal(protectedAuthRedirect("/notifications/create", user, { ...verified, role: "admin" }), null);
  assert.equal(protectedAuthRedirect("/notifications/create/", user, { ...verified, role: "admin" }), null);

  // Non-canonical casing / whitespace and unknown role fallbacks
  assert.equal(protectedAuthRedirect("/events/create", user, { ...verified, role: " ORGANIZER " }), null);
  assert.equal(protectedAuthRedirect("/events/create", user, { ...verified, role: " LECTURER " }), "/");
  assert.equal(protectedAuthRedirect("/notifications/create", user, { ...verified, role: " LECTURER " }), "/");
  assert.equal(protectedAuthRedirect("/notifications/create", user, { ...verified, role: " ORGANIZER " }), null);
  assert.equal(protectedAuthRedirect("/events/create", { email: "admin@gmail.com" }, { role: " ADMIN " }), null);
  assert.equal(protectedAuthRedirect("/events/create", user, { ...verified, role: "unknown" }), "/");
  assert.equal(protectedAuthRedirect("/notifications/create", user, { ...verified, role: "unknown" }), "/");

  assert.equal(protectedAuthRedirect("/books/create", user, { ...verified, role: "student" }), null);
  assert.equal(protectedAuthRedirect("/housing/create", user, { ...verified, role: "student" }), null);
  assert.equal(protectedAuthRedirect("/books/create", { email: "legacy@example.invalid" }, verified), "/login?error=domain_restriction");
  assert.equal(acceptsLegacyAuthCallback("/login"), true);
  assert.equal(acceptsLegacyAuthCallback("/events"), false);
});

test("a failed profile lookup blocks protected pages and offers a retry", () => {
  const user = { email: "student@ut.edu.vn" };
  assert.equal(protectedAuthRedirect("/admin/users", user, null, true), "/student-verification?retry=profile");
  assert.equal(protectedAuthRedirect("/admin/users", null, null, true), "/login");
});

test("buildLoginRedirect preserves safe protected path and query while skipping auth loops and external URLs", () => {
  assert.equal(
    buildLoginRedirect("/settings/security", "?tab=sessions"),
    "/login?redirect=%2Fsettings%2Fsecurity%3Ftab%3Dsessions",
  );
  assert.equal(buildLoginRedirect("/admin/events"), "/staff-login?redirect=%2Fadmin%2Fevents");
  assert.equal(buildLoginRedirect("/events/create", "?draft=1"), "/staff-login?redirect=%2Fevents%2Fcreate%3Fdraft%3D1");
  assert.equal(buildLoginRedirect("/notifications/create"), "/staff-login?redirect=%2Fnotifications%2Fcreate");
  assert.equal(buildLoginRedirect("/"), "/login");
  assert.equal(buildLoginRedirect("/login", "?redirect=%2Fadmin"), "/login");
  assert.equal(buildLoginRedirect("/staff-login"), "/login");
  assert.equal(buildLoginRedirect("/student-verification"), "/login");
  assert.equal(buildLoginRedirect("/auth/callback", "?code=123"), "/login");
  assert.equal(buildLoginRedirect("//evil.example"), "/login");
  assert.equal(buildLoginRedirect("https://evil.example/admin"), "/login");
});

test("all app routes require authentication and audience selection never grants a role", () => {
  for (const path of ["/", "/events", "/notifications", "/housing", "/books", "/campuses", "/admin/events"]) {
    assert.equal(isProtectedAuthPath(path), true, `${path} should require a session`);
  }
  for (const path of ["/login", "/staff-login", "/register", "/forgot-password", "/reset-password", "/verify-otp", "/verify-email", "/auth/callback"]) {
    assert.equal(isProtectedAuthPath(path), false, `${path} must remain available to signed-out users`);
  }
  assert.equal(isProtectedAuthPath("/student-verification"), true, "verification requires an authenticated student");
  assert.equal(roleMatchesLoginAudience("student", "student"), true);
  assert.equal(roleMatchesLoginAudience("student", "staff"), false);
  assert.equal(roleMatchesLoginAudience("organizer", "staff"), true);
  assert.equal(roleMatchesLoginAudience("lecturer", "staff"), false);
  assert.equal(roleMatchesLoginAudience("lecturer", "student"), true);
  assert.equal(roleMatchesLoginAudience("admin", "staff"), true);
  assert.equal(roleMatchesLoginAudience("unknown", "staff"), false);
  assert.equal(roleMatchesLoginAudience("unknown", "student"), false);
  assert.equal(roleMatchesLoginAudience(null, "student"), false);
  assert.equal(isPendingStudentSignup(null, "student", "signup"), true);
  assert.equal(isPendingStudentSignup(" ", "student", "email"), true);
  assert.equal(isPendingStudentSignup(null, "staff", "signup"), false);
  assert.equal(isPendingStudentSignup("organizer", "student", "signup"), false);
  assert.equal(isPendingStudentSignup(null, "student", "recovery"), false);
});

test("auth callback keeps password recovery outside login-audience checks and matcher skips non-pages", () => {
  const webRoot = path.dirname(fileURLToPath(import.meta.url));
  const callbackSrc = fs.readFileSync(path.join(webRoot, "src/app/auth/callback/route.ts"), "utf8");
  const middlewareSrc = fs.readFileSync(path.join(webRoot, "src/middleware.ts"), "utf8");
  assert.match(callbackSrc, /searchParams\.get\("audience"\) === "staff" \? "staff" : "student"/);
  assert.match(callbackSrc, /if \(recovery\) return redirect\("\/reset-password"\);[\s\S]*?const \{ data: profile/);
  assert.match(callbackSrc, /isPendingStudentSignup\(profile\?\.role, audience, type\)/);
  const matcherSource = middlewareSrc.match(/^\s*"([^"\n]+)"\s*,?$/m)?.[1];
  assert.ok(matcherSource, "middleware matcher should be a configured route pattern");
  const matcher = new RegExp(`^${JSON.parse(`"${matcherSource}"`)}`);
  for (const path of ["/api", "/api/users", "/robots.txt", "/sitemap.xml", "/manifest.json"]) {
    assert.equal(matcher.test(path), false, `${path} should bypass page auth middleware`);
  }
  assert.equal(matcher.test("/apiary"), true, "similarly named application pages remain protected");
  assert.equal(matcher.test("/events"), true);
});

test("resolvePostAuthDestination honors requested URL only when authorized for role", () => {
  // Admin
  assert.equal(resolvePostAuthDestination("admin", false, null), "/admin");
  assert.equal(resolvePostAuthDestination("admin", false, "/admin/events"), "/admin/events");
  assert.equal(resolvePostAuthDestination("admin", true, "/events/create"), "/events/create");
  assert.equal(resolvePostAuthDestination("admin", true, "https://evil.example"), "/admin");
  assert.equal(resolvePostAuthDestination("admin", true, "/login"), "/admin");

  // Organizer
  assert.equal(resolvePostAuthDestination("organizer", false, "/events/create"), "/student-verification");
  assert.equal(resolvePostAuthDestination("organizer", true, "/events/create"), "/events/create");
  assert.equal(resolvePostAuthDestination("organizer", true, "/admin/events"), "/admin/events");
  assert.equal(resolvePostAuthDestination("organizer", true, "/admin/users"), "/admin/events");
  assert.equal(resolvePostAuthDestination("organizer", true, "/notifications/create"), "/notifications/create");
  assert.equal(resolvePostAuthDestination("organizer", true, "/settings/security"), "/settings/security");

  // Legacy lecturer resolves to the least-privileged student workspace.
  assert.equal(resolvePostAuthDestination("lecturer", false, "/notifications/create"), "/student-verification");
  assert.equal(resolvePostAuthDestination("lecturer", true, "/notifications/create"), "/");
  assert.equal(resolvePostAuthDestination("lecturer", true, "/admin/announcements"), "/");
  assert.equal(resolvePostAuthDestination("lecturer", true, "/admin/events"), "/");
  assert.equal(resolvePostAuthDestination("lecturer", true, "/events/create"), "/");
  assert.equal(resolvePostAuthDestination("lecturer", true, "/settings/security"), "/settings/security");

  // Student
  assert.equal(resolvePostAuthDestination("student", false, "/settings/security"), "/student-verification");
  assert.equal(
    resolvePostAuthDestination("student", true, "/settings/security?tab=sessions"),
    "/settings/security?tab=sessions",
  );
  assert.equal(resolvePostAuthDestination("student", true, "/housing/create"), "/housing/create");
  assert.equal(resolvePostAuthDestination("student", true, "/admin/users"), "/");
  assert.equal(resolvePostAuthDestination("student", true, "/events/create"), "/");
  assert.equal(resolvePostAuthDestination("student", true, "/notifications/create"), "/");
});

test("logout and redirect wiring stays intact across RefineWrapper, middleware, login, and callback", () => {
  const webRoot = path.dirname(fileURLToPath(import.meta.url));
  const refineWrapper = fs.readFileSync(path.join(webRoot, "src/components/RefineWrapper.tsx"), "utf8");
  const middleware = fs.readFileSync(path.join(webRoot, "src/utils/supabase-middleware.ts"), "utf8");
  const loginPage = fs.readFileSync(path.join(webRoot, "src/app/login/page.tsx"), "utf8");
  const callbackRoute = fs.readFileSync(path.join(webRoot, "src/app/auth/callback/route.ts"), "utf8");

  assert.match(refineWrapper, /routerProvider=\{routerProvider\}/);
  assert.match(refineWrapper, /window\.location\.replace\(url\)/);
  assert.match(middleware, /buildLoginRedirect\(pathname,\s*request\.nextUrl\.search\)/);
  assert.match(loginPage, /params\.get\("redirect"\)/);
  assert.match(callbackRoute, /resolveAuthorizedDestination\(/);
});

test("resolveAuthProviderError logs out only on 401 and keeps session with permission message on 403", () => {
  const unauthorizedByStatus = resolveAuthProviderError({ status: 401, message: "JWT expired" });
  assert.equal(unauthorizedByStatus.logout, true);
  assert.equal(unauthorizedByStatus.redirectTo, "/login");

  const unauthorizedByStatusCode = resolveAuthProviderError({ statusCode: 401 });
  assert.equal(unauthorizedByStatusCode.logout, true);
  assert.equal(unauthorizedByStatusCode.redirectTo, "/login");

  for (const forbiddenInput of [{ status: 403, message: "Forbidden" }, { statusCode: 403 }]) {
    const res = resolveAuthProviderError(forbiddenInput);
    assert.equal(res.logout, undefined);
    assert.equal(res.redirectTo, undefined);
    assert.ok(res.error instanceof Error);
    assert.match(res.error.message, /Không có quyền/);
  }

  const serverError = { status: 500, message: "Internal Server Error" };
  const serverRes = resolveAuthProviderError(serverError);
  assert.equal(serverRes.logout, undefined);
  assert.equal(serverRes.redirectTo, undefined);
  assert.equal(serverRes.error, serverError);

  const webRoot = path.dirname(fileURLToPath(import.meta.url));
  const authProviderSrc = fs.readFileSync(path.join(webRoot, "src/providers/auth-provider.ts"), "utf8");
  assert.match(authProviderSrc, /resolveAuthProviderError\(/);
  assert.doesNotMatch(authProviderSrc, /error\?\.status\s*===\s*403/);
});

test("trusted contacts can reach only the ride viewer without signing in", () => {
  assert.equal(protectedAuthRedirect("/trip", null, null), null);
  assert.equal(isProtectedAuthPath("/trip#token"), false);
  assert.equal(protectedAuthRedirect("/admin/rideshare", null, null), "/login");
  assert.equal(isProtectedAuthPath("/trip/private"), true);
});
