import assert from "node:assert/strict";
import path from "node:path";
import { registerHooks } from "node:module";
import { beforeEach, test } from "node:test";
import { fileURLToPath, pathToFileURL } from "node:url";

const webRoot = path.dirname(fileURLToPath(import.meta.url));
const sourceUrl = (relativePath) => pathToFileURL(path.join(webRoot, relativePath)).href;
const clientModule = `data:text/javascript,export const supabaseBrowserClient=globalThis.__authProviderTestClient`;

registerHooks({
  resolve(specifier, context, nextResolve) {
    const aliases = {
      "@/utils/registrationInput": sourceUrl("src/utils/registrationInput.ts"),
      "@/utils/supabase-client": clientModule,
      "@/utils/uth-auth": sourceUrl("src/utils/uth-auth.ts"),
      "@/utils/student-verification": sourceUrl("src/utils/student-verification.ts"),
      "@/utils/roles": sourceUrl("src/utils/roles.ts"),
      "@/utils/sessionCacheCoordinator": sourceUrl("src/utils/sessionCacheCoordinator.ts"),
      "@refinedev/core": "data:text/javascript,export const AuthProvider={}",
    };
    if (aliases[specifier]) return { url: aliases[specifier], shortCircuit: true };
    if (specifier.startsWith(".") && context.parentURL?.includes("/src/")) {
      try {
        return nextResolve(specifier, context);
      } catch {
        return nextResolve(`${specifier}.ts`, context);
      }
    }
    return nextResolve(specifier, context);
  },
});

const state = {
  user: { id: "current-user-id", email: "student@ut.edu.vn", user_metadata: {} },
  authError: null,
  profileError: null,
  profile: { role: "student", student_id: "12345678", student_id_verified: true },
  profileIds: [],
};

beforeEach(() => {
  state.user = { id: "current-user-id", email: "student@ut.edu.vn", user_metadata: {} };
  state.authError = null;
  state.profileError = null;
  state.profile = { role: "student", student_id: "12345678", student_id_verified: true };
  state.profileIds = [];
});

globalThis.__authProviderTestClient = {
  auth: {
    getUser: async () => ({ data: { user: state.user }, error: state.authError }),
    signOut: async () => ({ error: null }),
  },
  from: (table) => ({
    select: () => ({
      eq: (_column, userId) => {
        state.profileIds.push([table, userId]);
        return {
          maybeSingle: async () => ({ data: state.profile, error: state.profileError }),
        };
      },
    }),
  }),
};

const { authProvider } = await import(`${sourceUrl("src/providers/auth-provider.ts")}?auth-provider-test`);
const coordinator = await import(sourceUrl("src/utils/sessionCacheCoordinator.ts"));

test("missing Auth session redirects to login", async () => {
  state.authError = { name: "AuthSessionMissingError" };

  assert.deepEqual(await authProvider.check(), {
    authenticated: false,
    logout: true,
    redirectTo: "/login",
  });
});

test("Auth 401 redirects to login", async () => {
  state.authError = Object.assign(new Error("expired session"), { status: 401 });

  assert.deepEqual(await authProvider.check(), {
    authenticated: false,
    logout: true,
    redirectTo: "/login",
  });
});

test("transient getUser failure keeps the session and retries profile check", async () => {
  state.authError = new TypeError("network unavailable");

  const result = await authProvider.check();

  assert.equal(result.authenticated, false);
  assert.equal(result.logout, undefined);
  assert.equal(result.redirectTo, "/student-verification?retry=profile");
  assert.equal(result.error.message, "Chưa thể kiểm tra hồ sơ. Vui lòng thử lại.");
});

test("forbidden Auth failure keeps the session and preserves permission status", async () => {
  state.authError = Object.assign(new Error("forbidden"), { status: 403 });

  const result = await authProvider.check();
  const resolvedError = await authProvider.onError(result.error);

  assert.equal(result.authenticated, false);
  assert.equal(result.logout, undefined);
  assert.equal(result.redirectTo, "/student-verification?retry=profile");
  assert.equal(resolvedError.error.name, "ForbiddenError");
  assert.equal(resolvedError.error.status, 403);
});

test("profile failure keeps the session and fails closed to profile retry", async () => {
  state.authError = null;
  state.profileError = new TypeError("profile query unavailable");

  const result = await authProvider.check();

  assert.equal(result.authenticated, false);
  assert.equal(result.logout, undefined);
  assert.equal(result.redirectTo, "/student-verification?retry=profile");
});

test("profile 401 is a retryable profile failure, not an expired Auth session", async () => {
  state.profileError = Object.assign(new Error("profile unauthorized"), { status: 401 });

  const result = await authProvider.check();

  assert.equal(result.authenticated, false);
  assert.equal(result.logout, undefined);
  assert.equal(result.redirectTo, "/student-verification?retry=profile");
  assert.equal(result.error.message, "Chưa thể kiểm tra hồ sơ. Vui lòng thử lại.");
});

test("unverified users go to verification and profile lookup uses the Auth user ID", async () => {
  state.profile = { role: "student", student_id: null, student_id_verified: false };

  assert.deepEqual(await authProvider.check(), {
    authenticated: false,
    redirectTo: "/student-verification",
  });
  assert.deepEqual(state.profileIds, [["profiles", "current-user-id"]]);
});

test("verified account B checks B's profile and returns B's live permission", async () => {
  state.user = { id: "user-b", email: "b@ut.edu.vn", user_metadata: {} };
  state.profile = { role: "organizer", student_id: "87654321", student_id_verified: true };

  assert.deepEqual(await authProvider.check(), { authenticated: true });
  assert.equal(await authProvider.getPermissions(), "organizer");
  assert.deepEqual(state.profileIds, [
    ["profiles", "user-b"],
    ["profiles", "user-b"],
  ]);
});

test("logout and 403 permission revocation invalidate session caches via coordinator", async () => {
  coordinator.resetSessionCoordinatorForTests();
  const events = [];
  const unsubscribe = coordinator.subscribeSessionInvalidation((ev) => events.push(ev.reason));

  try {
    state.user = { id: "admin-a", email: "admin@ut.edu.vn", user_metadata: {} };
    state.profile = { role: "admin", student_id: null, student_id_verified: true };
    assert.equal(await authProvider.getPermissions(), "admin");
    assert.equal(coordinator.getSessionEpoch().authScope, "admin");

    await authProvider.logout();
    assert.equal(coordinator.getSessionEpoch().userId, null);
    assert.ok(events.includes("logout"));

    // Live role downgrade on same user also triggers permission-revoked invalidation.
    state.profile = { role: "admin", student_id: null, student_id_verified: true };
    await authProvider.getPermissions();
    state.profile = { role: "student", student_id: "12345678", student_id_verified: true };
    assert.equal(await authProvider.getPermissions(), "student");
    assert.ok(events.includes("permission-revoked"));

    // 403 via onError triggers permission-revoked without forcing logout.
    const onErrorRes = await authProvider.onError(Object.assign(new Error("forbidden"), { status: 403 }));
    assert.equal(onErrorRes.logout, undefined);
    assert.equal(events.filter((r) => r === "permission-revoked").length, 2);
  } finally {
    unsubscribe();
    coordinator.resetSessionCoordinatorForTests();
  }
});

test("check, getPermissions, and getIdentity invalidate caches on admin downgrade, unverified downgrade, and null session", async () => {
  coordinator.resetSessionCoordinatorForTests();
  const reasons = [];
  const unsubscribe = coordinator.subscribeSessionInvalidation((ev) => reasons.push(ev.reason));

  try {
    state.user = { id: "admin-x", email: "admin@ut.edu.vn", user_metadata: {} };
    state.profile = { role: "admin", student_id: "12345678", student_id_verified: true };
    await authProvider.getIdentity();
    assert.equal(coordinator.getSessionEpoch().authScope, "admin");

    // Admin downgraded to unverified student during check() must still fire permission-revoked before redirect.
    state.profile = { role: "student", student_id: null, student_id_verified: false };
    const checkDowngraded = await authProvider.check();
    assert.equal(checkDowngraded.authenticated, false);
    assert.equal(coordinator.getSessionEpoch().authScope, "user");
    assert.equal(reasons.includes("permission-revoked"), true);

    // Re-elevate and verify getPermissions() triggers permission-revoked on unverified downgrade too.
    state.profile = { role: "admin", student_id: "12345678", student_id_verified: true };
    await authProvider.getPermissions();
    state.profile = { role: "student", student_id: null, student_id_verified: false };
    assert.equal(await authProvider.getPermissions(), null);
    assert.equal(coordinator.getSessionEpoch().authScope, "user");

    // Missing session on check()/getIdentity() clears session owner to guest.
    state.authError = { name: "AuthSessionMissingError" };
    await authProvider.check();
    assert.equal(coordinator.getSessionEpoch().userId, null);
    assert.equal(coordinator.getSessionEpoch().authScope, "guest");
    assert.equal(reasons.includes("logout"), true);
  } finally {
    unsubscribe();
    coordinator.resetSessionCoordinatorForTests();
  }
});

test("async check/getPermissions/getIdentity fence drops late Admin A response after account switch or downgrade", async () => {
  coordinator.resetSessionCoordinatorForTests();
  const baseGetUser = globalThis.__authProviderTestClient.auth.getUser;
  let releaseStaleA;
  let holdNext = false;

  globalThis.__authProviderTestClient.auth.getUser = async () => {
    if (holdNext) {
      holdNext = false;
      await new Promise((resolve) => {
        releaseStaleA = resolve;
      });
    }
    return baseGetUser();
  };

  try {
    // 1. Account switch mid-request: Admin A starts check/getPermissions, B logs in before A settles.
    coordinator.syncSessionOwner("admin-a", "admin", { initialHydration: true, broadcast: false });
    state.user = { id: "admin-a", email: "a@ut.edu.vn", user_metadata: {} };
    state.profile = { role: "admin", student_id: "12345678", student_id_verified: true };
    holdNext = true;
    const stalePermA = authProvider.getPermissions();

    coordinator.syncSessionOwner("user-b", "user", { broadcast: false });
    releaseStaleA();
    assert.equal(await stalePermA, null);
    assert.equal(coordinator.getSessionEpoch().userId, "user-b");
    assert.equal(coordinator.getSessionEpoch().authScope, "user");

    // 2. Role downgrade mid-request: Admin A starts getIdentity, then gets downgraded before resolve.
    coordinator.syncSessionOwner("admin-a", "admin", { broadcast: false });
    holdNext = true;
    const staleIdA = authProvider.getIdentity();
    coordinator.syncSessionOwner("admin-a", "user", { broadcast: false });
    releaseStaleA();
    assert.equal(await staleIdA, null);
    assert.equal(coordinator.getSessionEpoch().userId, "admin-a");
    assert.equal(coordinator.getSessionEpoch().authScope, "user");
  } finally {
    globalThis.__authProviderTestClient.auth.getUser = baseGetUser;
    coordinator.resetSessionCoordinatorForTests();
  }
});
