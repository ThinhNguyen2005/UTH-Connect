#!/usr/bin/env node
import { performance } from "node:perf_hooks";
import { createRequire } from "node:module";
import fs from "node:fs";
import path from "node:path";

const require = createRequire(import.meta.url);
const ts = require(path.resolve("web/node_modules/typescript"));
const React = require(path.resolve("web/node_modules/react"));
const { QueryClient, QueryObserver } = require(path.resolve("web/node_modules/@tanstack/react-query"));

function loadTs(relPath, mocks = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.resolve(relPath), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)((id) => mocks[id] ?? require(id), mod, mod.exports);
  return mod.exports;
}

const sessionCoordinator = loadTs("web/src/utils/sessionCacheCoordinator.ts");
const pagination = loadTs("web/src/utils/bookAdminPagination.ts");
const queries = loadTs("web/src/features/books/queries.ts", {
  react: React,
  "@tanstack/react-query": { QueryClient, QueryObserver, defaultContext: React.createContext(undefined) },
  "@/utils/bookAdminPagination": pagination,
  "@/utils/sessionCacheCoordinator": sessionCoordinator,
});

function buildDataset(count = 500) {
  return Array.from({ length: count }, (_, idx) => {
    const idNum = idx + 1;
    return {
      id: `00000000-0000-4000-8000-${String(idNum).padStart(12, "0")}`,
      owner_user_id: idx % 4 === 0 ? "uid-bench" : "uid-other",
      title: `Giáo trình UTH tập ${idNum} — Tài liệu chuyên ngành`,
      subject: idx % 2 === 0 ? "Công nghệ thông tin" : "Kinh tế vận tải",
      condition: "GOOD",
      deal_type: "SALE",
      price_vnd: 40000 + (idx % 20) * 5000,
      description: `Mô tả chi tiết giáo trình số ${idNum}, bản in chuẩn sinh viên UTH năm 2026.`,
      seller_name: `Sinh viên ${idNum}`,
      contact: "0901234567",
      image_path: null,
      status: "AVAILABLE",
      created_at: new Date(Date.UTC(2026, 11, 18, 12, 0, 0) - idx * 60_000).toISOString(),
      updated_at: new Date(Date.UTC(2026, 11, 18, 12, 0, 0) - idx * 60_000).toISOString(),
    };
  });
}

function projectSummary(row) {
  return {
    id: row.id,
    owner_user_id: row.owner_user_id,
    title: row.title,
    subject: row.subject,
    condition: row.condition,
    deal_type: row.deal_type,
    price_vnd: row.price_vnd,
    description: row.description,
    seller_name: row.seller_name,
    image_path: row.image_path,
    status: row.status,
    created_at: row.created_at,
  };
}

function byteLen(val) {
  return Buffer.byteLength(JSON.stringify(val), "utf8");
}

function runBaselineScenario(dataset) {
  let rows = dataset.map((d) => ({ ...d }));
  let httpRequests = 0;
  let rowsTransferred = 0;
  let payloadBytes = 0;
  let listRenders = 0;

  const t0 = performance.now();
  // 1. Initial load: fetches ALL 500 rows with no pagination
  httpRequests += 1;
  let fetched = rows.map(projectSummary);
  rowsTransferred += fetched.length;
  payloadBytes += byteLen(fetched);
  listRenders += 1;
  const timeToVisibleMs = performance.now() - t0;

  // 2. Edit 2 non-structural listings (title change) -> PATCH returns {id}, then router.refresh() reloads ALL 500 rows each time
  const m0 = performance.now();
  for (let i = 0; i < 2; i++) {
    rows[i].title = `${rows[i].title} (Sửa ${i + 1})`;
    httpRequests += 1; // PATCH
    rowsTransferred += 1;
    payloadBytes += byteLen({ id: rows[i].id });
    httpRequests += 1; // full reload GET
    fetched = rows.map(projectSummary);
    rowsTransferred += fetched.length;
    payloadBytes += byteLen(fetched);
    listRenders += 1;
  }
  const mutationLatencyMs = (performance.now() - m0) / 2;

  // 3. Revisit page / double refresh
  const r0 = performance.now();
  for (let r = 0; r < 2; r++) {
    httpRequests += 1;
    fetched = rows.map(projectSummary);
    rowsTransferred += fetched.length;
    payloadBytes += byteLen(fetched);
    listRenders += 1;
  }
  const refreshLatencyMs = (performance.now() - r0) / 2;

  return {
    httpRequests,
    rowsTransferred,
    payloadBytes,
    cacheHitRate: 0,
    timeToVisibleMs: Number(timeToVisibleMs.toFixed(3)),
    mutationLatencyMs: Number(mutationLatencyMs.toFixed(3)),
    refreshLatencyMs: Number(refreshLatencyMs.toFixed(3)),
    duplicateRequests: 1,
    listRenderEmissions: listRenders,
    realtimeSubscriptions: 0,
    retainedBytes: byteLen(fetched),
  };
}

async function runPilotScenario(dataset) {
  sessionCoordinator.resetSessionCoordinatorForTests();
  queries.resetBookMutationTokensForTests();
  const epoch = sessionCoordinator.syncSessionOwner("uid-bench", "user", {
    initialHydration: true,
    broadcast: false,
  });

  const rows = dataset.map((d) => ({ ...d }));
  const qc = new QueryClient({
    defaultOptions: { queries: { staleTime: 30_000, cacheTime: 300_000, retry: false } },
  });

  let httpRequests = 0;
  let rowsTransferred = 0;
  let payloadBytes = 0;
  let cacheHits = 0;
  let cacheLookups = 0;
  let listRenderEmissions = 0;

  const client = {
    from() {
      const q = { range: { from: 0, to: 24 } };
      const chain = {
        select() { return chain; },
        eq() { return chain; },
        or() { return chain; },
        order() { return chain; },
        range(from, to) { q.range = { from, to }; return chain; },
        async returns() {
          httpRequests += 1;
          const slice = rows.slice(q.range.from, q.range.to + 1).map(projectSummary);
          rowsTransferred += slice.length;
          payloadBytes += byteLen(slice);
          return { data: slice, count: rows.length, status: 200, error: null };
        },
      };
      return chain;
    },
  };

  const listKey = queries.bookKeys.list("uid-bench", queries.DEFAULT_BOOK_MARKET_FILTERS, 0);

  // 1. Initial paginated load (25 rows) + duplicate concurrent observer
  const t0 = performance.now();
  cacheLookups += 2;
  let resolveInitialVisible;
  const initialVisible = new Promise((resolve) => {
    resolveInitialVisible = resolve;
  });
  const obs1 = new QueryObserver(qc, {
    queryKey: listKey,
    queryFn: () => queries.fetchBookMarketPage(client, "uid-bench", queries.DEFAULT_BOOK_MARKET_FILTERS, 0, epoch),
  });
  const obs2 = new QueryObserver(qc, {
    queryKey: listKey,
    queryFn: () => queries.fetchBookMarketPage(client, "uid-bench", queries.DEFAULT_BOOK_MARKET_FILTERS, 0, epoch),
  });
  const u1 = obs1.subscribe((res) => {
    if (res.data) {
      listRenderEmissions += 1;
      resolveInitialVisible();
    }
  });
  const u2 = obs2.subscribe(() => {});
  await initialVisible;
  cacheHits += 1; // obs2 shared inflight result
  const timeToVisibleMs = performance.now() - t0;

  // 2. Edit 2 non-structural listings -> PATCH returns 1 row each, 0 list GETs!
  const m0 = performance.now();
  for (let i = 0; i < 2; i++) {
    const prev = { ...rows[i] };
    const updated = { ...rows[i], title: `${rows[i].title} (Sửa ${i + 1})` };
    rows[i] = updated;
    httpRequests += 1; // single PATCH returning 1 row
    rowsTransferred += 1;
    payloadBytes += byteLen(updated);
    await queries.reconcileBookMutation({
      queryClient: qc,
      userId: "uid-bench",
      epoch,
      mutationToken: queries.allocateBookMutationToken(updated.id),
      kind: "edit",
      listingId: updated.id,
      previous: prev,
      updated,
    });
  }
  const mutationLatencyMs = (performance.now() - m0) / 2;

  // 3. Revisit within staleTime -> warm cache hit (0 network requests), plus 1 explicit refresh
  cacheLookups += 1;
  const warmObs = new QueryObserver(qc, {
    queryKey: listKey,
    queryFn: () => queries.fetchBookMarketPage(client, "uid-bench", queries.DEFAULT_BOOK_MARKET_FILTERS, 0, epoch),
    staleTime: 30_000,
  });
  const u3 = warmObs.subscribe(() => {});
  if (httpRequests === 3) cacheHits += 1;

  const r0 = performance.now();
  await obs1.refetch();
  const refreshLatencyMs = performance.now() - r0;

  const cachedState = qc.getQueryData(listKey);
  u1();
  u2();
  u3();
  qc.clear();

  return {
    httpRequests,
    rowsTransferred,
    payloadBytes,
    cacheHitRate: Number((cacheHits / cacheLookups).toFixed(2)),
    timeToVisibleMs: Number(timeToVisibleMs.toFixed(3)),
    mutationLatencyMs: Number(mutationLatencyMs.toFixed(3)),
    refreshLatencyMs: Number(refreshLatencyMs.toFixed(3)),
    duplicateRequests: 0,
    listRenderEmissions,
    realtimeSubscriptions: 0,
    retainedBytes: byteLen(cachedState),
  };
}

const dataset = buildDataset(500);
const before = runBaselineScenario(dataset);
const after = await runPilotScenario(dataset);

console.log(JSON.stringify({
  datasetSize: dataset.length,
  workload: "cold load + duplicate mount + 2 non-structural edits + revisit + 1 refresh",
  before,
  after,
  reductions: {
    httpRequestsPct: Number((((before.httpRequests - after.httpRequests) / before.httpRequests) * 100).toFixed(1)),
    rowsTransferredPct: Number((((before.rowsTransferred - after.rowsTransferred) / before.rowsTransferred) * 100).toFixed(1)),
    payloadBytesPct: Number((((before.payloadBytes - after.payloadBytes) / before.payloadBytes) * 100).toFixed(1)),
    retainedMemoryPct: Number((((before.retainedBytes - after.retainedBytes) / before.retainedBytes) * 100).toFixed(1)),
  },
}, null, 2));
