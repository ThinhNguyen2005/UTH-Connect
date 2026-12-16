import assert from "node:assert/strict";
import test from "node:test";
import {
  getOperationsPeriodWindows,
  loadOperationsDashboardWithClient,
} from "./src/utils/operationsDashboardCore.ts";

function createClient({
  admin = true,
  failCall = () => false,
  reportCounts = [0, 1, 2, 3],
  events = [],
  timestamps = [],
} = {}) {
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
        gt(column, value) {
          call.filters.push([column, ">", value]);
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
          call.orders = [...(call.orders || []), [column, options]];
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
          const reportFilter = call.filters.find(([column, operator]) => column === "report_count" && operator === ">");
          const count = reportFilter
            ? reportCounts.filter((value) => value > reportFilter[2]).length
            : 3;
          const eventRows = call.table === "events" && call.column.includes("current_registered");
          const response = call.options
            ? { count, error: null, data: call.options.head ? null : timestamps.map(t => ({ [call.column]: t })) }
            : eventRows
              ? { data: events, error: null }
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
  assert.equal(snapshot.queues.find((queue) => queue.id === "verification").href, "/admin/users?verification=PENDING");
  assert.equal(snapshot.queues.find((queue) => queue.id === "incidents").href, "/admin/incidents?status=OPEN");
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
  assert.deepEqual(registrationCalls.map(call => call.column).sort(), ["event_id", "registered_at"]);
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
  assert.deepEqual(oldest.orders, [["created_at", { ascending: true }]]);
  assert.equal(oldest.limit, 1);
  assert.equal(snapshot.accountVerification.oldestPendingAt.status, "available");
  assert.equal(snapshot.accountVerification.eligibleStudents.value, 3);
  assert.deepEqual(snapshot.accountVerification.verifiedStudents, { status: "available", value: 3 });
});

test("reported housing count includes one, two, and three-or-more reports, matching the worklist", async () => {
  const reportCounts = [0, 1, 1, 2, 3, 5, 8];
  const client = createClient({ reportCounts });
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  const reportQueue = snapshot.queues.find((queue) => queue.id === "housing-reports");
  const reportQuery = client.calls.find((call) =>
    call.table === "housing_posts" && call.filters.some(([column]) => column === "report_count"),
  );
  assert.deepEqual(reportQuery.filters.find(([column]) => column === "report_count"), ["report_count", ">", 0]);
  assert.equal(reportQueue.count, 6);
  assert.equal(reportQueue.status, "available");
});

test("reported housing query failure remains unavailable instead of becoming zero", async () => {
  const client = createClient({
    failCall: (call) => call.table === "housing_posts" && call.filters.some(([column]) => column === "report_count"),
  });
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  const reportQueue = snapshot.queues.find((queue) => queue.id === "housing-reports");
  assert.equal(reportQueue.status, "error");
  assert.equal(reportQueue.count, null);
});

test("upcoming event capacity handles finite, unlimited, and over-capacity values without clamping", async () => {
  const client = createClient({
    events: [
      { id: "a", title: "Almost full", start_at: "2026-03-10T02:00:00Z", current_registered: 8, max_participants: 10 },
      { id: "b", title: "Over capacity", start_at: "2026-03-11T02:00:00Z", current_registered: 12, max_participants: 10 },
      { id: "c", title: "Unlimited", start_at: "2026-03-12T02:00:00Z", current_registered: 3, max_participants: 0 },
      { id: "d", title: "Invalid capacity", start_at: "2026-03-13T02:00:00Z", current_registered: 4, max_participants: -1 },
      { id: "e", title: "Invalid registration count", start_at: "2026-03-14T02:00:00Z", current_registered: -2, max_participants: 10 },
    ],
  });
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  assert.deepEqual(snapshot.eventCapacity, {
    status: "available",
    events: [
      { title: "Almost full", startAt: "2026-03-10T02:00:00Z", registered: 8, capacity: 10, capacityStatus: "finite", occupancyPercent: 80, remainingPlaces: 2 },
      { title: "Over capacity", startAt: "2026-03-11T02:00:00Z", registered: 12, capacity: 10, capacityStatus: "finite", occupancyPercent: 120, remainingPlaces: -2 },
      { title: "Unlimited", startAt: "2026-03-12T02:00:00Z", registered: 3, capacity: 0, capacityStatus: "unlimited", occupancyPercent: null, remainingPlaces: null },
      { title: "Invalid capacity", startAt: "2026-03-13T02:00:00Z", registered: 4, capacity: null, capacityStatus: "unknown", occupancyPercent: null, remainingPlaces: null },
      { title: "Invalid registration count", startAt: "2026-03-14T02:00:00Z", registered: null, capacity: 10, capacityStatus: "unknown", occupancyPercent: null, remainingPlaces: null },
    ],
  });
  assert.equal("id" in snapshot.eventCapacity.events[0], false);
});

test("capacity query is bounded to eight published future events and excludes attendance claims", async () => {
  const client = createClient();
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );
  const capacityQuery = client.calls.find((call) =>
    call.table === "events" && call.column.includes("current_registered"),
  );

  assert.deepEqual(capacityQuery.filters[0], ["status", "PUBLISHED"]);
  assert.equal(capacityQuery.filters[1][0], "start_at");
  assert.equal(capacityQuery.filters[1][1], ">=");
  assert.ok(Number.isFinite(Date.parse(capacityQuery.filters[1][2])));
  assert.deepEqual(capacityQuery.orders, [
    ["start_at", { ascending: true }],
    ["id", { ascending: true }],
  ]);
  assert.equal(capacityQuery.column, "title,start_at,current_registered,max_participants");
  assert.equal(capacityQuery.limit, 8);
  assert.equal("attendance" in snapshot.eventCapacity, false);
});

test("capacity query failures stay independent and unavailable", async () => {
  const client = createClient({
    failCall: (call) => call.table === "events" && call.column.includes("current_registered"),
  });
  const snapshot = await loadOperationsDashboardWithClient(
    { from: "2026-03-02", to: "2026-03-08" },
    client,
  );

  assert.deepEqual(snapshot.eventCapacity, { status: "error" });
  assert.deepEqual(snapshot.metrics.accounts, { status: "available", value: 3 });
});

test("activity respects Vietnamese midnight and hides incomplete series", async () => {
  const range = { from: "2026-03-02", to: "2026-03-04" };
  const timestamps = ["2026-03-01T17:00:00Z", "2026-03-02T16:59:59Z", "2026-03-02T17:00:00Z"];
  const full = await loadOperationsDashboardWithClient(range, createClient({ timestamps }));
  assert.deepEqual(full.activity.activeRegistrations.current.daily, [2, 1, 0]);
  const partial = await loadOperationsDashboardWithClient(range, createClient({ timestamps: timestamps.slice(1) }));
  assert.deepEqual(partial.activity.newAccounts.current, { status: "available", value: 3 });
});
