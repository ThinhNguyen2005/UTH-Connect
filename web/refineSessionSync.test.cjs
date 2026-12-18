const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadTs(relativePath, mocks = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, relativePath), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const mod = { exports: {} };
  const localRequire = (id) => {
    if (Object.hasOwn(mocks, id)) return mocks[id];
    return require(id);
  };
  new Function("require", "module", "exports", code)(localRequire, mod, mod.exports);
  return mod.exports;
}

const coordinatorMod = loadTs("src/utils/sessionCacheCoordinator.ts");
const refineSessionSyncMod = loadTs("src/utils/refineSessionSync.ts", {
  "./sessionCacheCoordinator": coordinatorMod,
});

const tick = () => new Promise((resolve) => setImmediate(resolve));

test("initial session and same-user token refresh keep query cache intact", async () => {
  coordinatorMod.resetSessionCoordinatorForTests();
  const calls = [];
  const client = {
    cancelQueries: () => {
      calls.push(["cancelAll"]);
      return Promise.resolve();
    },
    clear: () => {
      calls.push(["clear"]);
    },
    getMutationCache: () => ({ clear: () => calls.push(["clearMutations"]) }),
  };
  const browserIds = [];
  const sync = refineSessionSyncMod.createRefineSessionSync(
    client,
    () => calls.push(["refresh"]),
    (id) => browserIds.push(id),
  );
  sync.change("uid-a");
  sync.change("uid-a");
  await tick();
  assert.deepEqual(calls, []);
  assert.deepEqual(browserIds, ["uid-a", "uid-a"]);
  assert.equal(coordinatorMod.getSessionEpoch().userId, "uid-a");

  sync.change(null);
  await tick();
  assert.deepEqual(calls, [
    ["cancelAll"],
    ["clear"],
    ["clearMutations"],
    ["clear"],
    ["refresh"],
  ]);
  assert.equal(coordinatorMod.getSessionEpoch().userId, null);
});

test("A to B to A ignores stale cancellation completion", async () => {
  coordinatorMod.resetSessionCoordinatorForTests();
  const resolvers = [];
  const calls = [];
  const client = {
    cancelQueries: () => new Promise((resolve) => resolvers.push(resolve)),
    clear: () => {
      calls.push("clear");
    },
    getMutationCache: () => ({ clear: () => calls.push("clearMutations") }),
  };
  const sync = refineSessionSyncMod.createRefineSessionSync(
    client,
    () => calls.push("refresh"),
    () => {},
  );
  sync.change("uid-a");
  sync.change("uid-b");
  sync.change("uid-a");
  resolvers[0]();
  await tick();
  assert.equal(calls.includes("refresh"), false);
  resolvers[1]();
  await tick();
  assert.equal(calls.includes("refresh"), true);
});

test("unmount discards pending session refresh", async () => {
  coordinatorMod.resetSessionCoordinatorForTests();
  const resolvers = [];
  const calls = [];
  const client = {
    cancelQueries: () => new Promise((resolve) => resolvers.push(resolve)),
    clear: () => {
      calls.push("clear");
    },
    getMutationCache: () => ({ clear: () => calls.push("clearMutations") }),
  };
  const sync = refineSessionSyncMod.createRefineSessionSync(
    client,
    () => calls.push("refresh"),
    () => {},
  );
  sync.change("uid-a");
  sync.change("uid-b");
  sync.dispose();
  resolvers.forEach((resolve) => resolve());
  await tick();
  assert.equal(calls.includes("refresh"), false);
});

test("session change clears ALL TanStack Query entries (auth + domain caches) to prevent cross-account leaks", async () => {
  coordinatorMod.resetSessionCoordinatorForTests();
  const { QueryClient } = require("@tanstack/react-query");
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  client.setQueryData(["getUserIdentity"], { id: "uid-a" });
  client.setQueryData(["usePermissions"], "admin");
  client.setQueryData(["useCan", "books", "edit"], { can: true });
  // P01 fix: switching users must purge all domain query keys too, never leaving Account A records in RAM.
  client.setQueryData(["books", "list"], [{ id: "book-secret-a" }]);

  const sync = refineSessionSyncMod.createRefineSessionSync(client, () => {}, () => {});
  sync.change("uid-a");
  sync.change("uid-b");
  await tick();
  await tick();
  assert.equal(client.getQueryData(["getUserIdentity"]), undefined);
  assert.equal(client.getQueryData(["usePermissions"]), undefined);
  assert.equal(client.getQueryData(["useCan", "books", "edit"]), undefined);
  assert.equal(client.getQueryData(["books", "list"]), undefined);
  client.clear();
});

test("staff login preserves admin scope across SIGNED_IN event", async () => {
  coordinatorMod.resetSessionCoordinatorForTests();
  const { QueryClient } = require("@tanstack/react-query");
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const sync = refineSessionSyncMod.createRefineSessionSync(client, () => {}, () => {});

  // Initial guest hydration, then authProvider.login sets admin scope right before SIGNED_IN fires
  sync.change(null);
  coordinatorMod.syncSessionOwner("admin-1", "admin", { broadcast: false });
  sync.change("admin-1");

  await tick();
  assert.equal(coordinatorMod.getSessionEpoch().userId, "admin-1");
  assert.equal(coordinatorMod.getSessionEpoch().authScope, "admin");
  client.clear();
});
