const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const { keys } = require("@refinedev/core");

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
    ["cancel", keys().auth().get()], ["cancel", keys().access().get()],
    ["reset", keys().auth().get()], ["reset", keys().access().get()], ["refresh"],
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
  resolvers[0](); resolvers[1]();
  await tick();
  assert.deepEqual(calls, []);
  resolvers[2](); resolvers[3]();
  await tick();
  assert.deepEqual(calls, [keys().auth().get(), keys().access().get(), "refresh"]);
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
