const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, "src/utils/refineSessionSync.ts"), "utf8"), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;
const mod = { exports: {} };
new Function("require", "module", "exports", code)(require, mod, mod.exports);

const tick = () => new Promise(resolve => setImmediate(resolve));

test("initial session and same-user token refresh keep identity and access cache", async () => {
  const calls = [];
  const client = {
    cancelQueries: ({ queryKey }) => { calls.push(["cancel", queryKey]); return Promise.resolve(); },
    resetQueries: ({ queryKey }) => { calls.push(["reset", queryKey]); return Promise.resolve(); },
  };
  const browserIds = [];
  const sync = mod.exports.createRefineSessionSync(client, () => calls.push(["refresh"]), id => browserIds.push(id));
  sync.change("uid-a");
  sync.change("uid-a");
  await tick();
  assert.deepEqual(calls, []);
  assert.deepEqual(browserIds, ["uid-a", "uid-a"]);

  sync.change(null);
  await tick();
  assert.deepEqual(calls, [
    ["cancel", ["getUserIdentity"]], ["cancel", ["usePermissions"]], ["cancel", ["useCan"]],
    ["reset", ["getUserIdentity"]], ["reset", ["usePermissions"]], ["reset", ["useCan"]], ["refresh"],
  ]);
});

test("A to B to A ignores stale cancellation completion", async () => {
  const resolvers = [];
  const calls = [];
  const client = {
    cancelQueries: () => new Promise(resolve => resolvers.push(resolve)),
    resetQueries: ({ queryKey }) => { calls.push(queryKey); return Promise.resolve(); },
  };
  const sync = mod.exports.createRefineSessionSync(client, () => calls.push("refresh"), () => {});
  sync.change("uid-a");
  sync.change("uid-b");
  sync.change("uid-a");
  resolvers[0](); resolvers[1](); resolvers[2]();
  await tick();
  assert.deepEqual(calls, []);
  resolvers[3](); resolvers[4](); resolvers[5]();
  await tick();
  assert.deepEqual(calls, [["getUserIdentity"], ["usePermissions"], ["useCan"], "refresh"]);
});

test("unmount discards pending session reset", async () => {
  const resolvers = [];
  const calls = [];
  const client = {
    cancelQueries: () => new Promise(resolve => resolvers.push(resolve)),
    resetQueries: () => { calls.push("reset"); return Promise.resolve(); },
  };
  const sync = mod.exports.createRefineSessionSync(client, () => calls.push("refresh"), () => {});
  sync.change("uid-a");
  sync.change("uid-b");
  sync.dispose();
  resolvers.forEach(resolve => resolve());
  await tick();
  assert.deepEqual(calls, []);
});

test("session change resets actual legacy Refine auth and permission caches", async () => {
  const { QueryClient } = require("@tanstack/react-query");
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  client.setQueryData(["getUserIdentity"], { id: "uid-a" });
  client.setQueryData(["usePermissions"], "admin");
  client.setQueryData(["useCan", "books", "edit"], { can: true });
  client.setQueryData(["unrelated"], "kept");
  const sync = mod.exports.createRefineSessionSync(client, () => {}, () => {});
  sync.change("uid-a");
  sync.change("uid-b");
  await tick();
  await tick();
  assert.equal(client.getQueryData(["getUserIdentity"]), undefined);
  assert.equal(client.getQueryData(["usePermissions"]), undefined);
  assert.equal(client.getQueryData(["useCan", "books", "edit"]), undefined);
  assert.equal(client.getQueryData(["unrelated"]), "kept");
  client.clear();
});
