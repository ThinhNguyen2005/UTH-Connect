const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function load(file, dependencies) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, file), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)((name) => dependencies[name] ?? require(name), mod, mod.exports);
  return mod.exports;
}

const listing = {
  id: "book-a", owner_user_id: "uid-a", title: "Giáo trình A", subject: "Toán",
  condition: "GOOD", deal_type: "SALE", price_vnd: 50000, description: "Mô tả",
  seller_name: "Người bán", image_path: null, status: "AVAILABLE", created_at: "2026-12-01T00:00:00Z",
};

const market = load("src/components/books/BookMarket.tsx", {
  "lucide-react": new Proxy({}, { get: () => () => null }),
  "next/link": ({ children, href, ...props }) => React.createElement("a", { href, ...props }, children),
  "next/navigation": { useRouter: () => ({ refresh() {} }) },
  "@refinedev/core": { useGetIdentity: () => ({ data: { id: "uid-a", role: "student" } }) },
  "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
  "@/utils/browserSession": { useBrowserSessionUserId: () => undefined },
  "@/components/books/BookListingCard": { BookListingCard: ({ item }) => React.createElement("article", null, item.title) },
  "@/utils/supabase-client": { supabaseBrowserClient: {} },
  "@/utils/bookImages": { deleteUnreferencedBookImage: async () => true },
  "@/utils/errorMessage": { getErrorMessage: () => "Lỗi" },
}).default;

test("BookMarket renders updated SSR props without a stale local copy", () => {
  const oldHtml = renderToStaticMarkup(React.createElement(market, { initialListings: [listing], initialError: false }));
  const newHtml = renderToStaticMarkup(React.createElement(market, {
    initialListings: [{ ...listing, title: "Giáo trình B" }], initialError: false,
  }));
  assert.ok(oldHtml.includes("Giáo trình A"));
  assert.ok(newHtml.includes("Giáo trình B") && !newHtml.includes("Giáo trình A"));
});

test("Books hides cached A payload after browser session becomes B", () => {
  const stale = load("src/components/books/BookMarket.tsx", {
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "next/link": ({ children, href, ...props }) => React.createElement("a", { href, ...props }, children),
    "next/navigation": { useRouter: () => ({ refresh() {} }) },
    "@refinedev/core": { useGetIdentity: () => ({ data: { id: "uid-a", role: "student" } }) },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/components/books/BookListingCard": { BookListingCard: ({ item }) => React.createElement("article", null, item.title) },
    "@/utils/supabase-client": { supabaseBrowserClient: {} },
    "@/utils/bookImages": { deleteUnreferencedBookImage: async () => true },
    "@/utils/errorMessage": { getErrorMessage: () => "Lỗi" },
    "@/utils/browserSession": { useBrowserSessionUserId: () => "uid-b" },
  }).default;
  const html = renderToStaticMarkup(React.createElement(stale, {
    initialListings: [listing], initialError: false, initialUserId: "uid-a",
  }));
  assert.ok(html.includes("Đang xác minh phiên"));
  assert.ok(!html.includes("Giáo trình A"));
});

test("BookMarket distinguishes empty and error states", () => {
  const empty = renderToStaticMarkup(React.createElement(market, { initialListings: [], initialError: false }));
  const failed = renderToStaticMarkup(React.createElement(market, { initialListings: [], initialError: true }));
  assert.ok(empty.includes("Không tìm thấy sách"));
  assert.ok(failed.includes("Tải lại danh sách"));
  assert.ok(!failed.includes("Không tìm thấy sách"));
});

test("Books SSR requests only list columns and does not query after auth error", async () => {
  const calls = [];
  const query = {
    select(columns) { calls.push(columns); return this; },
    order() { return this; },
    returns() { return Promise.resolve({ data: [listing], error: null }); },
  };
  const page = load("src/app/books/page.tsx", {
    "@/components/books/BookMarket": { __esModule: true, default: market },
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "authenticated", client: { from: () => query } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.ok(html.includes("Giáo trình A"));
  assert.ok(!calls[0].includes("contact") && !calls[0].includes("profiles"));

  const errorPage = load("src/app/books/page.tsx", {
    "@/components/books/BookMarket": { __esModule: true, default: market },
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "error", client: { from() { throw new Error("DB must not run"); } } }) },
  }).default;
  assert.ok(renderToStaticMarkup(await errorPage()).includes("Tải lại danh sách"));
});

test("books guest sees login without querying the database", async () => {
  const page = load("src/app/books/page.tsx", {
    "@/components/books/BookMarket": { __esModule: true, default: market },
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "guest", user: null, client: { from() { throw new Error("guest must not query"); } } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.match(html, /Đăng nhập/);
  assert.match(html, /href="\/login"/);
});
