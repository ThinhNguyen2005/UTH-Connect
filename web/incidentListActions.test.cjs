const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const ts = require("typescript");
const source = fs.readFileSync(`${__dirname}/src/utils/incidentListActions.ts`, "utf8");
const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText;
const mod = { exports: {} };
new Function("module", "exports", code)(mod, mod.exports);
const { acceptSelectedIncidents, isEligibleDuplicateOriginal } = mod.exports;

test("only non-duplicate reports are eligible as originals", () => {
  assert.equal(isEligibleDuplicateOriginal({ status: "DUPLICATE" }), false);
  assert.equal(isEligibleDuplicateOriginal({ status: "SUBMITTED" }), true);
  assert.equal(isEligibleDuplicateOriginal({ status: "RESOLVED" }), true);
});

test("bulk acceptance skips other statuses and reports failures individually", async () => {
  const rows = [
    { id: "a", code: "A", status: "SUBMITTED", row_version: 3 },
    { id: "b", code: "B", status: "SUBMITTED", row_version: 5 },
    { id: "c", code: "C", status: "SUBMITTED", row_version: 7 },
    { id: "d", code: "D", status: "IN_PROGRESS", row_version: 1 },
  ];
  const calls = [];
  const result = await acceptSelectedIncidents(rows, ["a", "b", "c", "d"], async (item) => {
    calls.push([item.id, item.row_version]);
    if (item.id === "c") throw new Error("network");
    return { error: item.id === "b" ? new Error("conflict") : null };
  });
  assert.deepEqual(calls, [["a", 3], ["b", 5], ["c", 7]]);
  assert.deepEqual(result, { succeeded: 1, failed: ["B", "C"] });
  const duplicateCalls = [];
  await acceptSelectedIncidents(rows, ["a", "b"], async (item) => {
    duplicateCalls.push(item.id);
    return { error: null };
  }, "a");
  assert.deepEqual(duplicateCalls, ["b"], "the original must never be marked as its own duplicate");
});

test("contact review accepts phone formats and Zalo links while flagging malformed values", () => {
  const bookSource = fs.readFileSync(`${__dirname}/src/utils/bookAdmin.ts`, "utf8");
  const bookCode = ts.transpileModule(bookSource, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText;
  const bookMod = { exports: {} };
  new Function("module", "exports", bookCode)(bookMod, bookMod.exports);
  const { needsContactReview } = bookMod.exports;
  assert.equal(needsContactReview("0976 546 240"), false);
  assert.equal(needsContactReview("+84 976 546 240"), false);
  assert.equal(needsContactReview("https://zalo.me/example"), false);
  assert.equal(needsContactReview("1234567890"), true);
  assert.equal(needsContactReview("097654624"), true);
});

test("sold KPI and sold filter consistently exclude hidden listings", () => {
  const bookSource = fs.readFileSync(`${__dirname}/src/utils/bookAdmin.ts`, "utf8");
  const bookCode = ts.transpileModule(bookSource, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText;
  const bookMod = { exports: {} };
  new Function("module", "exports", bookCode)(bookMod, bookMod.exports);
  const { getBookStats, bookMatchesStatus } = bookMod.exports;
  const hidden = { status: "SOLD", is_hidden: true, deal_type: "SALE" };
  const visible = { status: "SOLD", is_hidden: false, deal_type: "SALE" };
  assert.equal(getBookStats([hidden]).sold, 0);
  assert.equal(bookMatchesStatus(hidden, "SOLD"), false);
  assert.equal(bookMatchesStatus(hidden, "HIDDEN"), true);
  assert.equal(getBookStats([hidden, visible]).sold, 1);
  assert.deepEqual([hidden, visible].filter((item) => bookMatchesStatus(item, "SOLD")), [visible]);
});
