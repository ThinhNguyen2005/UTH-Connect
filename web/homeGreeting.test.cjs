const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");
const ts = require("typescript");

function load(file, mocks = {}) {
  const source = fs.readFileSync(path.join(__dirname, file), "utf8");
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: {
      jsx: ts.JsxEmit.ReactJSX,
      module: ts.ModuleKind.CommonJS,
      esModuleInterop: true,
    },
  });
  const mod = { exports: {} };
  new Function("require", "module", "exports", outputText)(
    (id) => Object.hasOwn(mocks, id) ? mocks[id] : require(id),
    mod,
    mod.exports
  );
  return mod.exports;
}

const { resolveActiveHomeIdentity } = load("src/utils/homeGreeting.ts");
const admin = { id: "admin-id", name: "QA Admin", role: "admin" };

test("home identity is neutral before hydration and for a guest", () => {
  assert.equal(resolveActiveHomeIdentity(false, admin, admin.id), null);
  assert.equal(resolveActiveHomeIdentity(true, undefined, null), null);
});

test("home identity is available only for the matching authenticated session", () => {
  assert.equal(resolveActiveHomeIdentity(true, admin, admin.id), admin);
  for (const sessionId of [undefined, null, "other-id"]) {
    assert.equal(resolveActiveHomeIdentity(true, admin, sessionId), null);
  }
});

test("server rendered homepage shows the neutral greeting and no admin action", () => {
  const mocks = {
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/image": () => null,
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@tanstack/react-query": { useQuery: () => ({ data: [] }) },
    "@refinedev/core": { useGetIdentity: () => ({ data: admin }) },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/components/announcements/AnnouncementMedia": { AnnouncementThumbnail: () => null },
    "@/utils/announcement-display": { announcementCategoryLabel: () => "", campusNoticeHref: () => "/" },
    "@/utils/supabase-client": {},
    "@/utils/portal-notifications": { useNotificationAccount: () => admin.id, latestAnnouncementsKey: [] },
    "@/utils/homeGreeting": { resolveActiveHomeIdentity },
    "@/utils/announcement-access": {
      announcementsPath: "/notifications/create",
      canComposeAnnouncements: (role) => role === "admin",
    },
    "@/utils/roles": {
      canManageEvents: (role) => role === "admin",
      normalizeRole: (role) => role ?? "student",
      ROLE_META: { admin: { label: "Admin" }, student: { label: "Student" } },
    },
  };
  const Page = load("src/app/page.tsx", mocks).default;
  const page = renderToStaticMarkup(React.createElement(Page));
  assert.match(page, /<h1[^>]*>Xin chào!<\/h1>/);
  assert.doesNotMatch(page, /QA Admin|href="\/admin\/events"/);
});
