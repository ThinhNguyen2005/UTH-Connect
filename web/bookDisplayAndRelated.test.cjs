const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");

function loadTsModule(relativePath, mocks = {}) {
  const filePath = path.join(__dirname, relativePath);
  const source = fs.readFileSync(filePath, "utf8");
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      jsx: ts.JsxEmit.React,
      esModuleInterop: true,
    },
  });
  const mod = { exports: {} };
  function mockRequire(id) {
    if (Object.hasOwn(mocks, id)) return mocks[id];
    return require(id);
  }
  const fn = new Function("require", "module", "exports", outputText);
  fn(mockRequire, mod, mod.exports);
  return mod.exports;
}

const relatedBooksMod = loadTsModule("src/utils/relatedBooks.ts");
const { selectRelatedBooks } = relatedBooksMod;

function makeBook(overrides) {
  return {
    id: "book-default",
    owner_user_id: "user-1",
    title: "Giáo trình mẫu",
    subject: "CNTT",
    condition: "GOOD",
    deal_type: "SALE",
    price_vnd: 50000,
    description: "",
    seller_name: "Sinh viên UTH",
    image_path: null,
    status: "AVAILABLE",
    created_at: "2026-12-10T00:00:00.000Z",
    ...overrides,
  };
}

test("selectRelatedBooks excludes current, SOLD, and hidden books and prioritizes same subject", () => {
  const current = makeBook({
    id: "cur",
    title: "Bài giảng Kỹ thuật lập trình",
    subject: "CNTT",
    deal_type: "SALE",
  });

  const candidates = [
    current,
    makeBook({ id: "sold-same", subject: "CNTT", status: "SOLD", created_at: "2026-12-15T00:00:00.000Z" }),
    makeBook({ id: "hidden-same", subject: "CNTT", is_hidden: true, created_at: "2026-12-15T00:00:00.000Z" }),
    makeBook({ id: "other-new", title: "Kinh tế lượng", subject: "Kinh tế", deal_type: "EXCHANGE", created_at: "2026-12-15T00:00:00.000Z" }),
    makeBook({ id: "same-subject-old", title: "Kiến trúc máy tính", subject: "cntt", deal_type: "EXCHANGE", created_at: "2026-12-01T00:00:00.000Z" }),
    makeBook({ id: "same-subject-sale", title: "Cấu trúc dữ liệu", subject: "CNTT", deal_type: "SALE", created_at: "2026-12-02T00:00:00.000Z" }),
    makeBook({ id: "keyword-match", title: "Kỹ thuật lập trình nâng cao", subject: "Khoa học máy tính", deal_type: "SALE", created_at: "2026-12-12T00:00:00.000Z" }),
    makeBook({ id: "other-sale", title: "Tiếng Anh chuyên ngành", subject: "Ngoại ngữ", deal_type: "SALE", created_at: "2026-12-14T00:00:00.000Z" }),
  ];

  const related = selectRelatedBooks(current, candidates, 4);

  assert.deepEqual(
    related.map((b) => b.id),
    ["same-subject-sale", "same-subject-old", "keyword-match", "other-sale"]
  );
});

test("selectRelatedBooks falls back to other available book categories when same-subject count is low", () => {
  const current = makeBook({
    id: "cur",
    title: "Luật Hàng hải",
    subject: "Hàng hải",
    deal_type: "SALE",
  });

  const candidates = [
    makeBook({ id: "b1", title: "Kinh tế vận tải", subject: "Kinh tế", deal_type: "EXCHANGE", created_at: "2026-12-14T00:00:00.000Z" }),
    makeBook({ id: "b2", title: "Giải tích 1", subject: "Đại cương", deal_type: "SALE", created_at: "2026-12-13T00:00:00.000Z" }),
  ];

  const related = selectRelatedBooks(current, candidates, 4);
  assert.deepEqual(
    related.map((b) => b.id),
    ["b2", "b1"]
  );
});

test("all books and incidents Web surfaces reuse FullImageFrame and contain zero object-cover", () => {
  const files = [
    "src/components/ui/FullImageFrame.tsx",
    "src/components/books/BookListingCard.tsx",
    "src/app/books/[id]/page.tsx",
    "src/app/books/create/page.tsx",
    "src/app/admin/books/page.tsx",
    "src/app/admin/incidents/page.tsx",
    "src/app/admin/incidents/[id]/page.tsx",
  ];

  for (const rel of files) {
    const content = fs.readFileSync(path.join(__dirname, rel), "utf8");
    assert.equal(
      content.includes("object-cover"),
      false,
      `${rel} must not use object-cover (images must display 100% uncropped)`
    );
    if (rel !== "src/components/ui/FullImageFrame.tsx") {
      assert.equal(
        content.includes("FullImageFrame"),
        true,
        `${rel} should reuse FullImageFrame`
      );
    }
  }

  const fullImageSrc = fs.readFileSync(
    path.join(__dirname, "src/components/ui/FullImageFrame.tsx"),
    "utf8"
  );
  assert.equal(fullImageSrc.includes("object-contain"), true);

  const detailSrc = fs.readFileSync(
    path.join(__dirname, "src/app/books/[id]/page.tsx"),
    "utf8"
  );
  assert.equal(detailSrc.includes("BookListingCard"), true, "Book detail should reuse BookListingCard for related books");
  assert.equal(detailSrc.includes("selectRelatedBooks"), true, "Book detail should compute related books");
});

test("Android IncidentImage and Books surfaces use ContentScale.Fit (never ContentScale.Crop)", () => {
  const androidFiles = [
    "../app/src/main/java/com/giathinh/uthconnect/presentation/incidents/IncidentImage.kt",
    "../app/src/main/java/com/giathinh/uthconnect/presentation/books/BooksScreen.kt",
    "../app/src/main/java/com/giathinh/uthconnect/presentation/books/BooksSheets.kt",
  ];

  for (const rel of androidFiles) {
    const content = fs.readFileSync(path.join(__dirname, rel), "utf8");
    assert.equal(
      content.includes("ContentScale.Crop"),
      false,
      `${rel} must not use ContentScale.Crop`
    );
    assert.equal(
      content.includes("ContentScale.Fit"),
      true,
      `${rel} should use ContentScale.Fit`
    );
  }
});

test("BookDetailPage renders book detail immediately while related book queries are still pending and ignores stale IDs", async () => {
  const states = [];
  const refs = [];
  let stateCursor = 0;
  let refCursor = 0;
  let effectCallbacks = [];

  const mockReact = {
    ...React,
    useState(init) {
      const i = stateCursor++;
      if (!(i in states)) states[i] = typeof init === "function" ? init() : init;
      return [
        states[i],
        (val) => {
          states[i] = typeof val === "function" ? val(states[i]) : val;
        },
      ];
    },
    useRef(init) {
      const i = refCursor++;
      return refs[i] ?? (refs[i] = { current: init });
    },
    useCallback(fn) {
      return fn;
    },
    useEffect(fn) {
      effectCallbacks.push(fn);
    },
  };
  mockReact.default = mockReact;

  const bookA = makeBook({ id: "book-a", title: "Kiến trúc máy tính", subject: "CNTT", contact: "0912345678" });
  const bookB = makeBook({ id: "book-b", title: "Kinh tế lượng", subject: "Kinh tế", contact: "0988777666" });
  const staleRelatedForA = [makeBook({ id: "rel-a", title: "Kỹ thuật lập trình", subject: "CNTT" })];

  const pendingRelatedResolvers = [];

  const mockSupabase = {
    from() {
      const state = { isDetail: false, eqId: null };
      const builder = {
        select() { return builder; },
        eq(col, val) {
          if (col === "id") {
            state.isDetail = true;
            state.eqId = val;
          }
          return builder;
        },
        neq() { return builder; },
        order() { return builder; },
        limit() {
          return new Promise((resolve) => {
            pendingRelatedResolvers.push(resolve);
          });
        },
        maybeSingle: async () => ({
          data: state.eqId === "book-a" ? bookA : bookB,
          error: null,
        }),
      };
      return builder;
    },
  };

  const Page = loadTsModule("src/app/books/[id]/page.tsx", {
    react: mockReact,
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/navigation": { useRouter: () => ({ push: () => {}, refresh: () => {} }) },
    "@refinedev/core": { useGetIdentity: () => ({ data: { id: "visitor-1" } }) },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/components/ui/FullImageFrame": { FullImageFrame: () => null },
    "@/components/books/BookListingCard": { BookListingCard: ({ item }) => React.createElement("article", null, item.title) },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/bookImages": { getBookImageUrl: () => null, deleteUnreferencedBookImage: async () => true },
    "@/utils/relatedBooks": relatedBooksMod,
    "@/utils/zaloUrl": { extractPhoneForTel: () => null, resolveBookZaloUrl: () => null },
    "@/utils/errorMessage": { getErrorMessage: (e, fb) => (e && e.message) || fb },
    "@/features/books/queries": {
      allocateBookMutationToken: () => 1,
      BOOK_DETAIL_SELECT: "*, profiles:owner_user_id(display_name, email, student_id)",
      BOOK_MUTATION_RETURN_COLUMNS: "id",
      bookKeys: { detail: (uid, id) => ["books", uid, "detail", id] },
      captureBookSessionEpoch: () => ({ generation: 1, userId: "visitor-1", authScope: "user" }),
      reconcileBookMutation: async () => true,
      useOptionalQueryClient: () => null,
    },
    "@/utils/sessionCacheCoordinator": { isSessionEpochCurrent: () => true },
    "lucide-react": new Proxy({}, { get: () => () => null }),
  }).default;

  const renderWithId = (id) => {
    stateCursor = 0;
    refCursor = 0;
    effectCallbacks = [];
    return Page({ params: { id } });
  };

  // Load book A
  renderWithId("book-a");
  effectCallbacks[0]();
  await new Promise((r) => setImmediate(r));

  // states[0] = book, states[1] = relatedBooks, states[2] = loading
  assert.equal(states[0]?.id, "book-a");
  assert.equal(states[2], false, "loading must be false immediately after main book loads even while related queries are pending");
  assert.equal(pendingRelatedResolvers.length, 2, "both related queries should still be pending");

  // Switch to book B before book A's related queries resolve
  renderWithId("book-b");
  effectCallbacks[0]();
  await new Promise((r) => setImmediate(r));
  assert.equal(states[0]?.id, "book-b");
  assert.equal(states[2], false);

  // Now resolve stale book A related queries
  pendingRelatedResolvers[0]({ data: staleRelatedForA, error: null });
  pendingRelatedResolvers[1]({ data: staleRelatedForA, error: null });
  await new Promise((r) => setImmediate(r));

  assert.deepEqual(states[1], [], "stale related books from previous book ID must be discarded");
});

test("FullImageFrame zoom dialog moves focus into modal, traps Tab/Shift+Tab, and restores focus on Escape (W3C APG)", () => {
  const modalFocus = loadTsModule("src/utils/modalFocus.ts");
  const states = [];
  const refs = [];
  let stateCursor = 0;
  let refCursor = 0;
  let effectCleanup = null;
  let lastEffect = null;

  const mockReact = {
    ...React,
    useState(init) {
      const i = stateCursor++;
      if (!(i in states)) states[i] = typeof init === "function" ? init() : init;
      return [
        states[i],
        (val) => {
          states[i] = typeof val === "function" ? val(states[i]) : val;
        },
      ];
    },
    useRef(init) {
      const i = refCursor++;
      return refs[i] ?? (refs[i] = { current: init });
    },
    useCallback(fn) {
      return fn;
    },
    useEffect(fn) {
      lastEffect = fn;
    },
  };
  mockReact.default = mockReact;

  const { FullImageFrame } = loadTsModule("src/components/ui/FullImageFrame.tsx", {
    react: mockReact,
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/utils/modalFocus": modalFocus,
  });

  const focusLog = [];
  const triggerEl = { id: "trigger", focus: () => focusLog.push("trigger") };
  const closeEl = { id: "close", focus: () => focusLog.push("close") };
  const dialogEl = {
    open: false,
    showModal() { this.open = true; },
    close() { this.open = false; },
    querySelectorAll: () => [closeEl],
  };

  const prevDoc = globalThis.document;
  globalThis.document = { activeElement: triggerEl };

  try {
    const render = () => {
      stateCursor = 0;
      refCursor = 0;
      lastEffect = null;
      return FullImageFrame({ src: "https://example.com/book.jpg", alt: "Sách mẫu", zoomable: true });
    };

    const findByType = (node, type) => {
      if (!node || typeof node !== "object") return null;
      if (node.type === type) return node;
      const children = React.Children.toArray(node.props?.children);
      for (const child of children) {
        const found = findByType(child, type);
        if (found) return found;
      }
      return null;
    };

    // Initial render -> click zoom trigger (same as Enter/Click on button)
    let tree = render();
    refs[0].current = triggerEl;
    const triggerBtn = findByType(tree, "button");
    assert.ok(triggerBtn, "zoom trigger button should exist");
    triggerBtn.props.onClick();

    // Re-render with zoomOpen = true
    tree = render();
    refs[1].current = dialogEl;
    refs[2].current = closeEl;
    effectCleanup = lastEffect();

    assert.equal(dialogEl.open, true, "dialog.showModal() should open the modal");
    assert.equal(focusLog[focusLog.length - 1], "close", "initial focus should move to close button");

    // Simulate Tab & Shift+Tab while focus is on close button
    globalThis.document.activeElement = closeEl;
    const dialogNode = findByType(tree, "dialog");
    assert.ok(dialogNode, "zoom modal should use native <dialog>");

    let tabPrevented = false;
    dialogNode.props.onKeyDown({ key: "Tab", shiftKey: false, preventDefault: () => { tabPrevented = true; } });
    assert.equal(tabPrevented, true, "Tab must stay trapped inside modal");
    assert.equal(focusLog[focusLog.length - 1], "close");

    let shiftTabPrevented = false;
    dialogNode.props.onKeyDown({ key: "Tab", shiftKey: true, preventDefault: () => { shiftTabPrevented = true; } });
    assert.equal(shiftTabPrevented, true, "Shift+Tab must stay trapped inside modal");
    assert.equal(focusLog[focusLog.length - 1], "close");

    // Simulate Escape -> closes modal and restores focus to trigger button
    let escPrevented = false;
    dialogNode.props.onKeyDown({ key: "Escape", preventDefault: () => { escPrevented = true; } });
    assert.equal(escPrevented, true, "Escape should be handled by modal focus trap");
    assert.equal(states[1], false, "zoomOpen should become false on Escape");

    if (typeof effectCleanup === "function") effectCleanup();
    assert.equal(dialogEl.open, false, "dialog.close() should close the modal");
    assert.equal(focusLog[focusLog.length - 1], "trigger", "focus must be restored to trigger button");
  } finally {
    globalThis.document = prevDoc;
  }
});

test("BookDetailPage filters hidden books at query layer in admin session and falls back cleanly on legacy schema", async () => {
  function runWithFixture({ hasIsHiddenColumn, rows }) {
    const states = [];
    const refs = [];
    let stateCursor = 0;
    let refCursor = 0;
    let effectCallbacks = [];
    const executedQueries = [];

    const mockReact = {
      ...React,
      useState(init) {
        const i = stateCursor++;
        if (!(i in states)) states[i] = typeof init === "function" ? init() : init;
        return [
          states[i],
          (val) => {
            states[i] = typeof val === "function" ? val(states[i]) : val;
          },
        ];
      },
      useRef(init) {
        const i = refCursor++;
        return refs[i] ?? (refs[i] = { current: init });
      },
      useCallback(fn) {
        return fn;
      },
      useEffect(fn) {
        effectCallbacks.push(fn);
      },
    };
    mockReact.default = mockReact;

    const projectRow = (row, cols) => {
      if (!cols || cols.includes("*")) return { ...row };
      const out = {};
      for (const col of cols.split(",").map((c) => c.trim())) {
        if (col in row) out[col] = row[col];
      }
      return out;
    };

    const mockSupabase = {
      from() {
        const q = { cols: "", eqs: [], neqs: [] };
        const builder = {
          select(cols) { q.cols = cols; return builder; },
          eq(col, val) { q.eqs.push([col, val]); return builder; },
          neq(col, val) { q.neqs.push([col, val]); return builder; },
          order() { return builder; },
          async limit(n) {
            executedQueries.push({ cols: q.cols, eqs: [...q.eqs], neqs: [...q.neqs] });
            const touchesHidden =
              q.cols.includes("is_hidden") || q.eqs.some(([c]) => c === "is_hidden");
            if (!hasIsHiddenColumn && touchesHidden) {
              return {
                data: null,
                error: { code: "42703", message: 'column book_listings.is_hidden does not exist' },
              };
            }
            // Admin RLS allows reading hidden rows unless filtered by query
            const filtered = rows
              .filter((r) => q.eqs.every(([c, v]) => r[c] === v))
              .filter((r) => q.neqs.every(([c, v]) => r[c] !== v))
              .slice(0, n)
              .map((r) => projectRow(r, q.cols));
            return { data: filtered, error: null };
          },
          async maybeSingle() {
            const idEq = q.eqs.find(([c]) => c === "id");
            const found = rows.find((r) => r.id === idEq?.[1]) ?? null;
            return { data: found, error: null };
          },
        };
        return builder;
      },
    };

    const Page = loadTsModule("src/app/books/[id]/page.tsx", {
      react: mockReact,
      "next/link": ({ children, ...props }) => React.createElement("a", props, children),
      "next/navigation": { useRouter: () => ({ push: () => {}, refresh: () => {} }) },
      "@refinedev/core": { useGetIdentity: () => ({ data: { id: "admin-1", role: "admin" } }) },
      "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
      "@/components/ui/FullImageFrame": { FullImageFrame: () => null },
      "@/components/books/BookListingCard": { BookListingCard: ({ item }) => React.createElement("article", null, item.title) },
      "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
      "@/utils/bookImages": { getBookImageUrl: () => null, deleteUnreferencedBookImage: async () => true },
      "@/utils/relatedBooks": relatedBooksMod,
      "@/utils/zaloUrl": { extractPhoneForTel: () => null, resolveBookZaloUrl: () => null },
      "@/utils/errorMessage": { getErrorMessage: (e, fb) => (e && e.message) || fb },
      "@/features/books/queries": {
        allocateBookMutationToken: () => 1,
        BOOK_DETAIL_SELECT: "*, profiles:owner_user_id(display_name, email, student_id)",
        BOOK_MUTATION_RETURN_COLUMNS: "id",
        bookKeys: { detail: (uid, id) => ["books", uid, "detail", id] },
        captureBookSessionEpoch: () => ({ generation: 1, userId: "admin-1", authScope: "admin" }),
        isAuthStatusFailure: () => null,
        reconcileBookMutation: async () => true,
        useOptionalQueryClient: () => null,
      },
      "@/utils/sessionCacheCoordinator": {
        invalidateSessionCaches: () => {},
        isSessionEpochCurrent: () => true,
        subscribeSessionInvalidation: () => () => {},
      },
      "lucide-react": new Proxy({}, { get: () => () => null }),
    }).default;

    return {
      async run(bookId) {
        stateCursor = 0;
        refCursor = 0;
        effectCallbacks = [];
        Page({ params: { id: bookId } });
        effectCallbacks[0]();
        await new Promise((r) => setImmediate(r));
        await new Promise((r) => setImmediate(r));
        return { relatedBooks: states[1], executedQueries };
      },
    };
  }

  const adminRows = [
    makeBook({ id: "cur-book", title: "Kiến trúc máy tính", subject: "CNTT", is_hidden: false, contact: "0912345678" }),
    makeBook({ id: "hidden-same", title: "Sách bị ẩn", subject: "CNTT", is_hidden: true, created_at: "2026-12-16T00:00:00.000Z" }),
    makeBook({ id: "visible-same", title: "Kỹ thuật lập trình", subject: "CNTT", is_hidden: false, created_at: "2026-12-15T00:00:00.000Z" }),
    makeBook({ id: "visible-other", title: "Kinh tế lượng", subject: "Kinh tế", is_hidden: false, created_at: "2026-12-14T00:00:00.000Z" }),
  ];

  // 1. Admin session with is_hidden column: hidden-same must be excluded at query layer
  const adminResult = await runWithFixture({ hasIsHiddenColumn: true, rows: adminRows }).run("cur-book");
  assert.equal(adminResult.executedQueries.length, 2);
  for (const q of adminResult.executedQueries) {
    assert.equal(
      q.eqs.some(([c, v]) => c === "is_hidden" && v === false),
      true,
      "related queries must filter is_hidden = false"
    );
  }
  assert.deepEqual(
    adminResult.relatedBooks.map((b) => b.id),
    ["visible-same", "visible-other"],
    "hidden book must never appear in admin related recommendations"
  );

  // 2. Legacy schema without is_hidden column: falls back cleanly without failing
  const legacyRows = [
    makeBook({ id: "cur-book", title: "Kiến trúc máy tính", subject: "CNTT", contact: "0912345678" }),
    makeBook({ id: "legacy-same", title: "Cấu trúc dữ liệu", subject: "CNTT", created_at: "2026-12-15T00:00:00.000Z" }),
  ];
  const legacyResult = await runWithFixture({ hasIsHiddenColumn: false, rows: legacyRows }).run("cur-book");
  assert.equal(legacyResult.executedQueries.length, 4, "should retry both queries without is_hidden on 42703");
  assert.deepEqual(
    legacyResult.relatedBooks.map((b) => b.id),
    ["legacy-same"],
    "legacy schema fallback must still return related books"
  );
});
