const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadTs(relativePath, mocks = {}) {
  const src = fs.readFileSync(path.join(__dirname, relativePath), "utf8");
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  function mockRequire(id) {
    if (Object.hasOwn(mocks, id)) return mocks[id];
    return require(id);
  }
  new Function("require", "module", "exports", code)(mockRequire, mod, mod.exports);
  return mod.exports;
}

function loadAdminUsers() {
  const supabasePaged = loadTs("src/utils/supabasePaged.ts");
  return loadTs("src/utils/adminUsers.ts", {
    "./supabasePaged": supabasePaged,
  });
}

function createFakeClient({ profiles = [], pendingRequests = [], profilesError = null, requestsError = null, serverRowCap = 1000 }) {
  const queryLog = [];

  function makeBuilder(table) {
    const state = {
      table,
      columns: "",
      countMode: null,
      filters: [],
      orFilter: null,
      orders: [],
      rangeBounds: null,
      aborted: false,
    };

    const builder = {
      select(columns, options) {
        state.columns = columns;
        state.countMode = options?.count ?? null;
        return builder;
      },
      eq(column, value) {
        state.filters.push({ op: "eq", column, value });
        return builder;
      },
      is(column, value) {
        state.filters.push({ op: "is", column, value });
        return builder;
      },
      not(column, operator, value) {
        state.filters.push({ op: "not", column, operator, value });
        return builder;
      },
      in(column, values) {
        state.filters.push({ op: "in", column, values });
        return builder;
      },
      or(filters) {
        state.orFilter = filters;
        return builder;
      },
      order(column, options) {
        state.orders.push({ column, ascending: options?.ascending ?? true });
        return builder;
      },
      range(from, to) {
        state.rangeBounds = [from, to];
        return builder;
      },
      abortSignal(signal) {
        if (signal?.aborted) state.aborted = true;
        return builder;
      },
      async returns() {
        queryLog.push({ ...state });
        if (table === "profiles" && profilesError) {
          return { data: null, count: null, error: profilesError };
        }
        if (table === "student_verification_requests" && requestsError) {
          return { data: null, count: null, error: requestsError };
        }

        let rows = table === "profiles" ? [...profiles] : [...pendingRequests];

        for (const filter of state.filters) {
          if (filter.op === "eq") {
            rows = rows.filter((row) => row[filter.column] === filter.value);
          } else if (filter.op === "is") {
            rows = rows.filter((row) => row[filter.column] === filter.value);
          } else if (filter.op === "not" && filter.operator === "is") {
            rows = rows.filter((row) => row[filter.column] !== filter.value);
          } else if (filter.op === "not" && filter.operator === "eq") {
            rows = rows.filter((row) => row[filter.column] !== filter.value);
          } else if (filter.op === "in") {
            const set = new Set(filter.values);
            rows = rows.filter((row) => set.has(row[filter.column]));
          }
        }

        if (state.orFilter && table === "profiles") {
          const match = state.orFilter.match(/ilike\.%([^%]*)%/);
          const needle = (match?.[1] ?? "").toLocaleLowerCase("vi");
          rows = rows.filter((row) =>
            [row.display_name, row.email, row.student_id]
              .filter(Boolean)
              .some((v) => String(v).toLocaleLowerCase("vi").includes(needle))
          );
        }

        for (let i = state.orders.length - 1; i >= 0; i--) {
          const { column, ascending } = state.orders[i];
          rows.sort((a, b) => {
            const cmp = String(a[column] ?? "").localeCompare(String(b[column] ?? ""));
            return ascending ? cmp : -cmp;
          });
        }

        const total = rows.length;
        if (state.rangeBounds) {
          const [from, to] = state.rangeBounds;
          const cappedTo = Math.min(to, from + serverRowCap - 1);
          rows = rows.slice(from, cappedTo + 1);
        }

        return {
          data: rows,
          count: state.countMode === "exact" ? total : undefined,
          error: null,
        };
      },
    };
    return builder;
  }

  return {
    queryLog,
    from(table) {
      return makeBuilder(table);
    },
  };
}

function makeSampleDataset(count = 60) {
  const roles = ["student", "organizer", "admin"];
  const profiles = [];
  const pendingRequests = [];
  for (let i = 0; i < count; i++) {
    const id = `user-${String(i + 1).padStart(3, "0")}`;
    const hasPending = i % 5 === 1;
    const isVerified = i % 5 === 0;
    const hasNoMssv = i % 5 === 2;
    const studentId = hasNoMssv ? null : `225112${String(i + 10).padStart(4, "0")}`;
    profiles.push({
      id,
      email: `${id}@ut.edu.vn`,
      display_name: `User ${i + 1}`,
      student_id: studentId,
      student_id_verified: isVerified,
      role: roles[i % roles.length],
      created_at: `2026-12-${String(1 + (i % 28)).padStart(2, "0")}T10:00:00Z`,
    });
    if (hasPending && studentId) {
      pendingRequests.push({
        id: `req-${i + 1}`,
        user_id: id,
        student_id: studentId,
        status: "PENDING",
        created_at: `2026-12-${String(1 + (i % 28)).padStart(2, "0")}T11:00:00Z`,
      });
    }
  }
  return { profiles, pendingRequests };
}

test("MSSV status reflects approval, a real pending request, absence, and unavailable data", () => {
  const { getStudentIdStatus } = loadAdminUsers();
  assert.equal(getStudentIdStatus({ student_id_verified: true, student_id: "12345678", pendingStudentRequestId: null }, true), "approved");
  assert.equal(getStudentIdStatus({ student_id_verified: false, student_id: "12345678", pendingStudentRequestId: "req-1" }, false), "pending");
  assert.equal(getStudentIdStatus({ student_id_verified: false, student_id: null, pendingStudentRequestId: null }, false), "none");
  assert.equal(getStudentIdStatus({ student_id_verified: false, student_id: "12345678", pendingStudentRequestId: null }, false), "unrequested");
  assert.equal(getStudentIdStatus({ student_id_verified: false, student_id: "12345678", pendingStudentRequestId: null }, true), "unavailable");
  assert.equal(getStudentIdStatus({ student_id_verified: false, student_id: null, pendingStudentRequestId: null }, true), "none");
});

test("role changes require confirmation for unknown actor, self, and admin transitions", () => {
  const { requiresRoleChangeConfirmation } = loadAdminUsers();
  assert.equal(requiresRoleChangeConfirmation(undefined, "target", "student", "organizer"), true);
  assert.equal(requiresRoleChangeConfirmation("actor", "actor", "admin", "student"), true);
  assert.equal(requiresRoleChangeConfirmation("actor", "target", "student", "admin"), true);
  assert.equal(requiresRoleChangeConfirmation("actor", "target", "admin", "organizer"), true);
  assert.equal(requiresRoleChangeConfirmation("actor", "target", "student", "organizer"), false);
});

test("sanitizePostgrestSearchTerm strips filter metacharacters safely", () => {
  const { sanitizePostgrestSearchTerm } = loadAdminUsers();
  assert.equal(sanitizePostgrestSearchTerm("  Nguyen,(Van)_%\\*  "), "Nguyen Van");
  assert.equal(sanitizePostgrestSearchTerm("2251120001"), "2251120001");
});

test("fetchAdminUsersPage paginates non-admin accounts with unverified first and pending first within each page", async () => {
  const { fetchAdminUsersPage } = loadAdminUsers();
  const { profiles, pendingRequests } = makeSampleDataset(60);
  const client = createFakeClient({ profiles, pendingRequests });

  const page0 = await fetchAdminUsersPage(client, {
    page: 0,
    pageSize: 25,
    roleFilter: "ALL",
    studentIdFilter: "ALL",
    searchQuery: "",
  });
  assert.equal(page0.totalCount, 40);
  assert.equal(page0.page, 0);
  assert.equal(page0.users.length, 25);
  assert.equal(page0.profileError, null);
  assert.equal(page0.requestsError, null);

  assert.ok(page0.users.some((user) => user.pendingStudentRequestId));
  assert.ok(page0.users.every((user, index, rows) => index === 0 || rows[index - 1].pendingStudentRequestId || !user.pendingStudentRequestId));

  const page2 = await fetchAdminUsersPage(client, {
    page: 2,
    pageSize: 25,
    roleFilter: "ALL",
    studentIdFilter: "ALL",
    searchQuery: "",
  });
  assert.equal(page2.page, 1);
  assert.equal(page2.users.length, 15);

  const page0Ids = new Set(page0.users.map((u) => u.id));
  for (const u of page2.users) {
    assert.equal(page0Ids.has(u.id), false, "pages must not overlap");
  }
  assert.ok([...page0.users, ...page2.users].every((user) => user.role !== "admin"));
  assert.ok(page0.users.every((user, index, rows) => index === 0 || !rows[index - 1].student_id_verified || user.student_id_verified));

  // Out-of-bounds page clamps back to last valid page
  const clamped = await fetchAdminUsersPage(client, {
    page: 9,
    pageSize: 25,
    roleFilter: "ALL",
    studentIdFilter: "ALL",
    searchQuery: "",
  });
  assert.equal(clamped.page, 1);
  assert.equal(clamped.users.length, 15);
});

test("admin role filter cannot query or count admin accounts", async () => {
  const { fetchAdminUsersPage } = loadAdminUsers();
  const client = createFakeClient({ profiles: makeSampleDataset(30).profiles });
  const result = await fetchAdminUsersPage(client, { page: 0, roleFilter: "admin", studentIdFilter: "ALL", searchQuery: "" });
  assert.deepEqual(result.users, []);
  assert.equal(result.totalCount, 0);
  assert.equal(client.queryLog.length, 0);
});

test("fetchAdminUsersPage pushes role, studentId, and sanitized search filters to server queries", async () => {
  const { fetchAdminUsersPage } = loadAdminUsers();
  const { profiles, pendingRequests } = makeSampleDataset(60);
  const client = createFakeClient({ profiles, pendingRequests });

  const approvedOrganizers = await fetchAdminUsersPage(client, {
    page: 0,
    pageSize: 25,
    roleFilter: "organizer",
    studentIdFilter: "APPROVED",
    searchQuery: "User (1)%",
  });
  assert.ok(approvedOrganizers.users.every((u) => u.role === "organizer" && u.student_id_verified));

  const profileQuery = client.queryLog.find((q) => q.table === "profiles");
  assert.ok(profileQuery.filters.some((f) => f.op === "eq" && f.column === "role" && f.value === "organizer"));
  assert.ok(profileQuery.filters.some((f) => f.op === "eq" && f.column === "student_id_verified" && f.value === true));
  assert.equal(profileQuery.orFilter, "display_name.ilike.%User 1%,email.ilike.%User 1%,student_id.ilike.%User 1%");
});

test("fetchAdminUsersPage handles PENDING filter across >1 page and server row caps", async () => {
  const { fetchAdminUsersPage } = loadAdminUsers();
  const { profiles, pendingRequests } = makeSampleDataset(140); // 28 pending rows
  const client = createFakeClient({ profiles, pendingRequests, serverRowCap: 10 });

  const page0 = await fetchAdminUsersPage(client, {
    page: 0,
    pageSize: 15,
    roleFilter: "ALL",
    studentIdFilter: "PENDING",
    searchQuery: "",
  });
  assert.equal(page0.totalCount, 19);
  assert.equal(page0.users.length, 15);
  assert.ok(page0.users.every((u) => Boolean(u.pendingStudentRequestId)));

  const page1 = await fetchAdminUsersPage(client, {
    page: 1,
    pageSize: 15,
    roleFilter: "ALL",
    studentIdFilter: "PENDING",
    searchQuery: "",
  });
  assert.equal(page1.totalCount, 19);
  assert.equal(page1.users.length, 4);
});

test("fetchAdminUsersPage filters UNREQUESTED profiles separately from missing MSSV and pending requests", async () => {
  const { fetchAdminUsersPage } = loadAdminUsers();
  const { profiles, pendingRequests } = makeSampleDataset(140);
  const client = createFakeClient({ profiles, pendingRequests, serverRowCap: 10 });

  const page = await fetchAdminUsersPage(client, {
    page: 0,
    pageSize: 15,
    roleFilter: "ALL",
    studentIdFilter: "UNREQUESTED",
    searchQuery: "",
  });

  assert.equal(page.totalCount, 38);
  assert.equal(page.users.length, 15);
  assert.ok(page.users.every((user) => user.student_id && !user.student_id_verified && !user.pendingStudentRequestId));
  assert.ok(client.queryLog.some((query) => query.table === "student_verification_requests"));
});

test("fetchAdminUsersPage handles profile errors and partial pending-request errors cleanly", async () => {
  const { fetchAdminUsersPage } = loadAdminUsers();
  const { profiles } = makeSampleDataset(10);

  const partialErrorClient = createFakeClient({
    profiles,
    requestsError: { message: "permission denied for student_verification_requests" },
  });
  const partial = await fetchAdminUsersPage(partialErrorClient, {
    page: 0,
    pageSize: 25,
    roleFilter: "ALL",
    studentIdFilter: "ALL",
    searchQuery: "",
  });
  assert.equal(partial.profileError, null);
  assert.match(partial.requestsError, /permission denied/);
  assert.equal(partial.users.length, 7);

  const fullErrorClient = createFakeClient({
    profilesError: { message: "FORBIDDEN" },
  });
  const failed = await fetchAdminUsersPage(fullErrorClient, {
    page: 0,
    pageSize: 25,
    roleFilter: "ALL",
    studentIdFilter: "ALL",
    searchQuery: "",
  });
  assert.equal(failed.profileError, "FORBIDDEN");
  assert.deepEqual(failed.users, []);
  assert.equal(failed.totalCount, 0);
});
