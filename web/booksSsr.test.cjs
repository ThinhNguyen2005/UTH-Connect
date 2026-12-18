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

const queriesMod = load("src/features/books/queries.ts", {
  react: React,
  "@tanstack/react-query": { defaultContext: React.createContext(undefined) },
  "@/utils/bookAdminPagination": load("src/utils/bookAdminPagination.ts", {}),
  "@/utils/sessionCacheCoordinator": load("src/utils/sessionCacheCoordinator.ts", {}),
});

const market = load("src/components/books/BookMarket.tsx", {
  "lucide-react": new Proxy({}, { get: () => () => null }),
  "next/link": ({ children, href, ...props }) => React.createElement("a", { href, ...props }, children),
  "next/navigation": { useRouter: () => ({ refresh() {} }) },
  "@tanstack/react-query": { useQuery: () => ({}) },
  "@refinedev/core": { useGetIdentity: () => ({ data: { id: "uid-a", role: "student" } }) },
  "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
  "@/utils/browserSession": { useBrowserSessionUserId: () => undefined },
  "@/utils/sessionCacheCoordinator": {
    invalidateSessionCaches: () => {},
    isSessionEpochCurrent: () => true,
  },
  "@/components/books/BookListingCard": { BookListingCard: ({ item }) => React.createElement("article", null, item.title) },
  "@/utils/supabase-client": { supabaseBrowserClient: {} },
  "@/utils/bookImages": { deleteUnreferencedBookImage: async () => true },
  "@/utils/errorMessage": { getErrorMessage: () => "Lỗi" },
  "@/features/books/queries": queriesMod,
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
    "@tanstack/react-query": { useQuery: () => ({}) },
    "@refinedev/core": { useGetIdentity: () => ({ data: { id: "uid-a", role: "student" } }) },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/components/books/BookListingCard": { BookListingCard: ({ item }) => React.createElement("article", null, item.title) },
    "@/utils/supabase-client": { supabaseBrowserClient: {} },
    "@/utils/bookImages": { deleteUnreferencedBookImage: async () => true },
    "@/utils/errorMessage": { getErrorMessage: () => "Lỗi" },
    "@/utils/browserSession": { useBrowserSessionUserId: () => "uid-b" },
    "@/utils/sessionCacheCoordinator": {
      invalidateSessionCaches: () => {},
      isSessionEpochCurrent: () => true,
    },
    "@/features/books/queries": queriesMod,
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
  const ranges = [];
  const query = {
    select(columns, opts) { calls.push({ columns, opts }); return this; },
    eq() { return this; },
    order() { return this; },
    range(from, to) { ranges.push({ from, to }); return this; },
    returns() { return Promise.resolve({ data: [listing], count: 1, error: null }); },
  };
  const page = load("src/app/books/page.tsx", {
    "@/components/books/BookMarket": { __esModule: true, default: market },
    "@/features/books/queries": queriesMod,
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "authenticated", client: { from: () => query } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.ok(html.includes("Giáo trình A"));
  assert.ok(!calls[0].columns.includes("contact") && !calls[0].columns.includes("profiles"));
  assert.deepEqual(calls[0].opts, { count: "exact" });
  assert.deepEqual(ranges, [{ from: 0, to: 24 }]);

  const errorPage = load("src/app/books/page.tsx", {
    "@/components/books/BookMarket": { __esModule: true, default: market },
    "@/features/books/queries": queriesMod,
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "error", client: { from() { throw new Error("DB must not run"); } } }) },
  }).default;
  assert.ok(renderToStaticMarkup(await errorPage()).includes("Tải lại danh sách"));
});

test("books guest sees login without querying the database", async () => {
  const page = load("src/app/books/page.tsx", {
    "@/components/books/BookMarket": { __esModule: true, default: market },
    "@/features/books/queries": queriesMod,
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "guest", user: null, client: { from() { throw new Error("guest must not query"); } } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.match(html, /Đăng nhập/);
  assert.match(html, /href="\/login"/);
});
