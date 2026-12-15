const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadMiddleware(pathname, staleCookie = false, callback = false, authError = { name: "AuthSessionMissingError" }) {
  const responses = [];
  class Response {
    constructor(kind, init) {
      this.kind = kind;
      this.status = init?.status ?? 200;
      this.body = kind;
      this.headers = new Headers();
      this.cookies = { values: new Map(), set: (name, value) => this.cookies.values.set(name, value) };
      responses.push(this);
    }
    static next() { return new Response("next"); }
    static redirect() { return new Response("redirect"); }
  }
  const request = {
    nextUrl: { pathname, searchParams: new URLSearchParams(callback ? "code=test" : ""), origin: "https://example.test", search: "" },
    cookies: { getAll: () => staleCookie ? [{ name: "sb-stale-auth-token", value: "expired" }] : [], set() {} },
  };
  const source = fs.readFileSync(path.join(__dirname, "src/utils/supabase-middleware.ts"), "utf8");
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)((name) => {
    if (name === "@supabase/ssr") return {
      createServerClient: (_url, _key, options) => ({
        auth: {
          getUser: async () => {
            if (!staleCookie) options.cookies.setAll([{ name: "sb-session", value: "test", options: { path: "/" } }]);
            return { data: { user: null }, error: authError };
          },
        },
      }),
    };
    if (name === "next/server") return { NextResponse: Response };
    if (name === "./roles") return { normalizeRole: () => "student" };
    if (name === "./student-verification") return {
      isUnauthenticatedAuthError: error => error?.name === "AuthSessionMissingError" || error?.status === 401 || ["session_not_found", "session_expired", "bad_jwt", "invalid_jwt", "user_not_found"].includes(error?.code),
    };
    if (name === "./uth-auth") return {
      acceptsLegacyAuthCallback: () => callback,
      trustedSiteOrigin: origin => origin,
      isProtectedAuthPath: value => value === "/admin",
      protectedAuthRedirect: () => "/login",
      buildLoginRedirect: () => "/login",
      isUniversityEmail: () => true,
      verificationPath: "/student-verification",
    };
    return require(name);
  }, mod, mod.exports);
  return { updateSession: mod.exports.updateSession, request, responses };
}

for (const pathname of ["/books", "/admin"]) {
  test(`middleware carries refreshed cookie and no-store headers on ${pathname}`, async () => {
    const { updateSession, request } = loadMiddleware(pathname);
    const response = await updateSession(request);
    assert.equal(response.cookies.values.get("sb-session"), "test");
    assert.equal(response.headers.get("cache-control"), "private, no-store, max-age=0");
    assert.equal(response.headers.get("pragma"), "no-cache");
    assert.equal(response.headers.get("expires"), "0");
    assert.equal(response.kind, pathname === "/admin" ? "redirect" : "next");
  });
}

test("middleware prevents shared caching when a stale Supabase cookie is present", async () => {
  const { updateSession, request } = loadMiddleware("/books", true);
  const response = await updateSession(request);
  assert.equal(response.headers.get("cache-control"), "private, no-store, max-age=0");
});

test("temporary auth lookup failures fail closed and preserve refreshed session for retry", async () => {
  const { updateSession, request } = loadMiddleware("/admin", false, false, { name: "FetchError" });
  const response = await updateSession(request);
  assert.equal(response.status, 503);
  assert.equal(response.body, "Không thể xác thực lúc này. Vui lòng tải lại trang.");
  assert.equal(response.headers.get("content-type"), "text/plain; charset=utf-8");
  assert.equal(response.headers.get("retry-after"), "1");
  assert.equal(response.cookies.values.get("sb-session"), "test");
  assert.equal(response.headers.get("cache-control"), "private, no-store, max-age=0");
});

test("legacy auth callback with a Supabase cookie is never shared cached", async () => {
  const { updateSession, request } = loadMiddleware("/", true, true);
  const response = await updateSession(request);
  assert.equal(response.kind, "redirect");
  assert.equal(response.headers.get("cache-control"), "private, no-store, max-age=0");
});
