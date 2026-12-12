import assert from "node:assert/strict";
import test from "node:test";
import {
  getOperationsPeriodWindows,
  loadOperationsDashboardWithClient,
} from "./src/utils/operationsDashboardCore.ts";

function createClient({ admin = true, failCall = () => false } = {}) {
  const calls = [];
  let queryIndex = 0;
  const client = {
    calls,
    rpc: async () => ({ data: admin, error: null }),
    from(table) {
      const call = { table, filters: [] };
      calls.push(call);
      const builder = {
        select(column, options) {
          call.column = column;
          call.options = options;
          return builder;
        },
        eq(column, value) {
          call.filters.push([column, value]);
          return builder;
        },
        gte(column, value) {
          call.filters.push([column, ">=", value]);
          return builder;
        },
        lt(column, value) {
          call.filters.push([column, "<", value]);
          return builder;
        },
        in(column, values) {
          call.filters.push([column, values]);
          return builder;
        },
        order(column, options) {
          call.order = [column, options];
          return builder;
        },
        limit(value) {
          call.limit = value;
          return builder;
        },
        then(resolve, reject) {
          const index = queryIndex++;
          if (failCall(call, index)) {
            return Promise.reject(new Error("network unavailable")).then(resolve, reject);
          }
          const response = call.options
            ? { count: 3, error: null }
            : { data: [{ created_at: "2026-03-04T02:00:00.000Z" }], error: null };
          return Promise.resolve(response).then(resolve, reject);
        },
      };
      return { select: builder.select };
    },
  };
  return client;
}

test("HCM date windows use start-inclusive/end-exclusive UTC bounds and equal previous duration", () => {
  assert.deepEqual(
    getOperationsPeriodWindows({ from: "2026-03-02", to: "2026-03-08" }),
    {
      current: {
        from: "2026-03-01T17:00:00.000Z",
        toExclusive: "2026-03-08T17:00:00.000Z",
      },
      previous: {
        from: "2026-02-22T17:00:00.000Z",
        toExclusive: "2026-03-01T17:00:00.000Z",
      },
    },
  );
});

test("a query rejection marks only its own result unavailable", async () => {
  const client = createClient({ failCall: (_call, index) => index === 0 });
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  assert.equal(snapshot.authorization, "admin");
  assert.deepEqual(snapshot.metrics.accounts, { status: "error" });
  assert.deepEqual(snapshot.metrics.pendingVerification, { status: "available", value: 3 });
  assert.deepEqual(snapshot.queues[0].count, 3);
});

test("non-admin sessions are denied before dashboard table queries", async () => {
  const client = createClient({ admin: false });
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  assert.equal(snapshot.authorization, "denied");
  assert.equal(client.calls.length, 0);
  assert.deepEqual(snapshot.metrics.accounts, { status: "error" });
});

test("admin check failures are unavailable and do not query tables", async () => {
  const client = createClient();
  client.rpc = async () => { throw new Error("network unavailable"); };
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  assert.equal(snapshot.authorization, "unavailable");
  assert.equal(client.calls.length, 0);
});

test("registration period count uses a valid key projection and active status filter", async () => {
  const client = createClient();
  await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  const registrationCalls = client.calls.filter((call) => call.table === "registrations");
  assert.equal(registrationCalls.length, 2);
  assert.ok(registrationCalls.every((call) => call.column === "event_id"));
  assert.ok(registrationCalls.every((call) => call.filters.some(([column, value]) => column === "status" && value === "REGISTERED")));
});

test("oldest pending verification is bounded to one timestamp field", async () => {
  const client = createClient();
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  const oldest = client.calls.find((call) =>
    call.table === "student_verification_requests" && call.column === "created_at",
  );
  assert.deepEqual(oldest.order, ["created_at", { ascending: true }]);
  assert.equal(oldest.limit, 1);
  assert.equal(snapshot.accountVerification.oldestPendingAt.status, "available");
  assert.equal(snapshot.accountVerification.eligibleStudents.value, 3);
  assert.deepEqual(snapshot.accountVerification.verifiedStudents, { status: "available", value: 3 });
});
