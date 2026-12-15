const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadEventDateTime() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/eventDateTime.ts"),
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

test("formatVnDateTime định dạng dd/MM/yyyy · HH:mm chuẩn 24h", () => {
  const { formatVnDateTime } = loadEventDateTime();
  assert.equal(formatVnDateTime("2026-12-08T15:05"), "08/12/2026 · 15:05");
  assert.equal(formatVnDateTime("2026-01-05T08:00"), "05/01/2026 · 08:00");
  assert.equal(formatVnDateTime(""), "");
  assert.equal(formatVnDateTime("2026-02-31T10:00"), "");
});

test("getDefaultEventDateRange luôn tạo mốc bắt đầu ở tương lai và kết thúc +2 giờ", () => {
  const { getDefaultEventDateRange, parseLocalDateTimeValue } =
    loadEventDateTime();
  const now = new Date(2026, 11, 8, 14, 5, 0, 0);
  const { startAt, endAt } = getDefaultEventDateRange(now);
  assert.equal(startAt, "2026-12-08T15:15");
  assert.equal(endAt, "2026-12-08T17:15");

  const startMs = parseLocalDateTimeValue(startAt).getTime();
  const endMs = parseLocalDateTimeValue(endAt).getTime();
  assert.ok(startMs > now.getTime());
  assert.equal(endMs - startMs, 120 * 60_000);
});

test("shiftEndAfterStart tự dời giờ kết thúc theo thời lượng cũ khi giờ bắt đầu vượt quá", () => {
  const { shiftEndAfterStart } = loadEventDateTime();
  // Đã chọn 14:00 -> 15:30 (90 phút), dời bắt đầu sang 16:00 -> kết thúc tự thành 17:30
  assert.equal(
    shiftEndAfterStart("2026-12-08T16:00", "2026-12-08T14:00", "2026-12-08T15:30"),
    "2026-12-08T17:30"
  );
  // Nếu kết thúc vẫn sau giờ bắt đầu mới thì giữ nguyên
  assert.equal(
    shiftEndAfterStart("2026-12-08T14:30", "2026-12-08T14:00", "2026-12-08T18:00"),
    "2026-12-08T18:00"
  );
});

test("isDateDayDisabled và isTimeOptionDisabled chặn ngày/giờ quá khứ và vượt mốc max", () => {
  const { isDateDayDisabled, isTimeOptionDisabled, clampDateTimeToBounds } =
    loadEventDateTime();
  const min = "2026-12-08T14:10";
  const max = "2026-12-10T16:00";

  assert.equal(isDateDayDisabled(2026, 11, 7, min, max), true);
  assert.equal(isDateDayDisabled(2026, 11, 8, min, max), false);
  assert.equal(isDateDayDisabled(2026, 11, 10, min, max), false);
  assert.equal(isDateDayDisabled(2026, 11, 11, min, max), true);

  assert.equal(isTimeOptionDisabled("2026-12-08", 14, 5, min, max), true);
  assert.equal(isTimeOptionDisabled("2026-12-08", 14, 10, min, max), false);
  assert.equal(isTimeOptionDisabled("2026-12-10", 16, 5, min, max), true);
  assert.equal(isTimeOptionDisabled("2026-12-10", 16, 0, min, max), false);

  assert.equal(clampDateTimeToBounds("2026-12-08T10:00", min, max), min);
  assert.equal(clampDateTimeToBounds("2026-12-11T10:00", min, max), max);
});
