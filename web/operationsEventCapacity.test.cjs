const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/utils/operationsEventCapacity.ts"), "utf8");
const code = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
}).outputText;
const moduleUnderTest = { exports: {} };
new Function("require", "module", "exports", code)(require, moduleUnderTest, moduleUnderTest.exports);
const { getEventCapacityState, rankEventCapacities } = moduleUnderTest.exports;

function event(title, startAt, registered, capacity) {
  return {
    title,
    startAt,
    registered,
    capacity,
    capacityStatus: capacity === 0 ? "unlimited" : capacity === null ? "unknown" : "finite",
    occupancyPercent: null,
    remainingPlaces: null,
  };
}

test("capacity state preserves over-capacity values and treats zero capacity as unlimited", () => {
  assert.deepEqual(
    getEventCapacityState(event("Over", "2026-04-01T00:00:00Z", 12, 10)),
    { kind: "finite", registered: 12, capacity: 10, occupancyPercent: 120, remainingPlaces: -2 },
  );
  assert.deepEqual(
    getEventCapacityState(event("Unlimited", "2026-04-01T00:00:00Z", 3, 0)),
    { kind: "unlimited", registered: 3 },
  );
  assert.deepEqual(
    getEventCapacityState(event("Unlimited, count unavailable", "2026-04-01T00:00:00Z", null, 0)),
    { kind: "unlimited", registered: null },
  );
});

test("invalid count or capacity is unknown, not zero", () => {
  assert.deepEqual(
    getEventCapacityState(event("Missing", "2026-04-01T00:00:00Z", null, 10)),
    { kind: "unknown", registered: null },
  );
  assert.equal(getEventCapacityState(event("Negative", "2026-04-01T00:00:00Z", 3, -1)).kind, "unknown");
  assert.equal(getEventCapacityState(event("Fraction", "2026-04-01T00:00:00Z", 1.5, 10)).kind, "unknown");
});

test("ranks finite occupancy descending and places unlimited/unknown last with stable ties", () => {
  const events = [
    event("Half", "2026-04-02T00:00:00Z", 5, 10),
    event("Unlimited", "2026-04-01T00:00:00Z", 3, 0),
    event("Full first", "2026-04-03T00:00:00Z", 10, 10),
    event("Full second", "2026-04-03T00:00:00Z", 20, 20),
    event("Unknown", "2026-04-02T00:00:00Z", null, 5),
    event("Over", "2026-04-04T00:00:00Z", 12, 10),
  ];

  assert.deepEqual(
    rankEventCapacities(events).map(({ title }) => title),
    ["Over", "Full first", "Full second", "Half", "Unlimited", "Unknown"],
  );
});
