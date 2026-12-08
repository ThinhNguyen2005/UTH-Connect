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
    "next/navigation": { useRouter: () => ({ refresh: () => {} }) },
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
    "next/navigation": { useRouter: () => ({ refresh: () => {} }) },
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

  // 1. Public SSR listing is visible before auth confirms; owner actions stay hidden.
  const initialHtml = render();
  assert.ok(initialHtml.includes("Book of A"));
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

test("books client integration with real Refine and QueryClientProvider updates identity B on refetchIdentity and ignores late A response", async () => {
  const { createRoot } = require("react-dom/client");
  const act = React.act ?? require("react-dom/test-utils").act;
  const { QueryClient, QueryClientProvider } = require("@tanstack/react-query");
  const { Refine } = require("@refinedev/core");

  class MiniNode {
    constructor(nodeType, nodeName) {
      this.nodeType = nodeType;
      this.nodeName = nodeName;
      this.childNodes = [];
      this.parentNode = null;
      this.ownerDocument = null;
      this._listeners = new Map();
    }
    get firstChild() { return this.childNodes[0] ?? null; }
    get lastChild() { return this.childNodes[this.childNodes.length - 1] ?? null; }
    get nextSibling() {
      if (!this.parentNode) return null;
      const idx = this.parentNode.childNodes.indexOf(this);
      return idx >= 0 ? this.parentNode.childNodes[idx + 1] ?? null : null;
    }
    get previousSibling() {
      if (!this.parentNode) return null;
      const idx = this.parentNode.childNodes.indexOf(this);
      return idx > 0 ? this.parentNode.childNodes[idx - 1] ?? null : null;
    }
    appendChild(child) { return this.insertBefore(child, null); }
    insertBefore(child, ref) {
      if (child.parentNode) child.parentNode.removeChild(child);
      child.parentNode = this;
      child.ownerDocument = this.ownerDocument;
      if (!ref) this.childNodes.push(child);
      else {
        const idx = this.childNodes.indexOf(ref);
        if (idx >= 0) this.childNodes.splice(idx, 0, child);
        else this.childNodes.push(child);
      }
      return child;
    }
    removeChild(child) {
      const idx = this.childNodes.indexOf(child);
      if (idx >= 0) {
        this.childNodes.splice(idx, 1);
        child.parentNode = null;
      }
      return child;
    }
    addEventListener(type, fn) {
      if (!this._listeners.has(type)) this._listeners.set(type, new Set());
      this._listeners.get(type).add(fn);
    }
    removeEventListener(type, fn) { this._listeners.get(type)?.delete(fn); }
    dispatchEvent(event) {
      event.target = event.target ?? this;
      let cur = this;
      while (cur) {
        event.currentTarget = cur;
        const set = cur._listeners.get(event.type);
        if (set) for (const fn of [...set]) fn.call(cur, event);
        cur = event.bubbles ? cur.parentNode : null;
      }
      return !event.defaultPrevented;
    }
  }
  class MiniText extends MiniNode {
    constructor(text) { super(3, "#text"); this._data = String(text); }
    get nodeValue() { return this._data; }
    set nodeValue(v) { this._data = String(v); }
    get textContent() { return this._data; }
    set textContent(v) { this._data = String(v); }
  }
  class MiniElement extends MiniNode {
    constructor(tagName) {
      super(1, tagName.toUpperCase());
      this.tagName = tagName.toUpperCase();
      this.attributes = new Map();
      this.style = {};
      this.namespaceURI = "http://www.w3.org/1999/xhtml";
    }
    get options() {
      const out = [];
      const walk = n => {
        for (const c of n.childNodes || []) {
          if (c.tagName === "OPTION") out.push(c);
          walk(c);
        }
      };
      walk(this);
      return out;
    }
    setAttribute(k, v) {
      this.attributes.set(k, String(v));
      if (k === "value") this.value = String(v);
    }
    getAttribute(k) { return this.attributes.get(k) ?? null; }
    removeAttribute(k) { this.attributes.delete(k); }
    hasAttribute(k) { return this.attributes.has(k); }
    get textContent() { return this.childNodes.map(c => c.textContent).join(""); }
    set textContent(v) {
      this.childNodes = [];
      if (v !== "" && v != null) {
        const t = new MiniText(v);
        t.ownerDocument = this.ownerDocument;
        this.appendChild(t);
      }
    }
    get innerHTML() {
      return this.childNodes.map(c => c.nodeType === 3 ? c.textContent : c.outerHTML).join("");
    }
    set innerHTML(_v) { this.childNodes = []; }
    get outerHTML() {
      const attrs = [...this.attributes.entries()].map(([k, v]) => ` ${k}="${v}"`).join("");
      return `<${this.tagName.toLowerCase()}${attrs}>${this.innerHTML}</${this.tagName.toLowerCase()}>`;
    }
    click() {
      this.dispatchEvent({ type: "click", bubbles: true, cancelable: true, preventDefault() { this.defaultPrevented = true; } });
    }
  }
  const doc = new MiniNode(9, "#document");
  doc.ownerDocument = doc;
  doc.documentElement = new MiniElement("html");
  doc.documentElement.ownerDocument = doc;
  doc.body = new MiniElement("body");
  doc.body.ownerDocument = doc;
  doc.activeElement = doc.body;
  doc.documentElement.appendChild(doc.body);
  doc.createElement = tag => { const el = new MiniElement(tag); el.ownerDocument = doc; return el; };
  doc.createElementNS = (_ns, tag) => doc.createElement(tag);
  doc.createTextNode = text => { const t = new MiniText(text); t.ownerDocument = doc; return t; };
  doc.createComment = text => { const n = new MiniNode(8, "#comment"); n.nodeValue = text; n.textContent = ""; n.ownerDocument = doc; return n; };
  doc.createEvent = () => ({ initEvent(type, bubbles, cancelable) { this.type = type; this.bubbles = bubbles; this.cancelable = cancelable; }, preventDefault() { this.defaultPrevented = true; } });
  class HTMLIFrameElement extends MiniElement {}
  const win = {
    document: doc,
    location: { origin: "http://localhost:3000", href: "http://localhost:3000/books", search: "" },
    navigator: { userAgent: "node" },
    addEventListener() {},
    removeEventListener() {},
    setTimeout, clearTimeout,
    IS_REACT_ACT_ENVIRONMENT: true,
    HTMLElement: MiniElement,
    HTMLIFrameElement,
    Element: MiniElement,
    Node: MiniNode,
    Text: MiniText,
  };
  doc.defaultView = win;

  const prevGlobals = {
    window: globalThis.window,
    document: globalThis.document,
    IS_REACT_ACT_ENVIRONMENT: globalThis.IS_REACT_ACT_ENVIRONMENT,
    HTMLElement: globalThis.HTMLElement,
    Element: globalThis.Element,
    Node: globalThis.Node,
  };
  Object.assign(globalThis, {
    window: win,
    document: doc,
    IS_REACT_ACT_ENVIRONMENT: true,
    HTMLElement: MiniElement,
    Element: MiniElement,
    Node: MiniNode,
  });

  const queryClient = new QueryClient({
    defaultOptions: { queries: { refetchOnWindowFocus: false, retry: false, cacheTime: 0 } },
  });
  const container = doc.createElement("div");
  doc.body.appendChild(container);
  const root = createRoot(container);

  try {
    let activeSession = {
      id: "A", email: "a@ut.edu.vn", display_name: "Sinh viên A",
      role: "student", student_id: "111", student_id_verified: true,
    };
    let authCallback = null;
    let deferredIdentityResolve = null;
    let holdIdentity = false;
    const pendingListings = [];
    const makeBook = (id, title, ownerId) => ({
      id, title, subject: "Math", condition: "GOOD", deal_type: "SALE",
      price_vnd: 50000, status: "AVAILABLE", seller_name: ownerId,
      owner_user_id: ownerId, created_at: "2026-12-06T18:00:00Z",
    });

    const supabaseMock = {
      auth: {
        getUser: async () => {
          if (holdIdentity) {
            await new Promise(resolve => { deferredIdentityResolve = resolve; });
          }
          return {
            data: { user: activeSession ? { id: activeSession.id, email: activeSession.email, user_metadata: {} } : null },
            error: null,
          };
        },
        onAuthStateChange: fn => {
          authCallback = fn;
          return { data: { subscription: { unsubscribe: () => {} } } };
        },
      },
      from: table => {
        let eqId = null;
        return {
          select() { return this; },
          eq(_k, v) { eqId = v; return this; },
          maybeSingle: async () => {
            if (table === "profiles" && activeSession && eqId === activeSession.id) {
              return { data: activeSession, error: null };
            }
            return { data: null, error: null };
          },
        };
      },
    };

    const roles = load("src/utils/roles.ts", {});
    const uthAuth = load("src/utils/uth-auth.ts", { "./roles": roles });
    const errorMessage = load("src/utils/errorMessage.ts", {});
    const registrationInput = load("src/utils/registrationInput.ts", {});
    const { authProvider } = load("src/providers/auth-provider.ts", {
      "@/utils/errorMessage": errorMessage,
      "@/utils/registrationInput": registrationInput,
      "@/utils/supabase-client": { supabaseBrowserClient: supabaseMock },
      "@/utils/uth-auth": uthAuth,
      "@/utils/roles": roles,
    });
    const cardMod = load("src/components/books/BookListingCard.tsx", {
      "next/link": ({ children, ...props }) => React.createElement("a", props, children),
      "next/image": () => null,
      "lucide-react": new Proxy({}, { get: () => () => null }),
      "@/utils/bookImages": { getBookImageUrl: () => null },
    });
    const BookMarket = load("src/components/books/BookMarket.tsx", {
    "next/navigation": { useRouter: () => ({ refresh: () => {} }) },
      "next/link": ({ children, ...props }) => React.createElement("a", props, children),
      "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => React.createElement("div", null, children) },
      "./BookListingCard": cardMod,
      "@/utils/bookImages": { deleteBookImage: async () => {} },
      "@/utils/errorMessage": errorMessage,
      "@/utils/bookListings": { fetchBookListings: () => new Promise(resolve => pendingListings.push(resolve)) },
      "@/utils/supabase-client": { supabaseBrowserClient: supabaseMock },
      "lucide-react": new Proxy({}, { get: () => () => null }),
    }).default;

    await act(async () => {
      root.render(
        React.createElement(
          QueryClientProvider,
          { client: queryClient },
          React.createElement(
            Refine,
            { authProvider, options: { disableTelemetry: true } },
            React.createElement(BookMarket, {
              initialListings: [makeBook("a1", "Book of A", "A")],
              initialError: null,
              initialUserId: "A",
            })
          )
        )
      );
    });
    await act(async () => { await new Promise(r => setTimeout(r, 20)); });

    await act(async () => {
      authCallback("INITIAL_SESSION", { user: { id: "A" } });
      await new Promise(r => setTimeout(r, 20));
    });
    assert.ok(container.innerHTML.includes("Book of A"));
    assert.ok(container.innerHTML.includes('Sách của tôi (<span class="tabular-nums">1</span>)'));
    assert.ok(container.innerHTML.includes("Xóa bài đăng"));

    await act(async () => {
      authCallback("SIGNED_IN", { user: { id: "A-slow" } });
      await new Promise(r => setTimeout(r, 20));
    });
    assert.equal(pendingListings.length, 1);

    holdIdentity = true;
    activeSession = {
      id: "B", email: "b@ut.edu.vn", display_name: "Sinh viên B",
      role: "student", student_id: "222", student_id_verified: true,
    };
    await act(async () => {
      authCallback("SIGNED_IN", { user: { id: "B" } });
      await new Promise(r => setTimeout(r, 20));
    });
    assert.ok(!container.innerHTML.includes("Book of A"));
    assert.ok(!container.innerHTML.includes("Sách của tôi"));
    assert.ok(!container.innerHTML.includes("Xóa bài đăng"));
    assert.equal(pendingListings.length, 2);

    await act(async () => {
      pendingListings[1]([makeBook("b1", "Book of B", "B"), makeBook("c1", "Book of C", "C")]);
      holdIdentity = false;
      if (deferredIdentityResolve) deferredIdentityResolve();
      await new Promise(r => setTimeout(r, 30));
    });

    await act(async () => {
      pendingListings[0]([makeBook("a-late", "Late Book of A", "A")]);
      await new Promise(r => setTimeout(r, 20));
    });

    assert.ok(!container.innerHTML.includes("Book of A"));
    assert.ok(!container.innerHTML.includes("Late Book of A"));
    assert.ok(container.innerHTML.includes("Book of B"));
    assert.ok(container.innerHTML.includes("Book of C"));
    assert.ok(container.innerHTML.includes('Sách của tôi (<span class="tabular-nums">1</span>)'));
    assert.equal((container.innerHTML.match(/Tin của bạn/g) ?? []).length, 1);
    assert.equal((container.innerHTML.match(/Xóa bài đăng/g) ?? []).length, 1);

    function findBtn(el, text) {
      if (!el) return null;
      if (el.tagName === "BUTTON" && el.textContent.includes(text)) return el;
      for (const c of el.childNodes || []) {
        const f = findBtn(c, text);
        if (f) return f;
      }
      return null;
    }
    const myBtn = findBtn(container, "Sách của tôi");
    assert.ok(myBtn);
    await act(async () => { myBtn.click(); });
    assert.ok(container.innerHTML.includes("Đang lọc các tin sách do bạn đăng (1 tin)"));
    assert.ok(container.innerHTML.includes("Book of B"));
    assert.ok(!container.innerHTML.includes("Book of C"));
  } finally {
    await act(async () => { root.unmount(); });
    queryClient.clear();
    Object.assign(globalThis, prevGlobals);
  }
});

test("book mutations refresh only after one confirmed database change", async () => {
  const states = [];
  const refs = [];
  let stateCursor = 0;
  let refCursor = 0;
  let card;
  let refreshes = 0;
  let updateCalls = 0;
  let deleteCalls = 0;
  let imageCleanups = 0;
  const alerts = [];
  let updateResponse = Promise.resolve({ error: null, count: 1 });
  let deleteResponse = { error: null, count: 1 };
  const priorWindow = global.window;
  const priorAlert = global.alert;
  global.window = { confirm: () => true };
  global.alert = message => alerts.push(message);
  try {
    const hooks = {
      ...React,
      useState: initial => {
        const i = stateCursor++;
        if (!(i in states)) states[i] = initial;
        return [states[i], value => { states[i] = typeof value === "function" ? value(states[i]) : value; }];
      },
      useRef: initial => { const i = refCursor++; return refs[i] ??= { current: initial }; },
      useMemo: fn => fn(),
      useCallback: fn => fn,
      useEffect: () => {},
    };
    const item = { id: "book-1", title: "Book", subject: "Math", status: "AVAILABLE",
      condition: "GOOD", deal_type: "SALE", price_vnd: 10, owner_user_id: "A", image_path: "books/one" };
    const query = {
      update(_value, options) {
        assert.equal(options.count, "exact");
        updateCalls++;
        return { eq: () => updateResponse };
      },
      delete(options) {
        assert.equal(options.count, "exact");
        deleteCalls++;
        return { eq: async () => deleteResponse };
      },
    };
    const market = load("src/components/books/BookMarket.tsx", {
      react: hooks,
      "next/navigation": { useRouter: () => ({ refresh: () => { refreshes++; } }) },
      "next/link": ({ children, ...props }) => React.createElement("a", props, children),
      "@refinedev/core": { useGetIdentity: () => ({ data: { id: "A" }, refetch: async () => ({ data: { id: "A" } }) }) },
      "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
      "./BookListingCard": { BookListingCard: props => { card = props; return null; } },
      "@/utils/bookImages": { deleteBookImage: async () => { imageCleanups++; } },
      "@/utils/errorMessage": { getErrorMessage: (_error, fallback) => fallback },
      "@/utils/bookListings": { fetchBookListings: async () => [] },
      "@/utils/supabase-client": { supabaseBrowserClient: { from: () => query, auth: { onAuthStateChange: () => ({ data: { subscription: { unsubscribe() {} } } }) } } },
      "lucide-react": new Proxy({}, { get: () => () => null }),
    });
    stateCursor = 0;
    refCursor = 0;
    renderToStaticMarkup(market.default({ initialListings: [item], initialError: null, initialUserId: "A" }));
    assert.ok(card);

    let releaseUpdate;
    updateResponse = new Promise(resolve => { releaseUpdate = resolve; });
    const first = card.handleToggleStatus(item);
    const duplicate = card.handleToggleStatus(item);
    assert.equal(updateCalls, 1);
    releaseUpdate({ error: null, count: 1 });
    await Promise.all([first, duplicate]);
    assert.equal(refreshes, 1);

    updateResponse = Promise.resolve({ error: null, count: 0 });
    await card.handleToggleStatus(item);
    assert.equal(refreshes, 1);
    assert.equal(updateCalls, 2);

    global.window.confirm = () => false;
    await card.handleDeleteListing(item);
    assert.equal(deleteCalls, 0);
    global.window.confirm = () => true;
    deleteResponse = { error: null, count: 0 };
    await card.handleDeleteListing(item);
    assert.equal(deleteCalls, 1);
    assert.equal(imageCleanups, 0);
    assert.equal(refreshes, 1);

    deleteResponse = { error: null, count: 1 };
    await card.handleDeleteListing(item);
    assert.equal(deleteCalls, 2);
    assert.equal(imageCleanups, 1);
    assert.equal(refreshes, 2);
    assert.equal(alerts.length, 2);
  } finally {
    global.window = priorWindow;
    global.alert = priorAlert;
  }
});