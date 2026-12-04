const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadEventTime() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/eventTime.ts"),
    "utf8"
  );
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(require, mod, mod.exports);
  return mod.exports;
}

const start = Date.UTC(2026, 11, 4, 2, 0);
const end = Date.UTC(2026, 11, 4, 4, 0);

test("getEffectiveEventStatus tự chuyển trạng thái theo giờ", () => {
  const { getEffectiveEventStatus } = loadEventTime();
  assert.equal(
    getEffectiveEventStatus("PUBLISHED", start, end, start - 1),
    "PUBLISHED"
  );
  assert.equal(
    getEffectiveEventStatus("PUBLISHED", start, end, start),
    "HAPPENING"
  );
  assert.equal(
    getEffectiveEventStatus("HAPPENING", start, end, end - 1),
    "HAPPENING"
  );
  assert.equal(
    getEffectiveEventStatus("HAPPENING", start, end, end),
    "COMPLETED"
  );
});

test("getEffectiveEventStatus giữ nguyên nháp, hủy và kết thúc thủ công", () => {
  const { getEffectiveEventStatus } = loadEventTime();
  assert.equal(getEffectiveEventStatus("DRAFT", start, end, start - 1), "DRAFT");
  assert.equal(
    getEffectiveEventStatus("CANCELLED", start, end, start),
    "CANCELLED"
  );
  assert.equal(
    getEffectiveEventStatus("COMPLETED", start, end, start - 1),
    "COMPLETED"
  );
});

test("getRegistrationEndsAt mặc định là giờ bắt đầu", () => {
  const { getRegistrationEndsAt } = loadEventTime();
  assert.equal(getRegistrationEndsAt(null, start), start);
  assert.equal(getRegistrationEndsAt("", start), start);
  assert.equal(getRegistrationEndsAt(start - 86_400_000, start), start - 86_400_000);
});

test("getCheckInWindow mở trước 30 phút và đóng sau giờ bắt đầu 30 phút", () => {
  const { getCheckInWindow } = loadEventTime();
  assert.deepEqual(getCheckInWindow(start), {
    from: start - 30 * 60 * 1000,
    to: start + 30 * 60 * 1000,
  });
  assert.equal(getCheckInWindow(Number.NaN), null);
});

