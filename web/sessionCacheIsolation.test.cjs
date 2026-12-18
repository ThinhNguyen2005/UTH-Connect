const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");
const { QueryClient } = require("@tanstack/react-query");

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
  const localRequire = (id) => {
    if (Object.hasOwn(mocks, id)) return mocks[id];
    return require(id);
  };
  new Function("require", "module", "exports", code)(localRequire, mod, mod.exports);
  return mod.exports;
}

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
    dump() {
      return Object.fromEntries(store.entries());
    },
  };
}

function createHookHarness() {
  const hooks = [];
  let hookIndex = 0;
  let pendingEffects = [];
  let currentComponent = null;
  let currentProps = null;
  let lastResult = null;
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
    lastResult = currentComponent(currentProps);
    const effects = pendingEffects;
    pendingEffects = [];
    for (const entry of effects) {
      if (typeof entry.cleanup === "function") entry.cleanup();
      entry.cleanup = entry.effect();
    }
  }

  const reactMock = {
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
    useMemo(factory, deps) {
      const idx = hookIndex++;
      const existing = hooks[idx];
      if (!existing || depsChanged(existing.deps, deps)) {
        hooks[idx] = { kind: "memo", value: factory(), deps };
      }
      return hooks[idx].value;
    },
    useCallback(fn, deps) {
      return reactMock.useMemo(() => fn, deps);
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

  return {
    reactMock,
    mount(component, props) {
      currentComponent = component;
      currentProps = props;
      renderNow();
    },
    unmount() {
      for (const entry of hooks) {
        if (entry && entry.kind === "effect" && typeof entry.cleanup === "function") {
          entry.cleanup();
        }
      }
      hooks.length = 0;
      hookIndex = 0;
      pendingEffects = [];
      currentComponent = null;
      currentProps = null;
      lastResult = null;
    },
    getResult() {
      return lastResult;
    },
    async flush() {
      for (let i = 0; i < 15; i += 1) {
        await new Promise((r) => setTimeout(r, 0));
      }
    },
  };
}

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

test("Scenario 1 & 2: logout + account switch purge caches and drop late un-aborted responses from Account A", async () => {
  const originalWindow = global.window;
  const originalFetch = global.fetch;
  const storage = createMemoryStorage();
  global.window = { localStorage: storage, addEventListener() {}, removeEventListener() {} };

  const coordinator = loadTs("src/utils/sessionCacheCoordinator.ts");
  const briefingModel = loadTs("src/features/admin-briefing/model.ts");
  const triageModel = loadTs("src/features/moderation-triage/model.ts");
  const clientCache = loadTs("src/features/admin-briefing/clientCache.ts", {
    "./model": briefingModel,
    "@/utils/sessionCacheCoordinator": coordinator,
  });
  const syncMod = loadTs("src/utils/refineSessionSync.ts", {
    "./sessionCacheCoordinator": coordinator,
  });

  const harnessA = createHookHarness();
  const harnessTriage = createHookHarness();
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });

  try {
    coordinator.resetSessionCoordinatorForTests();
    const sync = syncMod.createRefineSessionSync(queryClient, () => {}, () => {});
    sync.change("admin-a");
    coordinator.syncSessionOwner("admin-a", "admin", { broadcast: false });

    const { AdminBriefingCard } = loadTs("src/features/admin-briefing/components/AdminBriefingCard.tsx", {
      react: harnessA.reactMock,
      "next/link": ({ href, children, ...props }) => React.createElement("a", { href, ...props }, children),
      "@/utils/browserSession": { useBrowserSessionUserId: () => coordinator.getSessionEpoch().userId },
      "@/utils/sessionCacheCoordinator": coordinator,
      "../model": briefingModel,
      "../clientCache": clientCache,
    });
    const queueMod = loadTs("src/features/moderation-triage/useModerationTriageQueue.ts", {
      react: harnessTriage.reactMock,
      "@/utils/sessionCacheCoordinator": coordinator,
      "./model": triageModel,
      "./components/ModerationTriagePanel": { mapTriageErrorCode: (c) => String(c) },
    });

    // Controlled deferred responses that deliberately IGNORE AbortSignal to test epoch guard.
    let resolveBriefingA;
    let resolveTriageGetA;
    global.fetch = (url) => {
      if (String(url).includes("/api/admin/assistant/briefing")) {
        return new Promise((resolve) => {
          resolveBriefingA = resolve;
        });
      }
      if (String(url).includes("/api/admin/moderation/triage?ids=")) {
        return new Promise((resolve) => {
          resolveTriageGetA = resolve;
        });
      }
      throw new Error(`Unexpected fetch: ${url}`);
    };

    queryClient.setQueryData(["admin", "users"], [{ id: "confidential-a" }]);

    harnessA.mount(AdminBriefingCard, { scope: "operations" });
    await harnessA.flush();
    findButton(harnessA.getResult()).props.onClick();

    harnessTriage.mount(queueMod.useModerationTriageQueue, {
      visiblePosts: [{ id: "3f2504e0-4f89-41d3-9a0c-0305e82c3301", updated_at: "2026-12-18T00:00:00Z", status: "PENDING" }],
      pendingPosts: [{ id: "3f2504e0-4f89-41d3-9a0c-0305e82c3301", updated_at: "2026-12-18T00:00:00Z", status: "PENDING" }],
    });
    await harnessTriage.flush();

    // Logout Account A and switch to Account B while Account A requests are still in flight.
    sync.change(null);
    sync.change("admin-b");
    coordinator.syncSessionOwner("admin-b", "admin", { broadcast: false });

    assert.equal(queryClient.getQueryData(["admin", "users"]), undefined);
    assert.deepEqual(storage.dump(), {});

    // Late Account A responses settle AFTER Account B logged in (without respecting AbortSignal).
    const confidentialBriefing = briefingModel.parseAdminBriefingJson(
      JSON.stringify({
        headline: "MẬT CỦA ADMIN A",
        summary: "Không được lộ sang tài khoản B.",
        highlights: ["Dữ liệu riêng A"],
        next_actions: [],
      }),
      { scope: "operations", model: "gemini-3.5-flash-lite", inputTokens: 10, outputTokens: 10 },
    );
    resolveBriefingA(
      new Response(JSON.stringify(confidentialBriefing), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      }),
    );

    const confidentialTriage = triageModel.buildModerationTriageResult({
      listingId: "3f2504e0-4f89-41d3-9a0c-0305e82c3301",
      listingUpdatedAt: "2026-12-18T00:00:00Z",
      model: "gemini-decision-2",
      answers: {
        scam_or_broker: { type: "noul", noul: 0.9, confidence: 0.9 },
        sensitive_document_exposure: { type: "noul", noul: 0, confidence: 1 },
        insufficient_or_unclear_info: { type: "noul", noul: 0, confidence: 1 },
        image_text_mismatch: { type: "noul", noul: 0, confidence: 1 },
        inappropriate_or_off_topic: { type: "noul", noul: 0, confidence: 1 },
        overall_risk: { type: "score", score: 0.9, confidence: 0.95 },
      },
      analyzedImageCount: 0,
      totalImageCount: 0,
      skippedImageCount: 0,
      reportsAnalyzedCount: 0,
      inputTokens: 12,
      cached: false,
      storage: "memory",
    });
    resolveTriageGetA(
      new Response(JSON.stringify({ items: { [confidentialTriage.listingId]: confidentialTriage } }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      }),
    );

    await harnessA.flush();
    await harnessTriage.flush();

    // Neither clientCache nor UI nor triage queue may contain Account A's late response.
    assert.equal(clientCache.readClientBriefingCache("operations:::", "operations"), null);
    assert.doesNotMatch(renderToStaticMarkup(harnessA.getResult()), /MẬT CỦA ADMIN A/);
    assert.deepEqual(harnessTriage.getResult().triageById, {});
    assert.deepEqual(storage.dump(), {});
  } finally {
    harnessA.unmount();
    harnessTriage.unmount();
    queryClient.clear();
    coordinator.resetSessionCoordinatorForTests();
    global.fetch = originalFetch;
    global.window = originalWindow;
  }
});

test("Scenario 3 & Cross-Tab: role downgrade and sibling-tab storage event purge caches immediately", async () => {
  const originalWindow = global.window;
  const listeners = new Map();
  const storage = createMemoryStorage();
  global.window = {
    localStorage: storage,
    addEventListener(type, fn) {
      listeners.set(type, fn);
    },
    removeEventListener(type) {
      listeners.delete(type);
    },
  };

  const coordinator = loadTs("src/utils/sessionCacheCoordinator.ts");
  const briefingModel = loadTs("src/features/admin-briefing/model.ts");
  const clientCache = loadTs("src/features/admin-briefing/clientCache.ts", {
    "./model": briefingModel,
    "@/utils/sessionCacheCoordinator": coordinator,
  });

  try {
    coordinator.resetSessionCoordinatorForTests();
    coordinator.syncSessionOwner("admin-a", "admin", { initialHydration: true, broadcast: false });

    const sample = briefingModel.parseAdminBriefingJson(
      JSON.stringify({
        headline: "Dữ liệu nhạy cảm Admin",
        summary: "Phải biến mất khi bị thu hồi quyền.",
        highlights: ["12 yêu cầu"],
        next_actions: [],
      }),
      { scope: "reports", model: "gemini-3.5-flash-lite", inputTokens: 10, outputTokens: 10 },
    );
    clientCache.writeClientBriefingCache("reports:::", sample);
    assert.ok(clientCache.readClientBriefingCache("reports:::", "reports"));

    // Live role downgrade: admin -> student clears privileged caches synchronously.
    coordinator.syncSessionOwner("admin-a", "user", { broadcast: false });
    assert.equal(clientCache.readClientBriefingCache("reports:::", "reports"), null);

    // Sibling tab broadcast via storage event clears caches even from another tab senderId.
    coordinator.syncSessionOwner("admin-a", "admin", { broadcast: false });
    clientCache.writeClientBriefingCache("reports:::", sample);
    let remoteInvoked = 0;
    const detach = coordinator.attachCrossTabSessionSync(() => {
      remoteInvoked += 1;
    });

    listeners.get("storage")({
      key: "uth_connect_session_event_v1",
      newValue: JSON.stringify({ senderId: "other-tab-id", reason: "logout", hasUser: false, ts: Date.now() }),
    });
    assert.equal(remoteInvoked, 1);
    assert.equal(clientCache.readClientBriefingCache("reports:::", "reports"), null);

    // Cross-tab permission-revoked with hasUser: true must clear caches while preserving current userId.
    coordinator.syncSessionOwner("admin-a", "admin", { broadcast: false });
    clientCache.writeClientBriefingCache("reports:::", sample);
    listeners.get("storage")({
      key: "uth_connect_session_event_v1",
      newValue: JSON.stringify({ senderId: "other-tab-id", reason: "permission-revoked", hasUser: true, ts: Date.now() }),
    });
    assert.equal(remoteInvoked, 2);
    assert.equal(clientCache.readClientBriefingCache("reports:::", "reports"), null);
    assert.equal(coordinator.getSessionEpoch().userId, "admin-a");
    assert.equal(coordinator.getSessionEpoch().authScope, "user");
    detach();
  } finally {
    coordinator.resetSessionCoordinatorForTests();
    global.window = originalWindow;
  }
});

test("Cold-load admin race: INITIAL_SESSION user hydration never downgrades resolved admin scope", () => {
  const coordinator = loadTs("src/utils/sessionCacheCoordinator.ts");
  try {
    coordinator.resetSessionCoordinatorForTests();
    let invalidated = 0;
    const unsub = coordinator.subscribeSessionInvalidation(() => {
      invalidated += 1;
    });

    // getIdentity() resolves admin role before onAuthStateChange emits INITIAL_SESSION
    coordinator.syncSessionOwner("admin-1", "admin", { broadcast: false });
    const afterHydration = coordinator.syncSessionOwner("admin-1", "user", {
      initialHydration: true,
      broadcast: false,
    });

    assert.equal(afterHydration.authScope, "admin");
    assert.equal(invalidated, 0);
    unsub();
  } finally {
    coordinator.resetSessionCoordinatorForTests();
  }
});

test("ModerationTriagePanel drops late Account A response via capturedEpoch and clears result on 403", async () => {
  const originalFetch = global.fetch;
  const coordinator = loadTs("src/utils/sessionCacheCoordinator.ts");
  const triageModel = loadTs("src/features/moderation-triage/model.ts");
  const harnessPanel = createHookHarness();
  const harnessQueue = createHookHarness();

  try {
    coordinator.resetSessionCoordinatorForTests();
    coordinator.syncSessionOwner("admin-a", "admin", { initialHydration: true, broadcast: false });

    const queueMod = loadTs("src/features/moderation-triage/useModerationTriageQueue.ts", {
      react: harnessQueue.reactMock,
      "@/utils/sessionCacheCoordinator": coordinator,
      "./model": triageModel,
      "./components/ModerationTriagePanel": { mapTriageErrorCode: (c) => String(c) },
    });
    const { ModerationTriagePanel } = loadTs("src/features/moderation-triage/components/ModerationTriagePanel.tsx", {
      react: harnessPanel.reactMock,
      "@/utils/sessionCacheCoordinator": coordinator,
      "../model": triageModel,
    });

    let resolvePost;
    let mode = "late-switch";
    global.fetch = (url, init = {}) => {
      if ((init.method || "GET") === "GET") {
        return Promise.resolve(new Response(JSON.stringify({ items: {} }), { status: 200 }));
      }
      if (mode === "forbidden") {
        return Promise.resolve(new Response(JSON.stringify({ error: "FORBIDDEN" }), { status: 403 }));
      }
      return new Promise((resolve) => {
        resolvePost = resolve;
      });
    };

    harnessQueue.mount(queueMod.useModerationTriageQueue, { visiblePosts: [], pendingPosts: [] });
    const recordFn = harnessQueue.getResult().recordTriageResult;

    harnessPanel.mount(ModerationTriagePanel, {
      listingId: "3f2504e0-4f89-41d3-9a0c-0305e82c3301",
      listingUpdatedAt: "2026-12-18T00:00:00Z",
      listingStatus: "PENDING",
      onApplyRejectionReason() {},
      onResult: recordFn,
    });
    await harnessPanel.flush();

    findButton(harnessPanel.getResult()).props.onClick();

    // Switch to Account B while Admin A POST is in flight
    coordinator.syncSessionOwner("admin-b", "admin", { broadcast: false });
    const latePayload = triageModel.buildModerationTriageResult({
      listingId: "3f2504e0-4f89-41d3-9a0c-0305e82c3301",
      listingUpdatedAt: "2026-12-18T00:00:00Z",
      model: "gemini-decision-2",
      answers: {
        scam_or_broker: { type: "noul", noul: 0.9, confidence: 0.9 },
        sensitive_document_exposure: { type: "noul", noul: 0, confidence: 1 },
        insufficient_or_unclear_info: { type: "noul", noul: 0, confidence: 1 },
        image_text_mismatch: { type: "noul", noul: 0, confidence: 1 },
        inappropriate_or_off_topic: { type: "noul", noul: 0, confidence: 1 },
        overall_risk: { type: "score", score: 0.9, confidence: 0.95 },
      },
      analyzedImageCount: 0,
      totalImageCount: 0,
      skippedImageCount: 0,
      reportsAnalyzedCount: 0,
      inputTokens: 10,
      cached: false,
      storage: "memory",
    });
    resolvePost(new Response(JSON.stringify(latePayload), { status: 200 }));
    await harnessPanel.flush();
    await harnessQueue.flush();
    assert.deepEqual(harnessQueue.getResult().triageById, {});

    // 403 revocation during ModerationTriagePanel runTriage must wipe any cached result on panel
    mode = "forbidden";
    harnessPanel.mount(ModerationTriagePanel, {
      listingId: "3f2504e0-4f89-41d3-9a0c-0305e82c3301",
      listingUpdatedAt: "2026-12-18T00:00:00Z",
      listingStatus: "PENDING",
      initialResult: latePayload,
      onApplyRejectionReason() {},
      onResult: recordFn,
    });
    await harnessPanel.flush();
    findButton(harnessPanel.getResult()).props.onClick();
    await harnessPanel.flush();
    assert.doesNotMatch(renderToStaticMarkup(harnessPanel.getResult()), /Rủi ro cao/);
  } finally {
    harnessPanel.unmount();
    harnessQueue.unmount();
    coordinator.resetSessionCoordinatorForTests();
    global.fetch = originalFetch;
  }
});

test("isSessionEpochCurrent checks authScope and syncSessionOwner clears caches on scope escalation", () => {
  const originalWindow = global.window;
  const listeners = new Map();
  global.window = {
    localStorage: createMemoryStorage(),
    addEventListener(type, fn) {
      listeners.set(type, fn);
    },
    removeEventListener(type) {
      listeners.delete(type);
    },
  };

  const coordinator = loadTs("src/utils/sessionCacheCoordinator.ts");
  const briefingModel = loadTs("src/features/admin-briefing/model.ts");
  const clientCache = loadTs("src/features/admin-briefing/clientCache.ts", {
    "./model": briefingModel,
    "@/utils/sessionCacheCoordinator": coordinator,
  });

  try {
    coordinator.resetSessionCoordinatorForTests();
    const reasons = [];
    const unsub = coordinator.subscribeSessionInvalidation((ev) => reasons.push(ev.reason));

    const userEpoch = coordinator.syncSessionOwner("uid-1", "user", {
      initialHydration: true,
      broadcast: false,
    });
    assert.equal(coordinator.isSessionEpochCurrent(userEpoch, "uid-1", "user"), true);
    assert.equal(coordinator.isSessionEpochCurrent(userEpoch, "uid-1", "admin"), false);

    // Manually crafted forged scope matching generation+userId must still fail authScope check.
    const forgedScopeEpoch = { ...userEpoch, authScope: "admin" };
    assert.equal(coordinator.isSessionEpochCurrent(forgedScopeEpoch, "uid-1"), false);

    const adminEpoch = coordinator.syncSessionOwner("uid-1", "admin", { broadcast: false });
    assert.equal(adminEpoch.generation > userEpoch.generation, true);
    assert.equal(reasons.includes("permission-changed"), true);
    assert.equal(coordinator.isSessionEpochCurrent(userEpoch, "uid-1"), false);

    const sample = briefingModel.parseAdminBriefingJson(
      JSON.stringify({
        headline: "Privileged briefing",
        summary: "Scope check",
        highlights: ["1 item"],
        next_actions: [],
      }),
      { scope: "reports", model: "gemini-3.5-flash-lite", inputTokens: 5, outputTokens: 5 },
    );
    clientCache.writeClientBriefingCache("reports:::", sample);
    assert.ok(clientCache.readClientBriefingCache("reports:::", "reports"));

    const techEpoch = coordinator.syncSessionOwner("uid-1", "technical-admin", { broadcast: false });
    assert.equal(techEpoch.generation > adminEpoch.generation, true);
    assert.equal(coordinator.isSessionEpochCurrent(adminEpoch, "uid-1"), false);
    assert.equal(clientCache.readClientBriefingCache("reports:::", "reports"), null);

    // Cross-tab permission-changed with hasUser: true must wipe caches and reset sibling tab scope to "user".
    clientCache.writeClientBriefingCache("reports:::", sample);
    const detach = coordinator.attachCrossTabSessionSync(() => {});
    listeners.get("storage")({
      key: "uth_connect_session_event_v1",
      newValue: JSON.stringify({
        senderId: "other-tab",
        reason: "permission-changed",
        hasUser: true,
        ts: Date.now(),
      }),
    });
    assert.equal(clientCache.readClientBriefingCache("reports:::", "reports"), null);
    assert.equal(coordinator.getSessionEpoch().userId, "uid-1");
    assert.equal(coordinator.getSessionEpoch().authScope, "user");

    detach();
    unsub();
  } finally {
    coordinator.resetSessionCoordinatorForTests();
    global.window = originalWindow;
  }
});

test("two-tab Admin simulation deduplicates BroadcastChannel+storage events and avoids permission ping-pong loops", () => {
  const originalWindow = global.window;
  const originalBroadcastChannel = global.BroadcastChannel;
  const storageListeners = new Set();
  const channelListeners = new Set();

  class MockBroadcastChannel {
    constructor() {
      channelListeners.add(this);
      this.onmessage = null;
    }
    postMessage(data) {
      for (const peer of [...channelListeners]) {
        if (peer !== this && typeof peer.onmessage === "function") {
          peer.onmessage({ data });
        }
      }
    }
    close() {
      channelListeners.delete(this);
    }
  }

  const sharedStorage = {
    setItem(key, value) {
      for (const listener of [...storageListeners]) {
        listener({ key, newValue: value });
      }
    },
    removeItem() {},
  };

  global.BroadcastChannel = MockBroadcastChannel;
  global.window = {
    localStorage: sharedStorage,
    addEventListener(type, fn) {
      if (type === "storage") storageListeners.add(fn);
    },
    removeEventListener(type, fn) {
      if (type === "storage") storageListeners.delete(fn);
    },
  };

  const tabA = loadTs("src/utils/sessionCacheCoordinator.ts");
  const tabB = loadTs("src/utils/sessionCacheCoordinator.ts");

  try {
    tabA.resetSessionCoordinatorForTests();
    tabB.resetSessionCoordinatorForTests();

    let remoteA = 0;
    let remoteB = 0;
    const detachA = tabA.attachCrossTabSessionSync(() => {
      remoteA += 1;
    });
    const detachB = tabB.attachCrossTabSessionSync(() => {
      remoteB += 1;
      // Sibling tab re-verifies admin from server after remote invalidation -> must NOT ping-pong back to A!
      tabB.syncSessionOwner("admin-1", "admin");
    });

    // 1. Two Admin tabs hydrating/escalating concurrently -> 0 cross-tab ping-pong events.
    tabA.syncSessionOwner("admin-1", "user", { initialHydration: true, broadcast: false });
    tabB.syncSessionOwner("admin-1", "user", { initialHydration: true, broadcast: false });
    tabA.syncSessionOwner("admin-1", "admin");
    tabB.syncSessionOwner("admin-1", "admin");
    assert.equal(remoteA, 0);
    assert.equal(remoteB, 0);

    // 2. Explicit broadcast (downgrade or explicit permission-changed) fires on peer B ONCE despite both BroadcastChannel & storage firing.
    tabA.syncSessionOwner("admin-1", "user");
    assert.equal(remoteB, 1);
    assert.equal(remoteA, 0);

    detachA();
    detachB();
  } finally {
    tabA.resetSessionCoordinatorForTests();
    tabB.resetSessionCoordinatorForTests();
    global.window = originalWindow;
    global.BroadcastChannel = originalBroadcastChannel;
  }
});
