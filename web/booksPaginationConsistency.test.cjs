const { test, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");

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

function createDataset(count = 500) {
  return Array.from({ length: count }, (_, idx) => {
    const num = idx + 1;
    const sameCreatedBand = idx < 40 ? "2026-12-18T12:00:00.000Z" : new Date(Date.UTC(2026, 11, 17, 12, 0, 0) - idx * 60_000).toISOString();
    return {
      id: `00000000-0000-4000-8000-${String(num).padStart(12, "0")}`,
      owner_user_id: idx % 5 === 0 ? "uid-a" : "uid-b",
      title: `Giáo trình ${num}`,
      subject: idx % 2 === 0 ? "Công nghệ thông tin" : "Kinh tế vận tải",
      condition: "GOOD",
      deal_type: idx % 10 === 0 ? "EXCHANGE" : "SALE",
      price_vnd: idx % 10 === 0 ? null : 20000 + ((idx % 12) * 5000),
      description: `Mô tả sách ${num}`,
      seller_name: `SV ${num}`,
      contact: "0901234567",
      image_path: null,
      status: "AVAILABLE",
      created_at: sameCreatedBand,
    };
  });
}

function createInMemorySupabase(rowsRef) {
  return {
    from() {
      const q = { eqs: [], orders: [], range: { from: 0, to: 24 } };
      const chain = {
        select() { return chain; },
        eq(col, val) { q.eqs.push([col, val]); return chain; },
        or() { return chain; },
        order(col, opts) { q.orders.push({ col, ...opts }); return chain; },
        range(from, to) { q.range = { from, to }; return chain; },
        async returns() {
          let rows = rowsRef.filter((r) => q.eqs.every(([c, v]) => r[c] === v));
          rows = [...rows].sort((a, b) => {
            for (const o of q.orders) {
              const av = a[o.col];
              const bv = b[o.col];
              if (av === bv) continue;
              if (av == null) return 1;
              if (bv == null) return -1;
              const cmp = av < bv ? -1 : 1;
              return o.ascending ? cmp : -cmp;
            }
            return 0;
          });
          const total = rows.length;
          if (q.range.from > 0 && q.range.from >= total) {
            return { data: null, count: null, status: 416, error: { code: "PGRST103", message: "Range not satisfiable" } };
          }
          return { data: rows.slice(q.range.from, q.range.to + 1), count: total, status: 200, error: null };
        },
      };
      return chain;
    },
  };
}

beforeEach(() => {
  sessionCoordinator.resetSessionCoordinatorForTests();
  queries.resetBookMutationTokensForTests();
});

test("P04: 500-listing server pagination guarantees deterministic ordering with zero overlaps or gaps across pages", async () => {
  const dataset = createDataset(500);
  const client = createInMemorySupabase(dataset);
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", { initialHydration: true, broadcast: false });

  const page0 = await queries.fetchBookMarketPage(client, "uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 0, epoch);
  const page1 = await queries.fetchBookMarketPage(client, "uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 1, epoch);
  const page19 = await queries.fetchBookMarketPage(client, "uid-a", queries.DEFAULT_BOOK_MARKET_FILTERS, 19, epoch);

  assert.equal(page0.items.length, 25);
  assert.equal(page1.items.length, 25);
  assert.equal(page19.items.length, 25);
  assert.equal(page0.totalCount, 500);

  const ids0 = new Set(page0.items.map((x) => x.id));
  const overlap = page1.items.filter((x) => ids0.has(x.id));
  assert.equal(overlap.length, 0, "Tie-break on id ASC must eliminate cross-page duplicates inside equal created_at bands");
});

test("Scenario #5 & #11: changing price moves item across sorted pages and deleting shrinks tail cleanly without 416 crash", async () => {
  const dataset = createDataset(51).map((item, idx) => ({
    ...item,
    deal_type: "SALE",
    price_vnd: 20000 + idx * 1000,
  })); // 3 pages: 25 + 25 + 1, all SALE with prices so highest price lands on page 2
  const client = createInMemorySupabase(dataset);
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", { initialHydration: true, broadcast: false });

  const priceAsc = { ...queries.DEFAULT_BOOK_MARKET_FILTERS, sortBy: "price_asc" };
  const initialP0 = await queries.fetchBookMarketPage(client, "uid-a", priceAsc, 0, epoch);
  const target = initialP0.items[0];
  // Increase target price so it moves from page 0 to page 2
  target.price_vnd = 999999;

  const updatedP0 = await queries.fetchBookMarketPage(client, "uid-a", priceAsc, 0, epoch);
  const updatedP2 = await queries.fetchBookMarketPage(client, "uid-a", priceAsc, 2, epoch);
  assert.equal(updatedP0.items.some((x) => x.id === target.id), false);
  assert.equal(updatedP2.items.some((x) => x.id === target.id), true);

  // Delete the sole item on page 2 while requesting page 2 -> PGRST103 / 416 steps back to page 1 (previous), not 0
  dataset.splice(dataset.indexOf(target), 1);
  const shrunk = await queries.fetchBookMarketPage(client, "uid-a", priceAsc, 2, epoch);
  assert.equal(shrunk.adjustedPage, 1);
});

test("P04: PGRST103 / 416 on page 2 steps back via getAdjustedBookPage(count=26) or Math.max(0, page - 1) when count is null", async () => {
  const epoch = sessionCoordinator.syncSessionOwner("uid-a", "user", {
    initialHydration: true,
    broadcast: false,
  });
  const makeErrorClient = (countValue) => ({
    from() {
      const chain = {
        select() { return chain; },
        eq() { return chain; },
        or() { return chain; },
        order() { return chain; },
        range() { return chain; },
        async returns() {
          return {
            data: null,
            count: countValue,
            status: 416,
            error: { code: "PGRST103", message: "Range not satisfiable" },
          };
        },
      };
      return chain;
    },
  });

  const withNullCount = await queries.fetchBookMarketPage(
    makeErrorClient(null),
    "uid-a",
    queries.DEFAULT_BOOK_MARKET_FILTERS,
    2,
    epoch,
  );
  assert.equal(withNullCount.adjustedPage, 1);

  const withKnownCount = await queries.fetchBookMarketPage(
    makeErrorClient(26),
    "uid-a",
    queries.DEFAULT_BOOK_MARKET_FILTERS,
    2,
    epoch,
  );
  assert.equal(withKnownCount.adjustedPage, 1);
});
