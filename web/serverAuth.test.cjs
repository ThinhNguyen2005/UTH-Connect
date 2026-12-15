const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/utils/supabase-server.ts"), "utf8");
const code = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;
const authExports = {};
new Function("require", "exports", code)((name) => {
  if (name === "next/headers") return { cookies: () => { throw new Error("unexpected cookie access"); } };
  if (name === "@supabase/ssr") return { createServerClient: () => { throw new Error("unexpected client creation"); } };
  return require(name);
}, authExports);

function authContext(result) {
  const client = { auth: { getUser: async () => result } };
  return authExports.getServerAuthContext(client);
}

test("server auth distinguishes verified user and real guest", async () => {
  const user = { id: "uid-a" };
  assert.equal((await authContext({ data: { user }, error: null })).user, user);
  assert.equal((await authContext({ data: { user: null }, error: null })).status, "guest");
  assert.equal((await authContext({ data: { user: { id: "anon", is_anonymous: true } }, error: null })).status, "guest");
  assert.equal((await authContext({ data: { user: null }, error: { name: "AuthSessionMissingError" } })).status, "guest");
});

test("server auth outage never becomes guest or leaks its error", async () => {
  const result = await authContext({ data: { user: null }, error: { name: "AuthApiError", message: "private" } });
  assert.deepEqual(Object.keys(result).sort(), ["client", "status", "user"]);
  assert.equal(result.status, "error");
  assert.equal(result.user, null);
  const thrown = await authExports.getServerAuthContext({ auth: { getUser: async () => { throw new Error("private"); } } });
  assert.equal(thrown.status, "error");
});
