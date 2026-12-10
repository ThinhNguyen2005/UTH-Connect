const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/app/page.tsx"), "utf8");
const { outputText } = ts.transpileModule(source, {
  compilerOptions: {
    jsx: ts.JsxEmit.ReactJSX,
    module: ts.ModuleKind.CommonJS,
    esModuleInterop: true,
  },
});

function renderHome({ mounted = true, sessionId, identity } = {}) {
  let firstState = true;
  const react = {
    ...React,
    useState(initial) {
      const value = firstState ? mounted : initial;
      firstState = false;
      return [value, () => {}];
    },
    useEffect() {},
  };
  const mocks = {
    react,
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/image": () => null,
    "lucide-react": Object.fromEntries(
      ["Bell", "Calendar", "Home", "Plus", "ArrowRight", "Pin", "MapPin", "Building2"]
        .map((name) => [name, () => null])
    ),
    "@refinedev/core": { useGetIdentity: () => ({ data: identity }) },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/utils/supabase-client": {},
    "@/utils/portal-notifications": { useNotificationAccount: () => sessionId },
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
  const mod = { exports: {} };
  new Function("require", "module", "exports", outputText)(
    (id) => Object.hasOwn(mocks, id) ? mocks[id] : require(id),
    mod,
    mod.exports
  );
  return renderToStaticMarkup(React.createElement(mod.exports.default));
}

const admin = { id: "admin-id", name: "QA Admin", role: "admin" };

test("homepage greets a guest without a student label", () => {
  const page = renderHome({ sessionId: null });
  assert.match(page, /<h1[^>]*>Xin ch\u00e0o!<\/h1>/);
  assert.doesNotMatch(page, /href="\/admin\/events"/);
});

test("homepage uses a neutral greeting before hydration", () => {
  const page = renderHome({ mounted: false, sessionId: admin.id, identity: admin });
  assert.match(page, /<h1[^>]*>Xin ch\u00e0o!<\/h1>/);
});

test("homepage uses the name and actions for the matching session", () => {
  const page = renderHome({ sessionId: admin.id, identity: admin });
  assert.match(page, /Xin ch\u00e0o, QA Admin/);
  assert.match(page, /href="\/admin\/events"/);
});

test("homepage drops cached identity and role actions after logout or account switch", () => {
  for (const sessionId of [undefined, null, "other-id"]) {
    const page = renderHome({ sessionId, identity: admin });
    assert.match(page, /<h1[^>]*>Xin ch\u00e0o!<\/h1>/);
    assert.doesNotMatch(page, /QA Admin|href="\/admin\/events"/);
  }
});
