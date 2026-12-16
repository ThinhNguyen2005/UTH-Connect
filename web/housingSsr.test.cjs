const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function load(file, dependencies) {
  const source = fs.readFileSync(path.join(__dirname, file), "utf8");
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)((name) => dependencies[name] ?? require(name), mod, mod.exports);
  return mod.exports;
}

const images = load("src/utils/zaloUrl.ts", {});
const campusesHelper = load("src/utils/campuses.ts", {});
const listings = load("src/components/housing/HousingListings.tsx", {
  "lucide-react": new Proxy({}, { get: () => () => null }),
  "next/link": ({ children, href, ...props }) => React.createElement("a", { href, ...props }, children),
  "next/navigation": { useRouter: () => ({ refresh() {} }) },
  "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
  "@/utils/browserSession": { useBrowserSessionUserId: () => undefined },
  "@/utils/campuses": campusesHelper,
  "@/utils/zaloUrl": images,
}).default;

const imageRoot = "https://bvxilfcctwmgmrwrncvd.supabase.co/storage/v1/object/public/housing-images";
const post = {
  id: "post-a", title: "Phòng kiểm thử", type: "ROOM_FOR_RENT", campus: "CS1_QUANG_TRUNG",
  monthly_rent_vnd: 2500000, area_m2: 25, images: [], address_label: "Địa chỉ kiểm thử",
};

test("Housing SSR queries only OPEN listings with public card columns", async () => {
  const calls = [];
  const query = {
    select(columns) { calls.push(["select", columns]); return this; },
    eq(...args) { calls.push(["eq", ...args]); return this; },
    order(...args) { calls.push(["order", ...args]); return this; },
    returns() { return Promise.resolve({ data: [post], error: null }); },
  };
  const page = load("src/app/housing/page.tsx", {
    "@/components/housing/HousingListings": { __esModule: true, default: listings },
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "authenticated", user: { id: "uid-a" }, client: { from: () => query } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.deepEqual(calls[1], ["eq", "status", "OPEN"]);
  assert.ok(!calls[0][1].includes("email") && !calls[0][1].includes("contact"));
  assert.ok(!calls[0][1].includes("price") && !calls[0][1].includes("location"));
  assert.ok(html.includes('href="/housing/post-a"'));
  assert.ok(html.includes("2.500.000"));
  assert.ok(html.includes("Địa chỉ kiểm thử"));
});

test("Housing SSR skips DB when auth verification fails", async () => {
  const page = load("src/app/housing/page.tsx", {
    "@/components/housing/HousingListings": { __esModule: true, default: listings },
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "error", client: { from() { throw new Error("DB must not run"); } } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.ok(html.includes("Thử lại"));
  assert.ok(!html.includes("Phòng kiểm thử"));
});

test("Housing cards count only safe image URLs and keep empty cover", () => {
  const empty = renderToStaticMarkup(React.createElement(listings, { initialPosts: [post], initialError: false }));
  assert.ok(empty.includes("Chưa có ảnh phòng"));
  assert.ok(empty.includes("25 m²"));
  const withImage = renderToStaticMarkup(React.createElement(listings, {
    initialPosts: [{ ...post, images: [`${imageRoot}/uid-a/cover.jpg`, `${imageRoot}/uid-a/room2.jpg`, "javascript:alert(1)"] }],
    initialError: false,
  }));
  assert.ok(withImage.includes(`src="${imageRoot}/uid-a/cover.jpg"`));
  assert.ok(withImage.includes("2 ảnh"));
  assert.ok(!withImage.includes("3 ảnh") && !withImage.includes("javascript:"));
});

test("Housing hides cached A payload after browser session becomes B", () => {
  const stale = load("src/components/housing/HousingListings.tsx", {
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "next/link": ({ children, href, ...props }) => React.createElement("a", { href, ...props }, children),
    "next/navigation": { useRouter: () => ({ refresh() {} }) },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/utils/campuses": campusesHelper,
    "@/utils/zaloUrl": images,
    "@/utils/browserSession": { useBrowserSessionUserId: () => "uid-b" },
  }).default;
  const html = renderToStaticMarkup(React.createElement(stale, {
    initialPosts: [post], initialError: false, initialUserId: "uid-a",
  }));
  assert.ok(html.includes("Đang xác minh phiên"));
  assert.ok(!html.includes("Phòng kiểm thử"));
});

test("housing guest sees login without querying the database", async () => {
  const page = load("src/app/housing/page.tsx", {
    "@/components/housing/HousingListings": { __esModule: true, default: listings },
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "guest", user: null, client: { from() { throw new Error("guest must not query"); } } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.match(html, /Đăng nhập/);
  assert.match(html, /href="\/login"/);
});

test("Housing SSR falls back to legacy columns when road_distance_m is not migrated yet", async () => {
  const selectedColumns = [];
  const makeQuery = () => {
    let cols = "";
    return {
      select(columns) { cols = columns; selectedColumns.push(columns); return this; },
      eq() { return this; },
      order() { return this; },
      returns() {
        if (cols.includes("road_distance_m")) {
          return Promise.resolve({
            data: null,
            error: { code: "42703", message: "column housing_posts.road_distance_m does not exist" },
          });
        }
        return Promise.resolve({ data: [post], error: null });
      },
    };
  };
  const page = load("src/app/housing/page.tsx", {
    "@/components/housing/HousingListings": { __esModule: true, default: listings },
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "authenticated", user: { id: "uid-a" }, client: { from: makeQuery } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.equal(selectedColumns.length, 2);
  assert.ok(selectedColumns[0].includes("road_distance_m"));
  assert.ok(!selectedColumns[1].includes("road_distance_m"));
  assert.ok(html.includes("Phòng kiểm thử"));
  assert.ok(!html.includes("Không tải được tin trọ"));
});

test("Housing SSR still surfaces non-schema database errors without silent fallback", async () => {
  const selectedColumns = [];
  const makeQuery = () => ({
    select(columns) { selectedColumns.push(columns); return this; },
    eq() { return this; },
    order() { return this; },
    returns() {
      return Promise.resolve({
        data: null,
        error: { code: "42501", message: "permission denied for table housing_posts" },
      });
    },
  });
  const page = load("src/app/housing/page.tsx", {
    "@/components/housing/HousingListings": { __esModule: true, default: listings },
    "@/utils/supabase-server": { getServerAuthContext: async () => ({ status: "authenticated", user: { id: "uid-a" }, client: { from: makeQuery } }) },
  }).default;
  const html = renderToStaticMarkup(await page());
  assert.equal(selectedColumns.length, 1);
  assert.ok(html.includes("Không tải được tin trọ"));
});
