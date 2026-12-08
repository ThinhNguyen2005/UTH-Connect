const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function load(file, mocks, timers = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, file), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", "setTimeout", "clearTimeout", code)(
    name => Object.hasOwn(mocks, name) ? mocks[name] : require(name), mod, mod.exports,
    timers.setTimeout ?? setTimeout, timers.clearTimeout ?? clearTimeout,
  );
  return mod.exports;
}

test("books server page queries a separate cookie client for each request and passes initial data", async () => {
  let count = 0;
  const clients = [];
  const page = load("src/app/books/page.tsx", {
    "@/components/books/BookMarket": () => null,
    "@/utils/supabase-server": { createClient: () => {
      const id = `user-${++count}`;
      return { id, auth: { getUser: async () => ({ data: { user: { id } } }) } };
    } },
    "@/utils/bookListings": { fetchBookListings: async client => {
      clients.push(client);
      return [{ id: `book-${client.id}` }];
    } },
  });
  const first = await page.default();
  const second = await page.default();
  assert.equal(page.dynamic, "force-dynamic");
  assert.notEqual(clients[0], clients[1]);
  assert.equal(first.props.initialUserId, "user-1");
  assert.deepEqual(first.props.initialListings, [{ id: "book-user-1" }]);
  assert.deepEqual(second.props.initialListings, [{ id: "book-user-2" }]);
  assert.equal(first.props.initialError, null);
});

test("books server page returns a retry state without exposing server error details", async () => {
  const page = load("src/app/books/page.tsx", {
    "@/components/books/BookMarket": () => null,
    "@/utils/supabase-server": { createClient: () => ({ auth: { getUser: async () => ({ data: { user: null } }) } }) },
    "@/utils/bookListings": { fetchBookListings: async () => { throw new Error("internal diagnostic"); } },
  });
  const result = await page.default();
  assert.deepEqual(result.props.initialListings, []);
  assert.equal(result.props.initialUserId, null);
  assert.ok(result.props.initialError);
  assert.ok(!result.props.initialError.includes("internal diagnostic"));
});

test("books client avoids duplicate initial fetch and discards an old account's in-flight response", async () => {
  const states = [];
  const effects = [];
  const pending = [];
  const scheduled = new Map();
  let authCallback;
  let unsubscribed = false;
  let timerId = 0;
  let identityRefreshes = 0;
  const hooks = { ...React,
    useState: initial => {
      const index = states.push(initial) - 1;
      return [initial, value => { states[index] = typeof value === "function" ? value(states[index]) : value; }];
    },
    useRef: initial => ({ current: initial }),
    useCallback: callback => callback,
    useMemo: callback => callback(),
    useEffect: effect => effects.push(effect),
  };
  const market = load("src/components/books/BookMarket.tsx", {
    react: hooks,
    "next/link": () => null,
    "@refinedev/core": { useGetIdentity: () => ({ data: { id: "A" }, refetch: () => { identityRefreshes++; } }) },
    "@/components/layout/PortalLayout": { PortalLayout: () => null },
    "./BookListingCard": { BookListingCard: () => null },
    "@/utils/bookImages": { deleteBookImage: async () => {} },
    "@/utils/errorMessage": { getErrorMessage: (_error, fallback) => fallback },
    "@/utils/bookListings": { fetchBookListings: () => new Promise(resolve => pending.push(resolve)) },
    "@/utils/supabase-client": { supabaseBrowserClient: { auth: {
      onAuthStateChange: callback => {
        authCallback = callback;
        return { data: { subscription: { unsubscribe: () => { unsubscribed = true; } } } };
      },
    } } },
    "lucide-react": new Proxy({}, { get: () => () => null }),
  }, {
    setTimeout: callback => { scheduled.set(++timerId, callback); return timerId; },
    clearTimeout: id => scheduled.delete(id),
  });
  market.default({ initialListings: [{ id: "private-book-from-A" }], initialError: null, initialUserId: "A" });
  const cleanup = effects.map(effect => effect());
  authCallback("INITIAL_SESSION", { user: { id: "A" } });
  assert.equal(scheduled.size, 0);
  assert.equal(pending.length, 0);

  authCallback("SIGNED_IN", { user: { id: "B" } });
  assert.deepEqual(states[0], []);
  assert.equal(states[1], true);
  for (const callback of scheduled.values()) callback();
  scheduled.clear();
  authCallback("SIGNED_OUT", null);
  for (const callback of scheduled.values()) callback();
  scheduled.clear();
  assert.equal(pending.length, 2);
  assert.equal(identityRefreshes, 2);
  pending[1]([]);
  await new Promise(resolve => setImmediate(resolve));
  pending[0]([{ id: "private-book-from-B" }]);
  await new Promise(resolve => setImmediate(resolve));
  assert.deepEqual(states[0], []);
  assert.equal(states[1], false);
  cleanup.forEach(fn => fn());
  assert.equal(unsubscribed, true);
});

test("extracted book card preserves owner actions, detail link and Vietnam date rendering", () => {
  const { BookListingCard } = load("src/components/books/BookListingCard.tsx", {
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/image": () => null,
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/utils/bookImages": { getBookImageUrl: () => null },
  });
  const props = {
    item: { id: "book-1", title: "Calculus", subject: "Math", condition: "GOOD", deal_type: "SALE",
      price_vnd: 50000, status: "AVAILABLE", seller_name: "QA seller", created_at: "2026-12-06T18:00:00Z" },
    togglingId: null, deletingId: null, handleToggleStatus: async () => {}, handleDeleteListing: async () => {},
  };
  const owner = renderToStaticMarkup(React.createElement(BookListingCard, { ...props, isOwner: true }));
  const viewer = renderToStaticMarkup(React.createElement(BookListingCard, { ...props, isOwner: false }));
  assert.ok(owner.includes("Đánh dấu Đã bán"));
  assert.ok(owner.includes("Xóa bài đăng"));
  assert.ok(!viewer.includes("Xóa bài đăng"));
  assert.ok(viewer.includes("Xem chi tiết &amp; Liên hệ"));
  assert.ok(viewer.includes('href="/books/book-1"'));
  assert.ok(viewer.includes("7/12/2026"));
});
