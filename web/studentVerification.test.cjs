const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadTsModule(relPath, mocks = {}) {
  const source = fs.readFileSync(path.join(__dirname, relPath), "utf8");
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const modExports = {};
  new Function("require", "exports", code)((name) => {
    if (Object.prototype.hasOwnProperty.call(mocks, name)) {
      return mocks[name];
    }
    return require(name);
  }, modExports);
  return modExports;
}

const uthAuth = loadTsModule("src/utils/uth-auth.ts");
const verification = loadTsModule("src/utils/student-verification.ts", {
  "./uth-auth": uthAuth,
});

function createFakeClient({ getUser, profileResult, requestResult }) {
  return {
    auth: {
      getUser,
    },
    from(table) {
      return {
        select() {
          return this;
        },
        eq() {
          return this;
        },
        order() {
          return this;
        },
        limit() {
          return this;
        },
        async maybeSingle() {
          if (table === "profiles") {
            return profileResult();
          }
          if (table === "student_verification_requests") {
            return requestResult();
          }
          throw new Error(`Unexpected table: ${table}`);
        },
      };
    },
  };
}

test("query failure -> retry -> PENDING keeps form disabled until resolved", async () => {
  let attempt = 0;
  const client = createFakeClient({
    getUser: async () => ({ data: { user: { id: "user-1" } }, error: null }),
    profileResult: () => ({
      data: { student_id: "2351050001", student_id_verified: false, role: "student" },
      error: null,
    }),
    requestResult: () => {
      attempt += 1;
      if (attempt === 1) {
        return { data: null, error: { message: "Network request failed" } };
      }
      return {
        data: { student_id: "2351050001", status: "PENDING", rejection_reason: null },
        error: null,
      };
    },
  });

  const firstLoad = await verification.loadStudentVerificationState(client);
  assert.equal(firstLoad.kind, "error");

  const errorState = verification.applyVerificationLoadResult(
    verification.initialStudentVerificationViewState,
    firstLoad,
  );
  assert.equal(errorState.knownStatus, null);
  assert.ok(errorState.loadError);

  const retryLoad = await verification.loadStudentVerificationState(client);
  assert.equal(retryLoad.kind, "resolved");
  assert.equal(retryLoad.requestStatus, "PENDING");
  assert.equal(retryLoad.studentId, "2351050001");

  const resolvedState = verification.applyVerificationLoadResult(errorState, retryLoad);
  assert.equal(resolvedState.knownStatus, "PENDING");
  assert.equal(resolvedState.submittedStudentId, "2351050001");
  assert.equal(resolvedState.loadError, null);
});

test("refresh error on profiles or requests preserves known PENDING state instead of resetting to form", async () => {
  const knownPending = {
    knownStatus: "PENDING",
    submittedStudentId: "2351050001",
    rejectionReason: null,
    loadError: null,
  };

  for (const scenario of ["profileError", "requestError"]) {
    const client = createFakeClient({
      getUser: async () => ({ data: { user: { id: "user-1" } }, error: null }),
      profileResult: () =>
        scenario === "profileError"
          ? { data: null, error: { message: "503 Service Unavailable" } }
          : { data: { student_id: "2351050001", student_id_verified: false, role: "student" }, error: null },
      requestResult: () =>
        scenario === "requestError"
          ? { data: null, error: { message: "Timeout" } }
          : { data: { student_id: "2351050001", status: "PENDING", rejection_reason: null }, error: null },
    });

    const refreshResult = await verification.loadStudentVerificationState(client);
    assert.equal(refreshResult.kind, "error");

    const nextState = verification.applyVerificationLoadResult(knownPending, refreshResult);
    assert.equal(nextState.knownStatus, "PENDING");
    assert.equal(nextState.submittedStudentId, "2351050001");
    assert.ok(nextState.loadError);
  }
});

test("transient offline getUser error returns error for retry instead of logging out to /login", async () => {
  const offlineResponses = [
    async () => ({ data: { user: null }, error: { name: "AuthRetryableFetchError", message: "Failed to fetch" } }),
    async () => {
      throw new TypeError("Failed to fetch");
    },
  ];

  for (const getUser of offlineResponses) {
    const client = createFakeClient({
      getUser,
      profileResult: () => ({ data: null, error: null }),
      requestResult: () => ({ data: null, error: null }),
    });
    const res = await verification.loadStudentVerificationState(client);
    assert.equal(res.kind, "error");
    assert.ok(res.message);
  }
});

test("expired or missing session resolves unauthenticated so page redirects to /login", async () => {
  const expiredInputs = [
    async () => ({ data: { user: null }, error: null }),
    async () => ({ data: { user: null }, error: { name: "AuthSessionMissingError", message: "missing" } }),
    async () => ({ data: { user: null }, error: { name: "AuthApiError", status: 401, message: "expired" } }),
    async () => ({ data: { user: null }, error: { name: "AuthApiError", code: "session_not_found", message: "gone" } }),
  ];

  for (const getUser of expiredInputs) {
    const client = createFakeClient({
      getUser,
      profileResult: () => ({ data: null, error: null }),
      requestResult: () => ({ data: null, error: null }),
    });
    const res = await verification.loadStudentVerificationState(client);
    assert.equal(res.kind, "unauthenticated");
  }
});

test("resolves verified, admin, rejected, and clean none states accurately", async () => {
  const verifiedStudent = await verification.loadStudentVerificationState(
    createFakeClient({
      getUser: async () => ({ data: { user: { id: "u1" } }, error: null }),
      profileResult: () => ({ data: { student_id: "2351050001", student_id_verified: true, role: "student" }, error: null }),
      requestResult: () => ({ data: null, error: null }),
    }),
  );
  assert.deepEqual(verifiedStudent, { kind: "verified", redirectTo: "/" });

  const adminUser = await verification.loadStudentVerificationState(
    createFakeClient({
      getUser: async () => ({ data: { user: { id: "u2" } }, error: null }),
      profileResult: () => ({ data: { student_id: null, student_id_verified: false, role: "admin" }, error: null }),
      requestResult: () => ({ data: null, error: null }),
    }),
  );
  assert.deepEqual(adminUser, { kind: "verified", redirectTo: "/admin" });

  const rejectedStudent = await verification.loadStudentVerificationState(
    createFakeClient({
      getUser: async () => ({ data: { user: { id: "u3" } }, error: null }),
      profileResult: () => ({ data: { student_id: "2351050001", student_id_verified: false, role: "student" }, error: null }),
      requestResult: () => ({ data: { student_id: "2351050001", status: "REJECTED", rejection_reason: "MSSV không khớp" }, error: null }),
    }),
  );
  assert.deepEqual(rejectedStudent, {
    kind: "resolved",
    requestStatus: "REJECTED",
    studentId: "2351050001",
    rejectionReason: "MSSV không khớp",
  });

  const cleanNone = await verification.loadStudentVerificationState(
    createFakeClient({
      getUser: async () => ({ data: { user: { id: "u4" } }, error: null }),
      profileResult: () => ({ data: { student_id: null, student_id_verified: false, role: "student" }, error: null }),
      requestResult: () => ({ data: null, error: null }),
    }),
  );
  assert.deepEqual(cleanNone, {
    kind: "resolved",
    requestStatus: "NONE",
    studentId: null,
    rejectionReason: null,
  });
});

test("student-verification page wires error-aware loader and retry gate without falling back to form", () => {
  const pageSrc = fs.readFileSync(
    path.join(__dirname, "src/app/student-verification/page.tsx"),
    "utf8",
  );
  assert.match(pageSrc, /loadStudentVerificationState\(supabaseBrowserClient\)/);
  assert.match(pageSrc, /applyVerificationLoadResult\(prev,\s*result\)/);
  assert.match(pageSrc, /knownStatus\s*===\s*null/);
  assert.match(pageSrc, /Thử lại/);
});
