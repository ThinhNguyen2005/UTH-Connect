const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/utils/operationsDateRange.ts"), "utf8");
const code = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
}).outputText;
const moduleUnderTest = { exports: {} };
new Function("require", "module", "exports", code)(require, moduleUnderTest, moduleUnderTest.exports);

const {
  getBusinessCalendarDate,
  isValidOperationsDateRange,
  operationsRangeForDays,
  shiftCalendarDate,
} = moduleUnderTest.exports;

test("operations day boundaries use the Ho Chi Minh business date", () => {
  assert.equal(getBusinessCalendarDate(new Date("2026-12-12T16:59:00.000Z")), "2026-12-12");
  assert.equal(getBusinessCalendarDate(new Date("2026-12-12T17:00:00.000Z")), "2026-12-13");
});

test("preset ranges include today and the requested number of calendar days", () => {
  const today = new Date("2024-03-01T17:00:00.000Z");
  assert.deepEqual(operationsRangeForDays(7, today), { from: "2024-02-25", to: "2024-03-02" });
  assert.deepEqual(operationsRangeForDays(30, today), { from: "2024-02-02", to: "2024-03-02" });
  assert.deepEqual(operationsRangeForDays(90, today), { from: "2023-12-04", to: "2024-03-02" });
  assert.equal(shiftCalendarDate("2024-02-29", 1), "2024-03-01");
});

test("custom date ranges reject invalid dates and reversed boundaries", () => {
  assert.equal(isValidOperationsDateRange("2024-02-29", "2024-03-01"), true);
  assert.equal(isValidOperationsDateRange("2023-02-29", "2023-03-01"), false);
  assert.equal(isValidOperationsDateRange("2024-03-02", "2024-03-01"), false);
  assert.throws(() => operationsRangeForDays(0, new Date("2024-01-01T00:00:00.000Z")), RangeError);
});
