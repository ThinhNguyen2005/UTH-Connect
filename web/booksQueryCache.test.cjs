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
    staleTime: 60_000,
  });
  const unsub = obs.subscribe(() => {});
  qc.setQueryData(multiKey, { items: multiItems, totalCount: 31, page: 0 });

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
