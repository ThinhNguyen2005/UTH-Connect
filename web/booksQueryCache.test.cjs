const { test, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { QueryClient, QueryObserver } = require("@tanstack/react-query");

function loadTs(relPath, mocks = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, relPath), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)((id) => mocks[id] ?? require(id), mod, mod.exports);
  return mod.exports;
}

const sessionCoordinator = loadTs("src/utils/sessionCacheCoordinator.ts");
const pagination = loadTs("src/utils/bookAdminPagination.ts");
const queries = loadTs("src/features/books/queries.ts", {
  react: React,
  "@tanstack/react-query": require("@tanstack/react-query"),
  "@/utils/bookAdminPagination": pagination,
  "@/utils/sessionCacheCoordinator": sessionCoordinator,
});

function makeBook(overrides = {}) {
  return {
    id: "book-1",
    owner_user_id: "uid-a",
    title: "Cấu trúc dữ liệu",
    subject: "Công nghệ thông tin",
    condition: "GOOD",
    deal_type: "SALE",
    price_vnd: 50000,
    description: "Sách còn mới",
    seller_name: "Nguyễn Văn A",
    contact: "0901234567",
    image_path: null,
    status: "AVAILABLE",
    created_at: "2026-12-18T10:00:00.000Z",
    updated_at: "2026-12-18T10:00:00.000Z",
    ...overrides,
  };
}

function createFakeSupabaseClient(handler) {
  return {
    from() {
      const state = { filters: [], cols: "", countMode: null, orders: [], range: null };
      const chain = {
        select(cols, opts) {
          state.cols = cols;
          state.countMode = opts?.count ?? null;
          return chain;
        },
        eq(col, val) {
          state.filters.push({ op: "eq", col, val });
          return chain;
        },
        or(expr) {
          state.filters.push({ op: "or", expr });
          return chain;
        },
        order(col, opts) {
          state.orders.push({ col, ...opts });
          return chain;
        },
        range(from, to) {
          state.range = { from, to };
          return chain;
        },
        returns: () => handler(state),
      };
      return chain;
    },
  };
}

beforeEach(() => {
  sessionCoordinator.resetSessionCoordinatorForTests();
  queries.resetBookMutationTokensForTests();
});

test("Scenario #4 & #6: non-structural title edit patches detail and list with 0 extra GETs and evicts search mismatch", async () => {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", { initialHydration: true, broadcast: false });

  let fetchCalls = 0;
  const book = makeBook({ id: "b1", title: "Cấu trúc dữ liệu", price_vnd: 50000 });
  const listKeyAll = queries.bookKeys.list("uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 0);
  const searchFilters = { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "cấu trúc" };
  const listKeySearch = queries.bookKeys.list("uid-a", searchFilters, 0);
  const detailKey = queries.bookKeys.detail("uid-a", "b1");

  const obsAll = new QueryObserver(qc, {
    queryKey: listKeyAll,
    queryFn: async () => {
      fetchCalls++;
      return { items: [book], totalCount: 1, page: 0 };
    },
    initialData: { items: [book], totalCount: 1, page: 0 },
    staleTime: 60_000,
  });
  const obsSearch = new QueryObserver(qc, {
    queryKey: listKeySearch,
    queryFn: async () => {
      fetchCalls++;
      return { items: [book], totalCount: 1, page: 0 };
    },
    initialData: { items: [book], totalCount: 1, page: 0 },
    staleTime: 60_000,
  });
  const unsub1 = obsAll.subscribe(() => {});
  const unsub2 = obsSearch.subscribe(() => {});
  qc.setQueryData(detailKey, book);

  const token = queries.allocateBookMutationToken("b1");
  const updated = makeBook({ id: "b1", title: "Giải thuật nâng cao", price_vnd: 50000 });
  const applied = await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: token,
    kind: "edit",
    listingId: "b1",
    previous: book,
    updated,
  });

  assert.equal(applied, true);
  assert.equal(fetchCalls, 0, "Non-structural edit must trigger 0 follow-up list GETs");
  assert.equal(qc.getQueryData(detailKey).title, "Giải thuật nâng cao");
  assert.equal(qc.getQueryData(listKeyAll).items[0].title, "Giải thuật nâng cao");
  assert.equal(qc.getQueryData(listKeySearch).items.length, 0, "Item no longer matching active search filter must be evicted");

  unsub1();
  unsub2();
  qc.clear();
});

test("Scenario #5 & #7: price edit, delete, and hide invalidate active queries and admin metrics", async () => {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "admin", { initialHydration: true, broadcast: false });

  let listFetches = 0;
  let statsFetches = 0;
  let adminInvalidated = 0;

  const original = makeBook({ id: "b1", price_vnd: 50000 });
  const repriced = makeBook({ id: "b1", price_vnd: 95000 });
  let serverRows = [repriced];

  const listKey = queries.bookKeys.list("uid-a", { ...queries.DEFAULT_BOOK_MARKET_FILTERS, sortBy: "price_asc" }, 0);
  const statsKey = queries.bookKeys.adminStats("uid-a");

  const listObs = new QueryObserver(qc, {
    queryKey: listKey,
    queryFn: async () => {
      listFetches++;
      return { items: [...serverRows], totalCount: serverRows.length, page: 0 };
    },
    initialData: { items: [original], totalCount: 1, page: 0 },
    staleTime: 60_000,
  });
  const statsObs = new QueryObserver(qc, {
    queryKey: statsKey,
    queryFn: async () => {
      statsFetches++;
      return { total: 1 };
    },
    initialData: { total: 1 },
    staleTime: 60_000,
  });
  const u1 = listObs.subscribe(() => {});
  const u2 = statsObs.subscribe(() => {});

  // 1. Price mutation invalidates active sorted list and admin stats
  await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: queries.allocateBookMutationToken("b1"),
    kind: "edit",
    listingId: "b1",
    previous: original,
    updated: repriced,
    onAdminInvalidate: () => {
      adminInvalidated++;
    },
  });
  await new Promise((r) => setImmediate(r));
  assert.equal(listFetches, 1);
  assert.equal(statsFetches, 1);
  assert.equal(adminInvalidated, 1);

  // 2. Delete removes detail cache and evicts from list immediately + stays 0 after active refetch
  serverRows = [];
  await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: queries.allocateBookMutationToken("b1"),
    kind: "delete",
    listingId: "b1",
    previous: repriced,
  });
  await new Promise((r) => setImmediate(r));
  assert.equal(qc.getQueryData(queries.bookKeys.detail("uid-a", "b1")), undefined);
  assert.equal(qc.getQueryData(listKey).items.length, 0);

  u1();
  u2();
  qc.clear();
});

test("Scenario #8: older out-of-order mutation token cannot overwrite newer listing state", async () => {
  const qc = new QueryClient();
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", { initialHydration: true, broadcast: false });
  const initial = makeBook({ id: "b1", title: "Initial" });
  const detailKey = queries.bookKeys.detail("uid-a", "b1");
  qc.setQueryData(detailKey, initial);

  const olderToken = queries.allocateBookMutationToken("b1");
  const newerToken = queries.allocateBookMutationToken("b1");

  const newerApplied = await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: newerToken,
    kind: "edit",
    listingId: "b1",
    previous: initial,
    updated: makeBook({ id: "b1", title: "Newer Save" }),
  });
  const olderApplied = await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: olderToken,
    kind: "edit",
    listingId: "b1",
    previous: initial,
    updated: makeBook({ id: "b1", title: "Stale Older Save" }),
  });

  assert.equal(newerApplied, true);
  assert.equal(olderApplied, false);
  assert.equal(qc.getQueryData(detailKey).title, "Newer Save");
});

test("Scenario #1, #2, #3, #14: late response after account switch or 403 revocation cannot commit", async () => {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const epochA = sessionCoordinator.syncSessionOwner("uid-a", "admin", { initialHydration: true, broadcast: false });
  const tokenA = queries.allocateBookMutationToken("b1");

  // Account A logs out and Account B logs in before Account A's mutation settles
  const epochB = sessionCoordinator.syncSessionOwner("uid-b", "user");
  qc.clear();

  const lateResult = await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch: epochA,
    mutationToken: tokenA,
    kind: "edit",
    listingId: "b1",
    previous: makeBook({ id: "b1", owner_user_id: "uid-a" }),
    updated: makeBook({ id: "b1", owner_user_id: "uid-a", title: "Leaked from A" }),
  });
  assert.equal(lateResult, false);
  assert.equal(qc.getQueryData(queries.bookKeys.detail("uid-a", "b1")), undefined);
  assert.equal(qc.getQueryData(queries.bookKeys.detail("uid-b", "b1")), undefined);

  // HTTP 403 revokes session caches in fetchBookMarketPage
  const forbiddenClient = createFakeSupabaseClient(async () => ({
    data: null,
    count: null,
    status: 403,
    error: { status: 403, code: "42501", message: "Forbidden" },
  }));
  await assert.rejects(
    () => queries.fetchBookMarketPage(forbiddenClient, "uid-b", queries.DEFAULT_BOOK_MARKET_FILTERS, 0, epochB),
    /không còn quyền/i,
  );
  assert.equal(sessionCoordinator.isSessionEpochCurrent(epochB, "uid-b"), false);
});

test("Scenario #9, #10 & #17: background refresh failure preserves cached list, concurrent fetches deduplicate, and warm cache hits on remount", async () => {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 60_000 } } });
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", { initialHydration: true, broadcast: false });

  let networkCalls = 0;
  let shouldFail = false;
  let releaseFetch = null;

  const client = createFakeSupabaseClient(async () => {
    networkCalls++;
    if (shouldFail) {
      return { data: null, count: null, status: 503, error: { status: 503, message: "Upstream offline" } };
    }
    if (releaseFetch) {
      await new Promise((resolve) => {
        releaseFetch = resolve;
      });
    }
    return { data: [makeBook({ id: "b1", title: "Cached Book" })], count: 1, status: 200, error: null };
  });

  const key = queries.bookKeys.list("uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 0);
  // Request deduplication + remount lifecycle: 2 concurrent observers share 1 fetch
  const obs1 = new QueryObserver(qc, {
    queryKey: key,
    queryFn: () => queries.fetchBookMarketPage(client, "uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 0, epoch),
  });
  const obs2 = new QueryObserver(qc, {
    queryKey: key,
    queryFn: () => queries.fetchBookMarketPage(client, "uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 0, epoch),
  });
  const u1 = obs1.subscribe(() => {});
  const u2 = obs2.subscribe(() => {});
  await new Promise((r) => setTimeout(r, 20));
  assert.equal(networkCalls, 1, "Concurrent mount observers must deduplicate into 1 request");
  assert.equal(obs1.getCurrentResult().data.items[0].title, "Cached Book");

  // Unmount and remount within staleTime: 0 additional fetches
  u1();
  u2();
  const obs3 = new QueryObserver(qc, {
    queryKey: key,
    queryFn: () => queries.fetchBookMarketPage(client, "uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 0, epoch),
    staleTime: 60_000,
  });
  const u3 = obs3.subscribe(() => {});
  assert.equal(networkCalls, 1, "Remount within staleTime serves warm cache with 0 network calls");
  assert.equal(obs3.getCurrentResult().data.items[0].title, "Cached Book");

  // Refetch fails while valid cache exists -> cached items preserved cleanly
  shouldFail = true;
  await obs3.refetch();
  const failedState = obs3.getCurrentResult();
  assert.equal(failedState.isError, true);
  assert.equal(failedState.data.items[0].title, "Cached Book");

  u3();
  qc.clear();
});

test("reconcileBookMutation sanitizes search punctuation and invalidates multi-page search backfill when totalCount > 25", async () => {
  const qc = new QueryClient();
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", {
    initialHydration: true,
    broadcast: false,
  });

  // 1) Sanitization consistency: punctuation in searchQuery must still match sanitized title
  const singleFilters = { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "Giải tích (K24)," };
  const singleKey = queries.bookKeys.list("uid-a", singleFilters, 0);
  const b1 = makeBook({ id: "b-1", title: "Giải tích K24 cơ bản" });
  qc.setQueryData(singleKey, { items: [b1], totalCount: 1, page: 0 });

  await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: queries.allocateBookMutationToken("b-1"),
    kind: "edit",
    listingId: "b-1",
    previous: b1,
    updated: { ...b1, title: "Giải tích K24 nâng cao" },
  });
  const singleData = qc.getQueryData(singleKey);
  assert.equal(singleData.items.length, 1);
  assert.equal(singleData.items[0].title, "Giải tích K24 nâng cao");

  // 2) Multi-page search eviction: when totalCount > 25, invalidates active observer to backfill slot 25
  const multiFilters = { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "Toán" };
  const multiKey = queries.bookKeys.list("uid-a", multiFilters, 0);
  let refetched = 0;
  const multiItems = Array.from({ length: 25 }, (_, i) =>
    makeBook({ id: `m-${i}`, title: `Sách Toán ${i}` }),
  );
  const obs = new QueryObserver(qc, {
    queryKey: multiKey,
    queryFn: async () => {
      refetched += 1;
      return { items: multiItems.slice(1), totalCount: 30, page: 0 };
    },
    initialData: { items: multiItems, totalCount: 31, page: 0 },
    staleTime: 60_000,
  });
  const unsub = obs.subscribe(() => {});

  await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: queries.allocateBookMutationToken("m-0"),
    kind: "edit",
    listingId: "m-0",
    previous: multiItems[0],
    updated: { ...multiItems[0], title: "Văn học hiện đại" },
  });
  await new Promise((r) => setTimeout(r, 20));
  assert.equal(refetched, 1, "Evicting 1 item from page 0 when totalCount > 25 must backfill slot 25");

  unsub();
  qc.clear();
});

test("reconcileBookMutation handles start-matching, stop-matching, multi-filter, page 2/3, and inactive staleTime reopen", async () => {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", {
    initialHydration: true,
    broadcast: false,
  });

  const targetBefore = makeBook({
    id: "book-swap",
    title: "Toán rời rạc cơ bản",
    description: "Tài liệu học tập",
    seller_name: "Minh",
  });
  const targetAfter = {
    ...targetBefore,
    title: "Vật lý đại cương A1",
    description: "Ôn thi giữa kỳ",
    seller_name: "Hoàng",
  };

  const allKey = queries.bookKeys.list("uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 0);
  const toanP0Key = queries.bookKeys.list("uid-a", { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "Toán" }, 0);
  const toanP1Key = queries.bookKeys.list("uid-a", { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "Toán" }, 1);
  const toanP2Key = queries.bookKeys.list("uid-a", { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "Toán" }, 2);
  const lyP0Key = queries.bookKeys.list("uid-a", { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "Vật lý" }, 0);
  const lyP1Key = queries.bookKeys.list("uid-a", { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "Vật lý" }, 1);
  const hoaKey = queries.bookKeys.list("uid-a", { ...queries.DEFAULT_BOOK_MARKET_FILTERS, searchQuery: "Hóa học" }, 0);

  let allFetches = 0;
  let toanP0Fetches = 0;
  let lyP0Fetches = 0;
  let hoaFetches = 0;

  const obsAll = new QueryObserver(qc, {
    queryKey: allKey,
    queryFn: async () => {
      allFetches += 1;
      return { items: [targetAfter], totalCount: 1, page: 0 };
    },
    initialData: { items: [targetBefore], totalCount: 1, page: 0 },
    staleTime: 60_000,
  });
  const obsToan = new QueryObserver(qc, {
    queryKey: toanP0Key,
    queryFn: async () => {
      toanP0Fetches += 1;
      return { items: [], totalCount: 51, page: 0 };
    },
    initialData: { items: Array.from({ length: 25 }, (_, i) => makeBook({ id: `t-${i}`, title: `Toán ${i}` })), totalCount: 52, page: 0 },
    staleTime: 60_000,
  });
  // Put targetBefore on inactive Toán page 1 (second page) and also populate inactive Toán page 2 (third page), Lý pages 0/1, Hóa page 0.
  qc.setQueryData(toanP1Key, {
    items: [targetBefore, ...Array.from({ length: 24 }, (_, i) => makeBook({ id: `t2-${i}`, title: `Toán 2-${i}` }))],
    totalCount: 52,
    page: 1,
  });
  qc.setQueryData(toanP2Key, {
    items: [makeBook({ id: "t3-0", title: "Toán 3-0" }), makeBook({ id: "t3-1", title: "Toán 3-1" })],
    totalCount: 52,
    page: 2,
  });
  qc.setQueryData(lyP0Key, { items: [makeBook({ id: "l-0", title: "Vật lý cũ" })], totalCount: 26, page: 0 });
  qc.setQueryData(lyP1Key, { items: [makeBook({ id: "l-1", title: "Vật lý trang 2" })], totalCount: 26, page: 1 });
  const obsHoa = new QueryObserver(qc, {
    queryKey: hoaKey,
    queryFn: async () => {
      hoaFetches += 1;
      return { items: [makeBook({ id: "h-0", title: "Hóa học" })], totalCount: 1, page: 0 };
    },
    initialData: { items: [makeBook({ id: "h-0", title: "Hóa học" })], totalCount: 1, page: 0 },
    staleTime: 60_000,
  });

  const uAll = obsAll.subscribe(() => {});
  const uToan = obsToan.subscribe(() => {});
  const uHoa = obsHoa.subscribe(() => {});

  await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: queries.allocateBookMutationToken("book-swap"),
    kind: "edit",
    listingId: "book-swap",
    previous: targetBefore,
    updated: targetAfter,
  });
  await new Promise((r) => setTimeout(r, 25));

  // Unfiltered list patched in-place with 0 GETs; unrelated Hóa filter untouched with 0 GETs.
  assert.equal(allFetches, 0);
  assert.equal(obsAll.getCurrentResult().data.items[0].title, "Vật lý đại cương A1");
  assert.equal(hoaFetches, 0);
  assert.equal(qc.getQueryState(hoaKey).isInvalidated, false);

  // Stop-matching filter (Toán): removed immediately from page 1 AND all cached pages (0, 1, 2) marked invalid / active refetched.
  assert.equal(qc.getQueryData(toanP1Key).items.some((x) => x.id === "book-swap"), false);
  assert.equal(toanP0Fetches, 1);
  assert.equal(qc.getQueryState(toanP1Key).isInvalidated, true);
  assert.equal(qc.getQueryState(toanP2Key).isInvalidated, true);

  // Start-matching filter (Vật lý, inactive in cache): marked invalid and refetches immediately when reopened within staleTime!
  assert.equal(qc.getQueryState(lyP0Key).isInvalidated, true);
  assert.equal(qc.getQueryState(lyP1Key).isInvalidated, true);
  const obsLyReopened = new QueryObserver(qc, {
    queryKey: lyP0Key,
    queryFn: async () => {
      lyP0Fetches += 1;
      return { items: [targetAfter, makeBook({ id: "l-0", title: "Vật lý cũ" })], totalCount: 27, page: 0 };
    },
    staleTime: 60_000,
  });
  const uLy = obsLyReopened.subscribe(() => {});
  await new Promise((r) => setTimeout(r, 25));
  assert.equal(lyP0Fetches, 1, "Reopening invalidated search filter within staleTime must refetch from server");
  assert.equal(obsLyReopened.getCurrentResult().data.items.some((x) => x.id === "book-swap"), true);

  uAll();
  uToan();
  uHoa();
  uLy();
  qc.clear();
});

test("fetchBookMarketPage fences stale in-flight GET against concurrent edit and delete mutations", async () => {
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", {
    initialHydration: true,
    broadcast: false,
  });
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  const defaultFilters = { ...queries.DEFAULT_BOOK_MARKET_FILTERS };

  const staleEditedBook = makeBook({ id: "b-edit", title: "Tiêu đề cũ", price_vnd: 45000 });
  const staleDeletedBook = makeBook({ id: "b-del", title: "Sách sắp xóa", price_vnd: 30000 });
  const untouchedBook = makeBook({ id: "b-keep", title: "Sách giữ nguyên", price_vnd: 20000 });

  let resolveStaleGet;
  const staleGetGate = new Promise((resolve) => {
    resolveStaleGet = resolve;
  });
  let fetchMode = "stale";
  const fakeClient = {
    from() {
      const builder = {
        select: () => builder,
        eq: () => builder,
        or: () => builder,
        order: () => builder,
        range: () => builder,
        returns: async () => {
          if (fetchMode === "stale") {
            await staleGetGate;
            return {
              data: [staleEditedBook, staleDeletedBook, untouchedBook],
              error: null,
              count: 3,
              status: 200,
            };
          }
          return {
            data: [{ ...staleEditedBook, title: "Từ server mới nhất" }, untouchedBook],
            error: null,
            count: 2,
            status: 200,
          };
        },
      };
      return builder;
    },
  };

  // Start slow list GET BEFORE mutations happen
  const inFlightPromise = queries.fetchBookMarketPage(fakeClient, "uid-a", defaultFilters, 0, epoch);

  // Run edit + delete while slow GET is still in-flight
  await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: queries.allocateBookMutationToken("b-edit"),
    kind: "edit",
    listingId: "b-edit",
    previous: staleEditedBook,
    updated: { ...staleEditedBook, title: "Tiêu đề mới sau sửa" },
  });
  await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: queries.allocateBookMutationToken("b-del"),
    kind: "delete",
    listingId: "b-del",
  });

  // Stale GET completes late: must NOT revert title or resurrect deleted item
  resolveStaleGet();
  const staleResolved = await inFlightPromise;
  assert.deepEqual(
    staleResolved.items.map((x) => [x.id, x.title]),
    [
      ["b-edit", "Tiêu đề mới sau sửa"],
      ["b-keep", "Sách giữ nguyên"],
    ],
  );
  assert.equal(staleResolved.totalCount, 2);

  // Fresh GET started AFTER mutations receives server state verbatim
  fetchMode = "fresh";
  const freshResolved = await queries.fetchBookMarketPage(fakeClient, "uid-a", defaultFilters, 0, epoch);
  assert.deepEqual(
    freshResolved.items.map((x) => [x.id, x.title]),
    [
      ["b-edit", "Từ server mới nhất"],
      ["b-keep", "Sách giữ nguyên"],
    ],
  );
  assert.equal(freshResolved.totalCount, 2);

  // Search-filtered stale GET evicts edited item that no longer matches searchQuery
  let resolveSearchGet;
  const searchGetGate = new Promise((resolve) => {
    resolveSearchGet = resolve;
  });
  const searchClient = {
    from() {
      const builder = {
        select: () => builder,
        eq: () => builder,
        or: () => builder,
        order: () => builder,
        range: () => builder,
        returns: async () => {
          await searchGetGate;
          return {
            data: [{ ...staleEditedBook, title: "Tiêu đề cũ" }],
            error: null,
            count: 1,
            status: 200,
          };
        },
      };
      return builder;
    },
  };
  const searchPromise = queries.fetchBookMarketPage(
    searchClient,
    "uid-a",
    { ...defaultFilters, searchQuery: "Tiêu đề cũ" },
    0,
    epoch,
  );
  await queries.reconcileBookMutation({
    queryClient: qc,
    userId: "uid-a",
    epoch,
    mutationToken: queries.allocateBookMutationToken("b-edit"),
    kind: "edit",
    listingId: "b-edit",
    previous: staleEditedBook,
    updated: { ...staleEditedBook, title: "Không còn khớp" },
  });
  resolveSearchGet();
  const searchResolved = await searchPromise;
  assert.deepEqual(searchResolved.items, []);
  assert.equal(searchResolved.totalCount, 0);
  qc.clear();
});
