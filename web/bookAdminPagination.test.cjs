const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/utils/bookAdminPagination.ts"), "utf8");
const code = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
}).outputText;
const moduleUnderTest = { exports: {} };
new Function("require", "module", "exports", code)(require, moduleUnderTest, moduleUnderTest.exports);
const { getBookPageRange } = moduleUnderTest.exports;

test("book admin requests bounded, non-overlapping pages across the result set", () => {
  const first = getBookPageRange(0, 25);
  const second = getBookPageRange(1, 25);
  const last = getBookPageRange(2, 25);

  assert.deepEqual(first, { from: 0, to: 24 });
  assert.deepEqual(second, { from: 25, to: 49 });
  assert.deepEqual(last, { from: 50, to: 74 });
  assert.equal(second.from, first.to + 1);
  assert.equal(last.from, second.to + 1);
});

test("admin books applies exact-count server pagination and keeps profile fields page-scoped", () => {
  const page = fs.readFileSync(path.join(__dirname, "src/app/admin/books/page.tsx"), "utf8");
  assert.match(page, /profiles:owner_user_id\(display_name, student_id\)/);
  assert.match(page, /matched_owner:owner_user_id\(student_id\)/);
  assert.match(page, /\{ count: "exact" \}/);
  assert.match(page, /\.range\(from, to\)/);
  assert.doesNotMatch(page, /fetchAllRows|email/);
});
