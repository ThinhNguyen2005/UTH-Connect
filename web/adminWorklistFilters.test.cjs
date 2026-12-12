const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/utils/adminWorklistFilters.ts"), "utf8");
const code = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
}).outputText;
const moduleUnderTest = { exports: {} };
new Function("require", "module", "exports", code)(require, moduleUnderTest, moduleUnderTest.exports);
const { parseAdminUsersVerificationFilter, parseHousingModerationTab } = moduleUnderTest.exports;

test("users worklist accepts only the exact PENDING verification deep link", () => {
  assert.equal(parseAdminUsersVerificationFilter("?verification=PENDING"), "PENDING");
  assert.equal(parseAdminUsersVerificationFilter("?verification=pending"), "ALL");
  assert.equal(parseAdminUsersVerificationFilter("?verification=PENDING&verification=ALL"), "ALL");
  assert.equal(parseAdminUsersVerificationFilter("?verification=UNREQUESTED"), "ALL");
  assert.equal(parseAdminUsersVerificationFilter(""), "ALL");
});

test("housing moderation accepts only pending and reported tabs", () => {
  assert.equal(parseHousingModerationTab("?tab=pending"), "pending");
  assert.equal(parseHousingModerationTab("?tab=open"), "open");
  assert.equal(parseHousingModerationTab("?tab=all"), "all");
  assert.equal(parseHousingModerationTab("?tab=reported"), "reported");
  assert.equal(parseHousingModerationTab("?tab=reported&tab=pending"), "pending");
  assert.equal(parseHousingModerationTab(""), "pending");
});
