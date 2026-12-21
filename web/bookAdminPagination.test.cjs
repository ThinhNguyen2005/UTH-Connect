const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");
const ts = require("typescript");

function loadTsModule(relPath, mocks) {
  const fullPath = path.join(__dirname, relPath);
  const source = fs.readFileSync(fullPath, "utf8");
  const code = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      jsx: ts.JsxEmit.React,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  const customRequire = (id) => {
    if (mocks && Object.prototype.hasOwnProperty.call(mocks, id)) {
      return mocks[id];
    }
    return require(id);
  };
  new Function("require", "module", "exports", code)(customRequire, mod, mod.exports);
  return mod.exports;
}

const pagination = loadTsModule("src/utils/bookAdminPagination.ts", {});
const {
  getBookPageRange,
  isBookRangeNotSatisfiableError,
  getAdjustedBookPage,
} = pagination;

test("book admin requests bounded, non-overlapping pages across the result set", () => {
  const first = getBookPageRange(0, 25);
  const second = getBookPageRange(1, 25);
  const last = getBookPageRange(2, 25);

  assert.deepEqual(first, { from: 0, to: 24 });
  assert.deepEqual(second, { from: 25, to: 49 });
  assert.deepEqual(last, { from: 50, to: 74 });
  assert.equal(second.from, first.to + 1);
  assert.equal(last.from, second.to + 1);
});

test("pagination helpers detect PGRST103/416 and adjust out-of-range or count === 0 pages", () => {
  assert.equal(isBookRangeNotSatisfiableError({ code: "PGRST103" }), true);
  assert.equal(isBookRangeNotSatisfiableError({ status: 416 }), true);
  assert.equal(isBookRangeNotSatisfiableError({ message: "range" }, 416), true);
  assert.equal(isBookRangeNotSatisfiableError({ code: "500", status: 500 }, 500), false);

  assert.equal(getAdjustedBookPage(1, 25, 0), 0);
  assert.equal(getAdjustedBookPage(2, 25, 26), 1);
  assert.equal(getAdjustedBookPage(1, 25, 26), null);
  assert.equal(getAdjustedBookPage(0, 25, 0), null);
});

test("admin books applies exact-count server pagination and keeps profile fields page-scoped", () => {
  const page = fs.readFileSync(path.join(__dirname, "src/app/admin/books/page.tsx"), "utf8");
  assert.match(page, /profiles:owner_user_id\(display_name, student_id\)/);
  assert.match(page, /matched_owner:owner_user_id\(student_id\)/);
  assert.match(page, /\{ count: "exact" \}/);
  assert.match(page, /\.range\(from, to\)/);
  assert.doesNotMatch(page, /fetchAllRows|email/);
});

function createAdminBooksHarness(onRangeQuery) {
  const requestedRanges = [];
  const appliedFilters = [];

  const mockSupabase = {
    from() {
      const filters = [];
      let isHead = false;
      const chain = {
        select(_cols, opts) {
          if (opts && opts.head) isHead = true;
          return chain;
        },
        eq(col, val) {
          filters.push(`${col}=${val}`);
          return chain;
        },
        ilike(col, val) {
          filters.push(`${col}~${val}`);
          return chain;
        },
        or(expr) {
          filters.push(`or:${expr}`);
          return chain;
        },
        order() {
          return chain;
        },
        range(from, to) {
          requestedRanges.push({ from, to });
          appliedFilters.push([...filters]);
          return {
            returns: async () => onRangeQuery({ from, to, filters }),
          };
        },
        then(resolve) {
          if (isHead) return Promise.resolve({ count: 0, error: null }).then(resolve);
          return Promise.resolve({ data: [], count: 0, error: null }).then(resolve);
        },
      };
      return chain;
    },
    rpc: async () => ({ error: null }),
  };

  let stateCursor = 0;
  let refCursor = 0;
  const states = [];
  const refs = [];
  let loadCallback = null;

  const mockReact = {
    ...React,
    useEffect() {},
    useCallback(fn, deps) {
      if (deps && deps.length === 4) loadCallback = fn;
      return fn;
    },
    useState(init) {
      const i = stateCursor++;
      if (!(i in states)) states[i] = init;
      return [
        states[i],
        (next) => {
          states[i] = typeof next === "function" ? next(states[i]) : next;
        },
      ];
    },
    useRef(init) {
      const i = refCursor++;
      return refs[i] ?? (refs[i] = { current: init });
    },
  };
  mockReact.default = mockReact;

  const Page = loadTsModule("src/app/admin/books/page.tsx", {
    react: mockReact,
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/components/admin/AdminWorklistToolbar": { AdminWorklistToolbar: ({ searchValue, filters }) => React.createElement("div", null, searchValue, filters) },
    "@/components/admin/AdminRowActions": { AdminRowActions: ({ primary, actions }) => React.createElement("div", null, primary?.label, actions.map((action) => action.label).join(" ")) },
    "@/components/ui/FullImageFrame": { FullImageFrame: ({ fallback, overlay }) => React.createElement("div", null, fallback, overlay) },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/bookImages": { getBookImageUrl: () => null, deleteUnreferencedBookImage: async () => {} },
    "@/utils/errorMessage": { getErrorMessage: (e, fb) => (e && e.message) || fb },
    "@/utils/bookAdmin": { needsContactReview: () => false },
    "@/utils/bookAdminPagination": pagination,
    "@/utils/adminUsers": { sanitizePostgrestSearchTerm: (s) => s.trim() },
    "@/features/admin-briefing/clientCache": { clearClientBriefingCache: () => {} },
    "@/features/books/queries": {
      allocateBookMutationToken: () => 1,
      bookKeys: { adminList: (...args) => args, adminStats: (uid) => ["adminStats", uid] },
      captureBookSessionEpoch: () => ({ generation: 1, userId: "admin-1", authScope: "admin" }),
      isAuthStatusFailure: (err, status) => (status === 401 || err?.status === 401 ? "session-expired" : status === 403 || err?.status === 403 ? "permission-revoked" : null),
      reconcileBookMutation: async () => true,
      useOptionalQueryClient: () => null,
    },
    "@/utils/sessionCacheCoordinator": {
      invalidateSessionCaches: () => {},
      isSessionEpochCurrent: () => true,
      subscribeSessionInvalidation: () => () => {},
    },
  }).default;

  const render = () => {
    stateCursor = 0;
    refCursor = 0;
    return Page();
  };

  return { render, states, getLoadData: () => loadCallback, requestedRanges, appliedFilters };
}

test("page 2 receiving 416/PGRST103 resets once to page 1 keeping filters, then loads page 1 without error", async () => {
  const sampleBook = {
    id: "book-1",
    title: "Giải tích 1",
    subject: "Toán",
    condition: "GOOD",
    deal_type: "SALE",
    price_vnd: 50000,
    status: "AVAILABLE",
    is_hidden: false,
    seller_name: "SV A",
    contact: "0901234567",
    created_at: "2026-12-12T00:00:00Z",
  };

  const harness = createAdminBooksHarness(({ from }) => {
    if (from === 25) {
      return {
        data: null,
        count: null,
        status: 416,
        error: { code: "PGRST103", message: "Requested range not satisfiable" },
      };
    }
    return { data: [sampleBook], count: 25, status: 200, error: null };
  });

  // Initial render to populate state slots, then set statusFilter="AVAILABLE" (slot 5) and page=1 (slot 8)
  harness.render();
  harness.states[5] = "AVAILABLE";
  harness.states[8] = 1;
  harness.render();

  await harness.getLoadData()();
  // Should have requested offset 25..49, caught PGRST103, reset page -> 0, kept filter, no error
  assert.equal(harness.states[8], 0);
  assert.equal(harness.states[5], "AVAILABLE");
  assert.equal(harness.states[2], null);

  // Re-render at page 0 and reload
  harness.render();
  await harness.getLoadData()();
  const html = renderToStaticMarkup(harness.render());
  assert.deepEqual(harness.requestedRanges, [
    { from: 25, to: 49 },
    { from: 0, to: 24 },
  ]);
  assert.deepEqual(harness.appliedFilters[1], ["is_hidden=false", "status=AVAILABLE"]);
  assert.match(html, /Giải tích 1/);
  assert.equal(harness.states[2], null);
});

test("page 2 receiving non-416 error surfaces error without resetting page", async () => {
  const harness = createAdminBooksHarness(() => ({
    data: null,
    count: null,
    status: 500,
    error: { code: "500", message: "Database timeout" },
  }));

  harness.render();
  harness.states[8] = 1;
  harness.render();

  await harness.getLoadData()();
  assert.equal(harness.states[8], 1);
  assert.equal(harness.states[2], "Database timeout");
});

test("page 2 receiving 200 with count === 0 resets to page 1, and page 3 with count === 26 adjusts to page 2", async () => {
  // Case A: 200 + count === 0 from page 2 -> resets page to 0
  const zeroHarness = createAdminBooksHarness(() => ({
    data: [],
    count: 0,
    status: 200,
    error: null,
  }));
  zeroHarness.render();
  zeroHarness.states[8] = 1;
  zeroHarness.render();
  await zeroHarness.getLoadData()();
  assert.equal(zeroHarness.states[8], 0);
  assert.equal(zeroHarness.states[2], null);

  // Case B: 200 + count === 26 from page 3 (page=2) -> adjusts to page 2 (page=1)
  const shrinkHarness = createAdminBooksHarness(() => ({
    data: [],
    count: 26,
    status: 200,
    error: null,
  }));
  shrinkHarness.render();
  shrinkHarness.states[8] = 2;
  shrinkHarness.render();
  await shrinkHarness.getLoadData()();
  assert.equal(shrinkHarness.states[8], 1);
  assert.equal(shrinkHarness.states[2], null);
});

test("multi-page fixture exceeding one page fetches only current page slice and renders accurate total count", async () => {
  const pageOneRows = Array.from({ length: 25 }, (_, index) => ({
    id: `book-${index + 1}`,
    title: `Giáo trình ${index + 1}`,
    subject: "Cơ sở ngành",
    condition: "GOOD",
    deal_type: "SALE",
    price_vnd: 45000,
    status: "AVAILABLE",
    is_hidden: false,
    seller_name: "SV UTH",
    contact: "0901234567",
    created_at: "2026-12-12T00:00:00Z",
    profiles: { display_name: "SV UTH", student_id: "2351050001" },
  }));

  const harness = createAdminBooksHarness(({ from, to }) => ({
    data: from === 0 && to === 24 ? pageOneRows : [],
    count: 60,
    status: 200,
    error: null,
  }));

  harness.render();
  await harness.getLoadData()();
  const html = renderToStaticMarkup(harness.render());

  assert.deepEqual(harness.requestedRanges, [{ from: 0, to: 24 }]);
  assert.match(html, /1–25 \/ 60 tin/);
  assert.match(html, /Giáo trình 25/);
  assert.doesNotMatch(html, /Giáo trình 26/);
});
