const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");
const ts = require("typescript");

function load(file, mocks) {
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
    mod.exports,
  );
  return mod.exports;
}

const identity = { id: "viewer-id", role: "student", studentIdVerified: true };
const mocks = {
  "next/link": ({ children, ...props }) => React.createElement("a", props, children),
  "next/navigation": { useRouter: () => ({ refresh() {}, replace() {} }) },
  "@refinedev/core": { useGetIdentity: () => ({ data: identity, isLoading: false }) },
  "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
  "@/features/lost-found/queries": { deleteLostFoundItem: async () => {}, setLostFoundStatus: async () => {} },
  "@/types/lostFound": {
    LOST_FOUND_CATEGORY_LABEL: { WALLET_PAPERS: "Ví và giấy tờ" },
    LOST_FOUND_KIND_LABEL: { LOST: "Bị mất", FOUND: "Đã nhặt được" },
  },
  "@/utils/supabase-client": { supabaseBrowserClient: {} },
  "@/utils/lostFound": { isValidLostFoundImageUrl: () => false },
  "lucide-react": new Proxy({}, { get: () => () => null }),
};
const LostFoundDetail = load("src/components/lost-found/LostFoundDetail.tsx", mocks).default;

function render(overrides = {}) {
  const item = {
    id: "item-id",
    user_id: "author-id",
    title: "Ví màu đen",
    description: "",
    kind: "LOST",
    category: "WALLET_PAPERS",
    location: "Thư viện",
    date: "2026-12-19",
    contact_name: "Người đăng",
    contact_phone: "0901234567",
    image_url: null,
    is_resolved: false,
    is_hidden: false,
    ...overrides,
  };
  return renderToStaticMarkup(React.createElement(LostFoundDetail, {
    item,
    userId: identity.id,
    initialError: false,
  }));
}

test("open visible listing offers call and copy actions to another student", () => {
  const markup = render();
  assert.match(markup, /href="tel:0901234567"[^>]*>.*Liên hệ người đăng/s);
  assert.match(markup, /Sao chép số/);
  assert.match(markup, /role="status" aria-live="polite"/);
});

test("resolved or hidden listings omit contact actions", () => {
  for (const overrides of [{ is_resolved: true }, { is_hidden: true }]) {
    const markup = render(overrides);
    assert.doesNotMatch(markup, /Liên hệ người đăng|Sao chép số|href="tel:/);
  }
});

test("owner and invalid phone listings omit contact actions", () => {
  assert.doesNotMatch(render({ user_id: identity.id }), /Liên hệ người đăng|Sao chép số|href="tel:/);
  assert.doesNotMatch(render({ contact_phone: "123;alert(1)" }), /Liên hệ người đăng|Sao chép số|href="tel:/);
});
