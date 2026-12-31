const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/app/api/student/assistant/route.ts"), "utf8");
const code = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;
const userId = "d11a7f7e-62f5-48d4-a6e5-b8bc3f8dc950";
const requestId = "11111111-1111-4111-8111-111111111111";

function harness({ status = "authenticated", role = "student", profileError = null, sessionError = null, session = true, upstreamResponse } = {}) {
  const calls = { profile: 0, upstream: [] };
  const deps = {
    "next/server": { NextResponse: { json(body, init = {}) { return { body, status: init.status ?? 200, headers: init.headers }; } } },
    "@/utils/supabase-server": { async getServerAuthContext() {
      return { status, user: status === "authenticated" ? { id: userId } : null, client: {
        from(table) {
          assert.equal(table, "profiles");
          return { select(columns) {
            assert.equal(columns, "role");
            return { eq(column, value) {
              assert.equal(column, "id"); assert.equal(value, userId);
              return { async maybeSingle() { calls.profile++; return { data: { role }, error: profileError }; } };
            } };
          } };
        },
        auth: { async getSession() { return { data: { session: session ? { access_token: "student-jwt" } : null }, error: sessionError }; } },
      } };
    } },
  };
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)((name) => deps[name] ?? require(name), mod, mod.exports);
  global.fetch = async (...args) => {
    calls.upstream.push(args);
    return upstreamResponse ?? { status: 200, json: async () => ({ status: "EXACT_MATCH", messageCode: "SEARCH_MATCHES", items: [] }) };
  };
  process.env.NEXT_PUBLIC_SUPABASE_URL = "https://project.example";
  process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY = "anon-key";
  return { ...mod.exports, calls };
}

function request(body, contentType = "application/json") {
  return { headers: new Headers({ "content-type": contentType }), json: async () => body };
}

test("denies guests and non-students before calling the assistant", async () => {
  const guest = harness({ status: "guest" });
  assert.equal((await guest.POST(request({}))).status, 401);
  assert.equal(guest.calls.profile, 0);
  assert.equal(guest.calls.upstream.length, 0);

  const staff = harness({ role: "organizer" });
  assert.equal((await staff.POST(request({}))).status, 403);
  assert.equal(staff.calls.upstream.length, 0);
});

test("forwards an authenticated student JWT and explicit Groq opt-in with fixed capabilities", async () => {
  const app = harness();
  const result = await app.POST(request({ question: "Tìm ví màu đen", locale: "vi", requestId, expectedUserId: userId, providerConsentVersion: 1, groqConsent: true, viettelConsent: false,
    documentCitations: false, smartClarify: false, aiAnswer: false, role: "admin", extra: "ignore" }));
  assert.equal(result.status, 200);
  assert.equal(app.calls.upstream.length, 1);
  const [url, init] = app.calls.upstream[0];
  assert.equal(url, "https://project.example/functions/v1/student-assistant?regulationHints=1&tuitionClarification=1&academicClarification=1&academicAnswer=1");
  assert.equal(init.headers.Authorization, "Bearer student-jwt");
  assert.equal(init.headers.apikey, "anon-key");
  assert.deepEqual(JSON.parse(init.body), { question: "Tìm ví màu đen", requestId, locale: "vi", providerConsentVersion: 1, groqConsent: true, viettelConsent: false,
    documentCitations: true, smartClarify: true, aiAnswer: true });
});

test("rejects malformed, oversized, non-JSON and invalid session requests before forwarding", async () => {
  for (const [body, contentType, expected] of [
    [{ question: "x".repeat(401), locale: "vi", requestId }, "application/json", 400],
    [{ question: "hi", locale: "vi", requestId: "bad" }, "application/json", 400],
    [{ question: "hi", locale: "vi", requestId, context: "x".repeat(3073) }, "application/json", 400],
    [{ question: "hi", locale: "vi", requestId }, "text/plain", 415],
  ]) {
    const app = harness();
    assert.equal((await app.POST(request(body, contentType))).status, expected);
    assert.equal(app.calls.upstream.length, 0);
  }
  const noSession = harness({ session: false });
  assert.equal((await noSession.POST(request({ question: "hi", locale: "vi", requestId }))).status, 503);
  assert.equal(noSession.calls.upstream.length, 0);
});

test("legacy consent is default off and each versioned provider choice is independent", async () => {
  const oldClient = harness();
  await oldClient.POST(request({ question: "test", locale: "vi", requestId, groqConsent: true }));
  const old = JSON.parse(oldClient.calls.upstream[0][1].body);
  assert.equal(old.providerConsentVersion, undefined);
  assert.equal(old.groqConsent, false);
  assert.equal(old.viettelConsent, false);
  const opted = harness();
  await opted.POST(request({ question: "test", locale: "vi", requestId, providerConsentVersion: 1, viettelConsent: true }));
  const next = JSON.parse(opted.calls.upstream[0][1].body);
  assert.equal(next.providerConsentVersion, 1);
  assert.equal(next.groqConsent, false);
  assert.equal(next.viettelConsent, true);
});

test("a stale mounted account request cannot be forwarded with a new authenticated session", async () => {
  const app = harness();
  const result = await app.POST(request({ question: "old private draft", locale: "vi", requestId, expectedUserId: "old-account" }));
  assert.equal(result.status, 403);
  assert.equal(app.calls.upstream.length, 0);
});
