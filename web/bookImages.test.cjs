const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadBookImages(count, queryError = null, storageError = null) {
  const calls = [];
  const query = {
    select() { return this; },
    eq() { return Promise.resolve({ count, error: queryError }); },
  };
  const client = {
    from() { calls.push("query"); return query; },
    storage: { from() { return { remove() { calls.push("remove"); return Promise.resolve({ error: storageError }); } }; } },
  };
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, "src/utils/bookImages.ts"), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)((name) =>
    name === "./supabase-client" ? { supabaseBrowserClient: client } : require(name), mod, mod.exports);
  return { ...mod.exports, calls };
}

test("shared book image survives deletion of one listing", async () => {
  const { deleteUnreferencedBookImage, calls } = loadBookImages(1);
  assert.equal(await deleteUnreferencedBookImage("uid/book-a/cover.jpg"), true);
  assert.deepEqual(calls, ["query"]);
});

test("orphan image is removed only after checking remaining references", async () => {
  const { deleteUnreferencedBookImage, calls } = loadBookImages(0);
  assert.equal(await deleteUnreferencedBookImage("uid/book-a/cover.jpg"), true);
  assert.deepEqual(calls, ["query", "remove"]);
});

test("query or storage failure reports cleanup failure", async () => {
  const failedQuery = loadBookImages(null, new Error("offline"));
  assert.equal(await failedQuery.deleteUnreferencedBookImage("uid/book-a/cover.jpg"), false);
  assert.deepEqual(failedQuery.calls, ["query"]);
  const failedStorage = loadBookImages(0, null, new Error("denied"));
  assert.equal(await failedStorage.deleteUnreferencedBookImage("uid/book-a/cover.jpg"), false);
  assert.deepEqual(failedStorage.calls, ["query", "remove"]);
});
