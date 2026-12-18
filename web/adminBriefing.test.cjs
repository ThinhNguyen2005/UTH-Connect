const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function loadTs(relativePath, mocks = {}) {
  const src = fs.readFileSync(path.join(__dirname, relativePath), "utf8");
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2022,
      jsx: ts.JsxEmit.React,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  function mockRequire(id) {
    if (Object.hasOwn(mocks, id)) return mocks[id];
    return require(id);
  }
  new Function("require", "module", "exports", code)(mockRequire, mod, mod.exports);
  return mod.exports;
}

const ADMIN_USER_ID = "d11a7f7e-62f5-48d4-a6e5-b8bc3f8dc950";

function createBriefingBundle() {
  const configMod = loadTs("src/features/moderation-triage/config.ts");
  const modelMod = loadTs("src/features/admin-briefing/model.ts");
  const opsRangeMod = loadTs("src/utils/operationsDateRange.ts");
  const opsCoreMod = loadTs("src/utils/operationsDashboardCore.ts");
  const sysConfigMod = loadTs("src/features/system-monitoring/config.ts");

  const serviceMod = loadTs("src/features/admin-briefing/service.ts", {
    "@google/genai": { GoogleGenAI: class {} },
    "@/features/moderation-triage/config": configMod,
    "@/features/system-monitoring/config": sysConfigMod,
    "@/features/system-monitoring/service": {
      async getMonitoringReport(days) {
        return {
          days,
          analytics: { state: "ready", fetchedAt: null, metrics: [], groups: [] },
          stability: { state: "unavailable", fetchedAt: null, metrics: [], groups: [] },
          performance: { state: "unavailable", fetchedAt: null, metrics: [], groups: [] },
          firebaseConsoleUrl: null,
        };
      },
    },
    "@/utils/operationsDashboardCore": opsCoreMod,
    "./model": modelMod,
  });

  return { configMod, modelMod, opsRangeMod, sysConfigMod, serviceMod };
}

function briefingRouteHarness({
  auth = { status: "authenticated", user: { id: ADMIN_USER_ID } },
  role = "admin",
  allowedIds = ADMIN_USER_ID,
  apiKey = "test-gemini-api-key-1234567890",
  body = { scope: "reports" },
  rawJsonError = false,
  generateError = null,
} = {}) {
  let profileReads = 0;
  let briefingCalls = 0;
  process.env.OBSERVABILITY_ADMIN_IDS = allowedIds;

  const { configMod, modelMod, opsRangeMod, sysConfigMod, serviceMod } = createBriefingBundle();
  const route = loadTs("src/app/api/admin/assistant/briefing/route.ts", {
    "next/server": {
      NextResponse: {
        json(resBody, init = {}) {
          return { body: resBody, status: init.status ?? 200, headers: init.headers ?? {} };
        },
      },
    },
    "@/features/admin-briefing/model": modelMod,
    "@/features/admin-briefing/service": {
      async collectOperationsBriefingData() {
        return { scope: "operations", metrics: {} };
      },
      async collectMonitoringBriefingData(days) {
        return { scope: "monitoring", days };
      },
      async collectReportsBriefingData() {
        return { scope: "reports", counts: { totalEvents: 5 } };
      },
      async generateAdminBriefing(params) {
        briefingCalls += 1;
        if (generateError) throw generateError;
        return modelMod.parseAdminBriefingJson(
          JSON.stringify({
            headline: "Tổng hợp nhanh tình hình quản trị",
            summary: "Hệ thống đang ổn định với một vài đầu việc chờ xử lý.",
            highlights: ["Có 5 sự kiện đang theo dõi."],
            next_actions: [
              {
                priority: "high",
                title: "Duyệt tin trọ chờ duyệt",
                reason: "Có tin trọ đang chờ kiểm tra.",
                target_key: "moderation_pending",
              },
            ],
          }),
          {
            scope: params.scope,
            model: params.config.summaryModel,
            inputTokens: 120,
            outputTokens: 60,
          },
        );
      },
    },
    "@/features/moderation-triage/config": {
      readModerationTriageConfig() {
        return {
          apiKey,
          model: "gemini-decision-2",
          summaryModel: "gemini-3.5-flash-lite",
          supabaseUrl: "https://uthdemo.supabase.co",
        };
      },
    },
    "@/features/moderation-triage/service": {
      classifyGeminiError(err) {
        return err && typeof err === "object" && err.status === 429
          ? "AI_RATE_LIMITED"
          : "AI_UNAVAILABLE";
      },
    },
    "@/features/system-monitoring/config": sysConfigMod,
    "@/utils/operationsDateRange": opsRangeMod,
    "@/utils/supabase-server": {
      async getServerAuthContext() {
        return {
          ...auth,
          client: {
            from(table) {
              assert.equal(table, "profiles");
              return {
                select(columns) {
                  assert.equal(columns, "role");
                  return {
                    eq(column, value) {
                      assert.equal(column, "id");
                      assert.equal(value, auth.user.id);
                      return {
                        async maybeSingle() {
                          profileReads += 1;
                          return { data: { role }, error: null };
                        },
                      };
                    },
                  };
                },
              };
            },
          },
        };
      },
    },
  });

  return {
    async post(overrideBody = body) {
      const req = {
        headers: new Headers(),
        async json() {
          if (rawJsonError) throw new SyntaxError("Bad JSON");
          return overrideBody;
        },
      };
      const res = await route.POST(req);
      return { res, profileReads, briefingCalls };
    },
  };
}

test("briefing route denies guests (401), non-admins (403), and non-technical admins for monitoring (403)", async () => {
  const guest = await briefingRouteHarness({ auth: { status: "guest", user: null } }).post();
  assert.equal(guest.res.status, 401);
  assert.equal(guest.profileReads, 0);
  assert.equal(guest.briefingCalls, 0);

  const student = await briefingRouteHarness({ role: "student" }).post();
  assert.equal(student.res.status, 403);
  assert.equal(student.briefingCalls, 0);

  const nonTechAdmin = await briefingRouteHarness({
    role: "admin",
    allowedIds: "",
    body: { scope: "monitoring", days: 7 },
  }).post();
  assert.equal(nonTechAdmin.res.status, 403);
  assert.equal(nonTechAdmin.briefingCalls, 0);
});

test("briefing route validates scope, monitoring days, operations range, and missing API key", async () => {
  const badScope = await briefingRouteHarness({ body: { scope: "unknown" } }).post();
  assert.equal(badScope.res.status, 400);
  assert.equal(badScope.res.body.error, "INVALID_BRIEFING_SCOPE");

  const badDays = await briefingRouteHarness({ body: { scope: "monitoring", days: 365 } }).post();
  assert.equal(badDays.res.status, 400);
  assert.equal(badDays.res.body.error, "INVALID_RANGE");

  const badRange = await briefingRouteHarness({
    body: { scope: "operations", range: { from: "2026-12-20", to: "2026-12-01" } },
  }).post();
  assert.equal(badRange.res.status, 400);

  const missingKey = await briefingRouteHarness({ apiKey: null }).post();
  assert.equal(missingKey.res.status, 503);
  assert.equal(missingKey.res.body.error, "AI_NOT_CONFIGURED");
});

test("briefing route returns 200 with private no-store headers and maps 429 cleanly", async () => {
  const ok = await briefingRouteHarness({ body: { scope: "monitoring", days: 7 } }).post();
  assert.equal(ok.res.status, 200);
  assert.equal(ok.res.body.scope, "monitoring");
  assert.equal(ok.res.body.model, "gemini-3.5-flash-lite");
  assert.equal(ok.res.headers["Cache-Control"], "private, no-store, max-age=0");
  assert.equal(ok.res.headers["X-Content-Type-Options"], "nosniff");

  const rateLimited = await briefingRouteHarness({
    generateError: Object.assign(new Error("429 key=secret"), { status: 429 }),
  }).post();
  assert.equal(rateLimited.res.status, 429);
  assert.deepEqual(rateLimited.res.body, { error: "AI_RATE_LIMITED" });
});

test("parseAdminBriefingJson drops unknown target_key URLs and sorts priorities", () => {
  const { modelMod } = createBriefingBundle();
  const parsed = modelMod.parseAdminBriefingJson(
    JSON.stringify({
      headline: "Cần xử lý tồn đọng xác thực",
      summary: "Có 12 yêu cầu xác thực MSSV và 4 sự cố đang mở.",
      highlights: ["12 hồ sơ MSSV chờ duyệt", "4 sự cố chưa đóng"],
      next_actions: [
        {
          priority: "low",
          title: "Kiểm tra báo cáo",
          reason: "Xuất dữ liệu tuần.",
          target_key: "reports",
        },
        {
          priority: "high",
          title: "Hack link",
          reason: "Không hợp lệ.",
          target_key: "https://evil.example/steal",
        },
        {
          priority: "high",
          title: "Duyệt MSSV",
          reason: "12 sinh viên đang chờ xác minh.",
          target_key: "users_pending",
        },
      ],
    }),
    { scope: "operations", model: "gemini-3.5-flash-lite", inputTokens: 80, outputTokens: 50 },
  );

  assert.equal(parsed.nextActions.length, 2);
  assert.equal(parsed.nextActions[0].targetKey, "users_pending");
  assert.equal(parsed.nextActions[0].href, "/admin/users?verification=PENDING");
  assert.equal(parsed.nextActions[1].targetKey, "reports");
});

test("generateAdminBriefing caches 5 minutes with store:false and collectReportsBriefingData queries aggregates only", async () => {
  const { serviceMod } = createBriefingBundle();
  serviceMod.clearAdminBriefingCache();

  const tablesQueried = [];
  const fakeClient = {
    from(table) {
      tablesQueried.push(table);
      const chain = {
        eq() { return chain; },
        gt() { return chain; },
        in() { return chain; },
        then(resolve) {
          return Promise.resolve({ count: 3, data: null, error: null }).then(resolve);
        },
      };
      return {
        select(cols, opts) {
          assert.equal(cols, "id");
          assert.deepEqual(opts, { count: "exact", head: true });
          return chain;
        },
      };
    },
  };

  const reportContext = await serviceMod.collectReportsBriefingData(fakeClient);
  assert.equal(reportContext.counts.totalBooks, 3);
  assert.ok(tablesQueried.includes("book_listings"));
  assert.ok(tablesQueried.includes("incident_reports"));

  let runnerCalls = 0;
  const config = {
    apiKey: "test-gemini-api-key-1234567890",
    model: "gemini-decision-2",
    summaryModel: "gemini-3.5-flash-lite",
    supabaseUrl: null,
  };
  const nowTime = new Date("2026-12-18T04:00:00Z");
  const runner = async (req) => {
    runnerCalls += 1;
    assert.equal(req.model, "gemini-3.5-flash-lite");
    assert.equal(req.store, false);
    return {
      output_text: JSON.stringify({
        headline: "Báo cáo tổng quan sẵn sàng",
        summary: "Các bảng dữ liệu chính đều có bản ghi hợp lệ.",
        highlights: ["3 sách giáo trình", "3 sự cố đang mở"],
        next_actions: [
          {
            priority: "high",
            title: "Kiểm tra sự cố",
            reason: "Còn 3 sự cố đang mở.",
            target_key: "incidents_open",
          },
        ],
      }),
      usage: { total_input_tokens: 90, total_output_tokens: 45 },
    };
  };

  const first = await serviceMod.generateAdminBriefing({
    scope: "reports",
    cacheKey: "default",
    contextData: reportContext,
    config,
    briefingRunner: runner,
    now: () => nowTime,
  });
  assert.equal(first.cached, false);
  assert.equal(runnerCalls, 1);

  const second = await serviceMod.generateAdminBriefing({
    scope: "reports",
    cacheKey: "default",
    contextData: reportContext,
    config,
    briefingRunner: runner,
    now: () => new Date("2026-12-18T04:02:00Z"),
  });
  assert.equal(second.cached, true);
  assert.equal(runnerCalls, 1);

  const forced = await serviceMod.generateAdminBriefing({
    scope: "reports",
    cacheKey: "default",
    contextData: reportContext,
    config,
    force: true,
    briefingRunner: runner,
    now: () => new Date("2026-12-18T04:02:30Z"),
  });
  assert.equal(forced.cached, false);
  assert.equal(runnerCalls, 2);
});

test("AdminBriefingCard renders idle prompt and ready briefing with validated navigation links", () => {
  const modelMod = loadTs("src/features/admin-briefing/model.ts");
  const coordinatorMod = loadTs("src/utils/sessionCacheCoordinator.ts");
  coordinatorMod.resetSessionCoordinatorForTests();
  coordinatorMod.syncSessionOwner("admin-a", "admin", { initialHydration: true, broadcast: false });

  const clientCacheMod = loadTs("src/features/admin-briefing/clientCache.ts", {
    "./model": modelMod,
    "@/utils/sessionCacheCoordinator": coordinatorMod,
  });

  function renderCard(state) {
    const mockReact = {
      ...React,
      useState: () => [state, () => {}],
      useRef: (val) => ({ current: val }),
      useEffect: () => {},
    };
    const { AdminBriefingCard } = loadTs(
      "src/features/admin-briefing/components/AdminBriefingCard.tsx",
      {
        react: mockReact,
        "next/link": ({ href, children, ...props }) => React.createElement("a", { href, ...props }, children),
        "@/utils/browserSession": { useBrowserSessionUserId: () => "admin-a" },
        "@/utils/sessionCacheCoordinator": coordinatorMod,
        "../model": modelMod,
        "../clientCache": clientCacheMod,
      },
    );
    return renderToStaticMarkup(
      React.createElement(AdminBriefingCard, { scope: "operations" }),
    );
  }

  const idleHtml = renderCard({ status: "idle", data: null, errorMessage: null });
  assert.match(idleHtml, /Trợ lý tóm tắt &amp; điều hướng \(Gemini 3\.5 Flash-Lite\)/);
  assert.match(idleHtml, /Tóm tắt &amp; gợi ý việc cần làm/);

  const readyData = modelMod.parseAdminBriefingJson(
    JSON.stringify({
      headline: "Ưu tiên duyệt xác thực và sự cố",
      summary: "Hiện có 8 hồ sơ MSSV chờ duyệt và 2 sự cố mở.",
      highlights: ["8 hồ sơ MSSV chờ duyệt"],
      next_actions: [
        {
          priority: "high",
          title: "Xử lý hàng đợi MSSV",
          reason: "Có 8 yêu cầu đang chờ duyệt.",
          target_key: "users_pending",
        },
      ],
    }),
    { scope: "operations", model: "gemini-3.5-flash-lite", inputTokens: 100, outputTokens: 50 },
  );

  const readyHtml = renderCard({ status: "ready", data: readyData, errorMessage: null });
  assert.match(readyHtml, /Ưu tiên duyệt xác thực và sự cố/);
  assert.match(readyHtml, /Việc Admin nên làm tiếp theo/);
  assert.match(readyHtml, /href="\/admin\/users\?verification=PENDING"/);
  assert.match(readyHtml, /Duyệt xác thực MSSV/);
});

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem(key) {
      return store.has(key) ? store.get(key) : null;
    },
    setItem(key, value) {
      store.set(key, String(value));
    },
    removeItem(key) {
      store.delete(key);
    },
  };
}

test("clientBriefingCache isolates by session epoch in memory, scrubs legacy localStorage, and detects stale data", () => {
  const modelMod = loadTs("src/features/admin-briefing/model.ts");
  const coordinatorMod = loadTs("src/utils/sessionCacheCoordinator.ts");
  const originalWindow = global.window;
  const storage = createMemoryStorage();
  global.window = { localStorage: storage };

  try {
    coordinatorMod.resetSessionCoordinatorForTests();
    coordinatorMod.syncSessionOwner("admin-a", "admin", { initialHydration: true, broadcast: false });

    const clientCache = loadTs("src/features/admin-briefing/clientCache.ts", {
      "./model": modelMod,
      "@/utils/sessionCacheCoordinator": coordinatorMod,
    });
    const sample = modelMod.parseAdminBriefingJson(
      JSON.stringify({
        headline: "Ưu tiên xử lý hàng đợi",
        summary: "Có 3 hồ sơ MSSV chờ duyệt và 1 tin trọ bị báo cáo.",
        highlights: ["3 hồ sơ MSSV chờ duyệt"],
        next_actions: [
          {
            priority: "high",
            title: "Duyệt MSSV",
            reason: "Đang có 3 hồ sơ chờ.",
            target_key: "users_pending",
          },
        ],
      }),
      { scope: "operations", model: "gemini-3.5-flash-lite", inputTokens: 80, outputTokens: 40 },
    );

    const contextKey = "operations::2026-11-18:2026-12-18";
    const t0 = 1_000_000;
    const epochA = coordinatorMod.getSessionEpoch();
    storage.setItem(clientCache.ADMIN_BRIEFING_STORAGE_KEY, JSON.stringify({ legacy: true }));

    assert.equal(
      clientCache.writeClientBriefingCache(contextKey, sample, {
        nowMs: t0,
        epoch: epochA,
        inputSignature: "sig-v1",
      }),
      true,
    );

    // Privileged admin briefing must NEVER be written to localStorage and legacy key is scrubbed.
    assert.equal(storage.getItem(clientCache.ADMIN_BRIEFING_STORAGE_KEY), null);

    const restored = clientCache.readClientBriefingCache(contextKey, "operations", {
      nowMs: t0 + 10_000,
      inputSignature: "sig-v1",
    });
    assert.ok(restored);
    assert.equal(restored.cached, true);
    assert.equal(Boolean(restored.stale), false);
    assert.equal(restored.nextActions[0].href, "/admin/users?verification=PENDING");

    // Underlying dataset signature change marks briefing stale rather than silently serving fresh state.
    const staleEntry = clientCache.readClientBriefingCache(contextKey, "operations", {
      nowMs: t0 + 10_000,
      inputSignature: "sig-v2",
    });
    assert.ok(staleEntry);
    assert.equal(staleEntry.stale, true);

    // Scope mismatch or expiry returns null.
    assert.equal(clientCache.readClientBriefingCache(contextKey, "reports", t0 + 10_000), null);
    assert.equal(
      clientCache.readClientBriefingCache(
        contextKey,
        "operations",
        t0 + clientCache.CLIENT_BRIEFING_TTL_MS + 1,
      ),
      null,
    );

    // Switching from Account A to Account B clears memory cache and rejects late Account A writes.
    coordinatorMod.writeClientBriefingCache_check = null;
    clientCache.writeClientBriefingCache(contextKey, sample, { nowMs: t0, epoch: epochA });
    coordinatorMod.syncSessionOwner("admin-b", "admin", { broadcast: false });
    assert.equal(clientCache.readClientBriefingCache(contextKey, "operations", t0 + 1000), null);
    assert.equal(
      clientCache.writeClientBriefingCache(contextKey, sample, { nowMs: t0 + 1000, epoch: epochA }),
      false,
    );
    assert.equal(clientCache.readClientBriefingCache(contextKey, "operations", t0 + 2000), null);
  } finally {
    coordinatorMod.resetSessionCoordinatorForTests();
    global.window = originalWindow;
  }
});

test("generateAdminBriefing busts server cache when actor or contextData changes", async () => {
  const { serviceMod } = createBriefingBundle();
  serviceMod.clearAdminBriefingCache();

  let runnerCalls = 0;
  const config = {
    apiKey: "test-gemini-api-key-1234567890",
    model: "gemini-decision-2",
    summaryModel: "gemini-3.5-flash-lite",
    supabaseUrl: null,
  };
  const nowTime = new Date("2026-12-18T04:00:00Z");
  const runner = async () => {
    runnerCalls += 1;
    return {
      output_text: JSON.stringify({
        headline: `Tóm tắt #${runnerCalls}`,
        summary: "Số liệu hợp lệ.",
        highlights: ["Điểm chính"],
        next_actions: [],
      }),
      usage: { total_input_tokens: 50, total_output_tokens: 20 },
    };
  };

  await serviceMod.generateAdminBriefing({
    scope: "reports",
    cacheKey: "default",
    contextData: { counts: { totalBooks: 10 } },
    actorId: "admin-a",
    actorScope: "admin",
    config,
    briefingRunner: runner,
    now: () => nowTime,
  });
  await serviceMod.generateAdminBriefing({
    scope: "reports",
    cacheKey: "default",
    contextData: { counts: { totalBooks: 11 } },
    actorId: "admin-a",
    actorScope: "admin",
    config,
    briefingRunner: runner,
    now: () => new Date("2026-12-18T04:01:00Z"),
  });
  await serviceMod.generateAdminBriefing({
    scope: "reports",
    cacheKey: "default",
    contextData: { counts: { totalBooks: 11 } },
    actorId: "admin-b",
    actorScope: "admin",
    config,
    briefingRunner: runner,
    now: () => new Date("2026-12-18T04:01:30Z"),
  });
  assert.equal(runnerCalls, 3);
});

test("AdminBriefingCard restores cached analysis immediately on remount without duplicate fetch", async () => {
  const modelMod = loadTs("src/features/admin-briefing/model.ts");
  const originalWindow = global.window;
  const originalFetch = global.fetch;
  const storage = createMemoryStorage();
  global.window = { localStorage: storage };

  const hooks = [];
  let hookIndex = 0;
  let pendingEffects = [];
  let currentComponent = null;
  let currentProps = null;
  let lastElement = null;
  let renderScheduled = false;

  function depsChanged(prev, next) {
    if (!prev || !next || prev.length !== next.length) return true;
    for (let i = 0; i < prev.length; i += 1) {
      if (!Object.is(prev[i], next[i])) return true;
    }
    return false;
  }

  function renderNow() {
    renderScheduled = false;
    if (!currentComponent) return;
    hookIndex = 0;
    pendingEffects = [];
    lastElement = currentComponent(currentProps);
    const effects = pendingEffects;
    pendingEffects = [];
    for (const entry of effects) {
      if (typeof entry.cleanup === "function") entry.cleanup();
      entry.cleanup = entry.effect();
    }
  }

  const mockReact = {
    ...React,
    useState(init) {
      const idx = hookIndex++;
      if (!(idx in hooks)) {
        hooks[idx] = { kind: "state", value: typeof init === "function" ? init() : init };
      }
      const slot = hooks[idx];
      const setter = (next) => {
        const val = typeof next === "function" ? next(slot.value) : next;
        if (!Object.is(slot.value, val)) {
          slot.value = val;
          if (!renderScheduled && currentComponent) {
            renderScheduled = true;
            Promise.resolve().then(renderNow);
          }
        }
      };
      return [slot.value, setter];
    },
    useRef(init) {
      const idx = hookIndex++;
      if (!(idx in hooks)) hooks[idx] = { kind: "ref", box: { current: init } };
      return hooks[idx].box;
    },
    useEffect(effect, deps) {
      const idx = hookIndex++;
      const existing = hooks[idx];
      if (!existing) {
        const entry = { kind: "effect", deps, effect, cleanup: undefined };
        hooks[idx] = entry;
        pendingEffects.push(entry);
      } else if (depsChanged(existing.deps, deps)) {
        existing.deps = deps;
        existing.effect = effect;
        pendingEffects.push(existing);
      }
    },
  };

  function findButton(node) {
    if (!node || typeof node !== "object") return null;
    if (node.type === "button") return node;
    const children = node.props?.children;
    if (Array.isArray(children)) {
      for (const child of children) {
        const found = findButton(child);
        if (found) return found;
      }
    } else if (children) {
      return findButton(children);
    }
    return null;
  }

  const fetchPayloads = [];
  global.fetch = async (_url, init) => {
    const body = JSON.parse(String(init?.body || "{}"));
    fetchPayloads.push(body);
    const result = modelMod.parseAdminBriefingJson(
      JSON.stringify({
        headline: body.force ? "Bản cập nhật mới nhất" : "Tóm tắt lần đầu",
        summary: "Số liệu ổn định.",
        highlights: ["Không có sự cố mới"],
        next_actions: [],
      }),
      { scope: "reports", model: "gemini-3.5-flash-lite", inputTokens: 70, outputTokens: 30 },
    );
    return new Response(JSON.stringify(result), {
      status: 200,
      headers: { "Content-Type": "application/json" },
    });
  };

  const coordinatorMod = loadTs("src/utils/sessionCacheCoordinator.ts");
  coordinatorMod.resetSessionCoordinatorForTests();
  coordinatorMod.syncSessionOwner("admin-a", "admin", { initialHydration: true, broadcast: false });

  const clientCacheMod = loadTs("src/features/admin-briefing/clientCache.ts", {
    "./model": modelMod,
    "@/utils/sessionCacheCoordinator": coordinatorMod,
  });
  const { AdminBriefingCard } = loadTs(
    "src/features/admin-briefing/components/AdminBriefingCard.tsx",
    {
      react: mockReact,
      "next/link": ({ href, children, ...props }) => React.createElement("a", { href, ...props }, children),
      "@/utils/browserSession": { useBrowserSessionUserId: () => coordinatorMod.getSessionEpoch().userId },
      "@/utils/sessionCacheCoordinator": coordinatorMod,
      "../model": modelMod,
      "../clientCache": clientCacheMod,
    },
  );

  function unmountCard() {
    for (const entry of hooks) {
      if (entry && entry.kind === "effect" && typeof entry.cleanup === "function") {
        entry.cleanup();
      }
    }
    hooks.length = 0;
    hookIndex = 0;
    pendingEffects = [];
    currentComponent = null;
    lastElement = null;
  }

  async function flush() {
    for (let i = 0; i < 10; i += 1) {
      await new Promise((r) => setTimeout(r, 0));
    }
  }

  try {
    currentComponent = AdminBriefingCard;
    currentProps = { scope: "reports" };
    renderNow();
    await flush();

    // First mount shows idle button and triggers it to generate + cache analysis.
    assert.match(renderToStaticMarkup(lastElement), /Tóm tắt &amp; gợi ý việc cần làm/);
    findButton(lastElement).props.onClick();
    await flush();

    assert.equal(fetchPayloads.length, 1);
    assert.equal(fetchPayloads[0].force, false);
    assert.match(renderToStaticMarkup(lastElement), /Tóm tắt lần đầu/);

    // Navigating away from /admin/reports and returning clears component state; remount restores from scoped memory cache.
    unmountCard();
    currentComponent = AdminBriefingCard;
    currentProps = { scope: "reports" };
    renderNow();
    await flush();

    const remountHtml = renderToStaticMarkup(lastElement);
    assert.match(remountHtml, /Tóm tắt lần đầu/);
    assert.match(remountHtml, /Đã lưu cache phiên/);
    assert.equal(fetchPayloads.length, 1);

    // Clicking refresh calls API with force: true and updates cache.
    findButton(lastElement).props.onClick();
    await flush();
    assert.equal(fetchPayloads.length, 2);
    assert.equal(fetchPayloads[1].force, true);
    assert.match(renderToStaticMarkup(lastElement), /Bản cập nhật mới nhất/);

    // Permission revocation (HTTP 403) drops previously cached confidential summary immediately.
    global.fetch = async () =>
      new Response(JSON.stringify({ error: "FORBIDDEN" }), {
        status: 403,
        headers: { "Content-Type": "application/json" },
      });
    findButton(lastElement).props.onClick();
    await flush();
    const revokedHtml = renderToStaticMarkup(lastElement);
    assert.doesNotMatch(revokedHtml, /Bản cập nhật mới nhất/);
    assert.match(revokedHtml, /Phiên quản trị không đủ quyền cho mục này/);
  } finally {
    unmountCard();
    coordinatorMod.resetSessionCoordinatorForTests();
    global.fetch = originalFetch;
    global.window = originalWindow;
  }
});
