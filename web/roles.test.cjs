const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadRoles() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/roles.ts"),
    "utf8"
  );
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(require, mod, mod.exports);
  return mod.exports;
}

test("normalizeRole mặc định an toàn về student khi gặp giá trị lạ", () => {
  const { normalizeRole } = loadRoles();
  assert.equal(normalizeRole("admin"), "admin");
  assert.equal(normalizeRole("LECTURER"), "lecturer");
  assert.equal(normalizeRole(" organizer "), "organizer");
  assert.equal(normalizeRole("student"), "student");
  assert.equal(normalizeRole(null), "student");
  assert.equal(normalizeRole("superuser"), "student");
});

test("4 vai trò phân tách rõ quyền sự kiện, thông báo và admin console", () => {
  const {
    canManageEvents,
    canScanStudentTickets,
    canPublishAnnouncements,
    canAccessAdminConsole,
    canAccessAdminRoute,
  } = loadRoles();

  // Student: không tạo sự kiện, không quét vé, không đăng thông báo, không vào /admin
  assert.equal(canManageEvents("student"), false);
  assert.equal(canScanStudentTickets("student"), false);
  assert.equal(canPublishAnnouncements("student"), false);
  assert.equal(canAccessAdminConsole("student"), false);
  assert.equal(canAccessAdminRoute("student", "/admin"), false);
  assert.equal(canAccessAdminRoute("student", "/admin/events"), false);
  assert.equal(canAccessAdminRoute("student", "/admin/announcements"), false);

  // Organizer: chỉ quản lý sự kiện & quét vé, không đăng thông báo toàn trường, chỉ vào /admin/events
  assert.equal(canManageEvents("organizer"), true);
  assert.equal(canScanStudentTickets("organizer"), true);
  assert.equal(canPublishAnnouncements("organizer"), false);
  assert.equal(canAccessAdminConsole("organizer"), false);
  assert.equal(canAccessAdminRoute("organizer", "/admin/events"), true);
  assert.equal(canAccessAdminRoute("organizer", "/admin/announcements"), false);
  assert.equal(canAccessAdminRoute("organizer", "/admin/users"), false);

  // Lecturer: chỉ đăng thông báo, không tạo sự kiện/quét vé, chỉ vào /admin/announcements
  assert.equal(canManageEvents("lecturer"), false);
  assert.equal(canScanStudentTickets("lecturer"), false);
  assert.equal(canPublishAnnouncements("lecturer"), true);
  assert.equal(canAccessAdminConsole("lecturer"), false);
  assert.equal(canAccessAdminRoute("lecturer", "/admin/announcements"), true);
  assert.equal(canAccessAdminRoute("lecturer", "/admin/events"), false);
  assert.equal(canAccessAdminRoute("lecturer", "/admin/users"), false);

  // Admin: toàn quyền
  assert.equal(canManageEvents("admin"), true);
  assert.equal(canScanStudentTickets("admin"), true);
  assert.equal(canPublishAnnouncements("admin"), true);
  assert.equal(canAccessAdminConsole("admin"), true);
  assert.equal(canAccessAdminRoute("admin", "/admin"), true);
  assert.equal(canAccessAdminRoute("admin", "/admin/users"), true);
  assert.equal(canAccessAdminRoute("admin", "/admin/events"), true);
  assert.equal(canAccessAdminRoute("admin", "/admin/events/"), true);
  assert.equal(canAccessAdminRoute("admin", "/admin/announcements"), true);
  assert.equal(canAccessAdminRoute("organizer", "/admin/events/"), true);
  assert.equal(canAccessAdminRoute("lecturer", "/admin/announcements/"), true);
});

test("canAccessAdminRoute và protectedAuthRedirect đồng bộ hoàn toàn cho mọi vai trò và route /admin/*, /events/create, /notifications/create", async () => {
  const {
    canAccessAdminRoute,
    canManageEvents,
    canPublishAnnouncements,
  } = loadRoles();
  const { protectedAuthRedirect } = await import("./src/utils/uth-auth.ts");
  const user = { email: "staff@ut.edu.vn" };
  const verified = { student_id: "12345678", student_id_verified: true };
  const routes = [
    "/admin",
    "/admin/users",
    "/admin/events",
    "/admin/events/",
    "/admin/announcements",
    "/admin/announcements/",
    "/admin/moderation",
    "/admin/books",
    "/admin/incidents",
    "/admin/reports",
    "/admin/knowledge",
    "/admin/knowledge/",
  ];
  for (const role of ["student", "organizer", "lecturer", "admin"]) {
    for (const route of routes) {
      const allowedByRoles = canAccessAdminRoute(role, route);
      const redirect = protectedAuthRedirect(route, user, { ...verified, role });
      assert.equal(
        redirect === null,
        allowedByRoles,
        `Mismatch for role=${role}, route=${route}: redirect=${redirect}, canAccess=${allowedByRoles}`
      );
    }

    for (const eventCreateRoute of ["/events/create", "/events/create/"]) {
      const redirect = protectedAuthRedirect(eventCreateRoute, user, { ...verified, role });
      assert.equal(
        redirect === null,
        canManageEvents(role),
        `Mismatch for role=${role}, route=${eventCreateRoute}: redirect=${redirect}`
      );
    }

    for (const notifCreateRoute of ["/notifications/create", "/notifications/create/"]) {
      const redirect = protectedAuthRedirect(notifCreateRoute, user, { ...verified, role });
      assert.equal(
        redirect === null,
        canPublishAnnouncements(role),
        `Mismatch for role=${role}, route=${notifCreateRoute}: redirect=${redirect}`
      );
    }
  }
});

test("getPostLoginRedirect đưa từng vai trò về đúng không gian làm việc riêng sau khi đăng nhập", () => {
  const { ROLE_META, getRoleWorkspaceHref, getPostLoginRedirect } = loadRoles();

  assert.equal(getRoleWorkspaceHref("student"), "/");
  assert.equal(getRoleWorkspaceHref("organizer"), ROLE_META.organizer.workspaceHref);
  assert.equal(getRoleWorkspaceHref("lecturer"), ROLE_META.lecturer.workspaceHref);
  assert.equal(getRoleWorkspaceHref("admin"), ROLE_META.admin.workspaceHref);

  assert.equal(getPostLoginRedirect("student", true), "/");
  assert.equal(getPostLoginRedirect("student", false), "/student-verification");
  assert.equal(getPostLoginRedirect("organizer", true), "/admin/events");
  assert.equal(getPostLoginRedirect("organizer", false), "/student-verification");
  assert.equal(getPostLoginRedirect("lecturer", true), "/admin/announcements");
  assert.equal(getPostLoginRedirect("lecturer", false), "/student-verification");
  assert.equal(getPostLoginRedirect("admin", false), "/admin");
  assert.equal(getPostLoginRedirect("admin", true), "/admin");
  assert.equal(getPostLoginRedirect(" ADMIN ", false), "/admin");
  assert.equal(getPostLoginRedirect(" ORGANIZER ", true), "/admin/events");
  assert.equal(getPostLoginRedirect(" LECTURER ", true), "/admin/announcements");
  assert.equal(getPostLoginRedirect(null, true), "/");
  assert.equal(getPostLoginRedirect("unknown", false), "/student-verification");
});

test("auth-provider, verify-otp, callback và trang create client bảo vệ đúng phân quyền", () => {
  const authProviderSrc = fs.readFileSync(
    path.join(__dirname, "src/providers/auth-provider.ts"),
    "utf8"
  );
  assert.ok(
    authProviderSrc.includes("getPostLoginRedirect("),
    "auth-provider login must route via getPostLoginRedirect"
  );
  assert.equal(
    authProviderSrc.match(/getPostLoginRedirect\(/g)?.length ?? 0,
    2,
    "auth-provider login and register immediate session must both use getPostLoginRedirect"
  );
  assert.match(authProviderSrc, /roleMatchesLoginAudience\(profile\?\.role, audience\)/);

  const verifyOtpSrc = fs.readFileSync(
    path.join(__dirname, "src/app/verify-otp/page.tsx"),
    "utf8"
  );
  assert.ok(
    verifyOtpSrc.includes("getPostLoginRedirect("),
    "verify-otp must route via getPostLoginRedirect"
  );

  const callbackSrc = fs.readFileSync(
    path.join(__dirname, "src/app/auth/callback/route.ts"),
    "utf8"
  );
  assert.ok(
    callbackSrc.includes("getRoleWorkspaceHref("),
    "auth callback must route via getRoleWorkspaceHref"
  );
  assert.match(callbackSrc, /roleMatchesLoginAudience\(profile\?\.role, audience\)/);

  const staffLoginSrc = fs.readFileSync(
    path.join(__dirname, "src/app/staff-login/page.tsx"),
    "utf8"
  );
  assert.match(staffLoginSrc, /LoginPage/);

  const eventCreateSrc = fs.readFileSync(
    path.join(__dirname, "src/app/events/create/page.tsx"),
    "utf8"
  );
  const notifCreateSrc = fs.readFileSync(
    path.join(__dirname, "src/app/notifications/create/page.tsx"),
    "utf8"
  );
  assert.ok(
    eventCreateSrc.indexOf("if (!canCreate)") !== -1 &&
      eventCreateSrc.indexOf("if (!canCreate)") < eventCreateSrc.indexOf("<form"),
    "events/create must guard with explicit access-denied return before rendering <form>"
  );
  const announcementAdmin = fs.readFileSync(
    path.join(__dirname, "src/app/admin/announcements/page.tsx"),
    "utf8"
  );
  assert.match(notifCreateSrc, /redirect\(announcementsPath\)/);
  assert.doesNotMatch(notifCreateSrc, /<form/);
  assert.match(announcementAdmin, /<AdminLayout allowAnnouncementStaff>\s*<AnnouncementsWorkspace\s*\/>/);
});

test("portal UI giữ guard phân quyền và mọi route ứng dụng yêu cầu phiên đăng nhập", () => {
  const sidebarSrc = fs.readFileSync(
    path.join(__dirname, "src/components/layout/AppSidebar.tsx"),
    "utf8"
  );
  const portalSrc = fs.readFileSync(
    path.join(__dirname, "src/components/layout/PortalLayout.tsx"),
    "utf8"
  );
  const guardSrc = fs.readFileSync(
    path.join(__dirname, "src/components/auth/AdminGuard.tsx"),
    "utf8"
  );
  const securitySrc = fs.readFileSync(
    path.join(__dirname, "src/app/settings/security/page.tsx"),
    "utf8"
  );
  const authPathSrc = fs.readFileSync(
    path.join(__dirname, "src/utils/uth-auth.ts"),
    "utf8"
  );
  const adminLayoutSrc = fs.readFileSync(
    path.join(__dirname, "src/app/admin/layout.tsx"),
    "utf8"
  );

  assert.match(sidebarSrc, /isLoading \? \(/);
  assert.match(sidebarSrc, /Khách/);
  assert.match(sidebarSrc, /Chưa đăng nhập/);
  assert.match(sidebarSrc, /\.\.\.\(user\s*\?/);
  assert.match(portalSrc, /!mounted \|\| isLoading/);
  assert.match(portalSrc, /user \? normalizeRole\(user\.role\) : null/);
  assert.match(guardSrc, /canAccessAdminRoute\(role, cleanPath\)/);
  assert.match(guardSrc, /isLoading \|\| !mounted/);
  assert.match(authPathSrc, /return !publicAuthPaths\.has\(cleanPathname\(path\)\)/);
  assert.match(authPathSrc, /"\/staff-login"/);
  assert.doesNotMatch(guardSrc, /bg-red-50|border-t border-slate-100/);
  assert.match(adminLayoutSrc, /export const metadata/);
  assert.match(securitySrc, /rounded-md bg-emerald-100/);
  assert.doesNotMatch(securitySrc, /rounded-full bg-emerald-100/);
});
