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

test("books client behavioral UI re-render isolates owner filter, count and actions across identity update and late responses", async () => {
  const states = [];
  const refs = [];
  const effects = [];
  const pending = [];
  const scheduled = new Map();
  let stateCursor = 0;
  let refCursor = 0;
  let timerId = 0;
  let authCallback;
  let currentIdentity = { id: "A", name: "User A", role: "student" };
  const makeBook = (id, title, ownerId) => ({
    id, title, subject: "Math", condition: "GOOD", deal_type: "SALE",
    price_vnd: 50000, status: "AVAILABLE", seller_name: ownerId,
    owner_user_id: ownerId, created_at: "2026-12-06T18:00:00Z",
  });
  const cardModule = load("src/components/books/BookListingCard.tsx", {
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/image": () => null,
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/utils/bookImages": { getBookImageUrl: () => null },
  });
  const hooks = {
    ...React,
    useState: initial => {
      const i = stateCursor++;
      if (!(i in states)) states[i] = initial;
      return [states[i], value => { states[i] = typeof value === "function" ? value(states[i]) : value; }];
    },
    useRef: initial => {
      const i = refCursor++;
      return refs[i] ?? (refs[i] = { current: initial });
    },
    useCallback: fn => fn,
    useMemo: fn => fn(),
    useEffect: fn => { if (effects.length === 0) effects.push(fn); },
  };
  const market = load("src/components/books/BookMarket.tsx", {
    react: hooks,
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "@refinedev/core": {
      useGetIdentity: () => ({
        data: currentIdentity,
        refetch: () => Promise.resolve({ data: currentIdentity }),
      }),
    },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => React.createElement("div", null, children) },
    "./BookListingCard": cardModule,
    "@/utils/bookImages": { deleteBookImage: async () => {} },
    "@/utils/errorMessage": { getErrorMessage: (_error, fallback) => fallback },
    "@/utils/bookListings": { fetchBookListings: () => new Promise(resolve => pending.push(resolve)) },
    "@/utils/supabase-client": {
      supabaseBrowserClient: {
        auth: {
          onAuthStateChange: callback => {
            authCallback = callback;
            return { data: { subscription: { unsubscribe: () => {} } } };
          },
        },
      },
    },
    "lucide-react": new Proxy({}, { get: () => () => null }),
  }, {
    setTimeout: callback => { scheduled.set(++timerId, callback); return timerId; },
    clearTimeout: id => scheduled.delete(id),
  });

  const props = {
    initialListings: [makeBook("a1", "Book of A", "A")],
    initialError: null,
    initialUserId: "A",
  };
  const renderTree = () => {
    stateCursor = 0;
    refCursor = 0;
    return market.default(props);
  };
  const render = () => renderToStaticMarkup(renderTree());

  // 1. Before auth confirms: skeleton shown, Book of A and owner tab hidden.
  const initialHtml = render();
  assert.ok(!initialHtml.includes("Book of A"));
  assert.ok(!initialHtml.includes("Sách của tôi"));

  // 2. Confirm session for A: count=1 and owner buttons visible on Book of A.
  const cleanup = effects[0]();
  authCallback("INITIAL_SESSION", { user: { id: "A" } });
  const aHtml = render();
  assert.ok(aHtml.includes("Book of A"));
  assert.ok(aHtml.includes("Sách của tôi (<span class=\"tabular-nums\">1</span>)"));
  assert.ok(aHtml.includes("Tin của bạn"));
  assert.ok(aHtml.includes("Đánh dấu Đã bán"));
  assert.ok(aHtml.includes("Xóa bài đăng"));

  // 3. Cross-tab switch to B while Refine identity still holds stale A.
  authCallback("SIGNED_IN", { user: { id: "B" } });
  const transitioningHtml = render();
  assert.ok(!transitioningHtml.includes("Book of A"));
  assert.ok(!transitioningHtml.includes("Sách của tôi"));
  assert.ok(!transitioningHtml.includes("Tin của bạn"));

  // Run deferred refetchIdentity + fetchListings for B; also verify stale A state cannot leak back.
  for (const cb of scheduled.values()) cb();
  scheduled.clear();
  assert.equal(pending.length, 1);
  currentIdentity = { id: "B", name: "User B", role: "student" };
  pending[0]([makeBook("b1", "Book of B", "B"), makeBook("c1", "Book of C", "C")]);
  await new Promise(resolve => setImmediate(resolve));

  const bTree = renderTree();
  const bHtml = renderToStaticMarkup(bTree);
  assert.ok(!bHtml.includes("Book of A"));
  assert.ok(bHtml.includes("Book of B"));
  assert.ok(bHtml.includes("Book of C"));
  assert.ok(bHtml.includes("Sách của tôi (<span class=\"tabular-nums\">1</span>)"));
  assert.equal((bHtml.match(/Tin của bạn/g) ?? []).length, 1);
  assert.equal((bHtml.match(/Xóa bài đăng/g) ?? []).length, 1);

  // 4. Click "Sách của tôi" button for B: only Book of B remains.
  function findMyBooksButton(node) {
    if (!node || typeof node !== "object") return null;
    if (node.type === "button" && JSON.stringify(node.props?.children).includes("Sách của tôi")) return node;
    for (const c of React.Children.toArray(node.props?.children)) {
      const found = findMyBooksButton(c);
      if (found) return found;
    }
    return null;
  }
  const myBooksBtn = findMyBooksButton(bTree);
  assert.ok(myBooksBtn);
  myBooksBtn.props.onClick();
  const mineHtml = render();
  assert.ok(mineHtml.includes("Đang lọc các tin sách do bạn đăng (1 tin)"));
  assert.ok(mineHtml.includes("Book of B"));
  assert.ok(!mineHtml.includes("Book of C"));
  cleanup();
});

test("books create refreshes router cache before navigating back to /books", async () => {
  const calls = [];
  const states = [];
  let cursor = 0;
  let tree;
  const router = {
    refresh: () => calls.push("refresh"),
    push: url => calls.push(`push:${url}`),
  };
  const page = load("src/app/books/create/page.tsx", {
    react: {
      ...React,
      useState: initial => {
        const i = cursor++;
        if (!(i in states)) states[i] = initial;
        return [states[i], v => { states[i] = typeof v === "function" ? v(states[i]) : v; }];
      },
      useEffect: () => {},
    },
    "next/navigation": { useRouter: () => router },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "@refinedev/core": { useGetIdentity: () => ({ data: { id: "user-1", name: "QA Student" } }) },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => React.createElement("div", null, children) },
    "@/utils/bookImages": { uploadBookImage: async () => null },
    "@/utils/errorMessage": { getErrorMessage: (_e, fallback) => fallback },
    "@/utils/supabase-client": {
      supabaseBrowserClient: {
        from: () => ({ insert: async () => ({ error: null }) }),
      },
    },
    "lucide-react": new Proxy({}, { get: () => () => null }),
  });

  // Pre-fill validated fields: title(0), subject(1), condition(2), dealType(3), priceVnd(4), desc(5), sellerName(6), contact(7)
  tree = page.default();
  states[0] = "Giáo trình Giải tích";
  states[1] = "Toán";
  states[6] = "QA Student";
  states[7] = "0901234567";
  cursor = 0;
  tree = page.default();

  function findForm(node) {
    if (!node || typeof node !== "object") return null;
    if (node.type === "form") return node;
    for (const c of React.Children.toArray(node.props?.children)) {
      const f = findForm(c);
      if (f) return f;
    }
    return null;
  }
  const form = findForm(tree);
  assert.ok(form);
  await form.props.onSubmit({ preventDefault() {} });
  assert.deepEqual(calls, ["refresh", "push:/books"]);
});
