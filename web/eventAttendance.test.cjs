const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadRoster() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/eventAttendance.ts"),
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

const registrations = [
  { user_id: "u1", student_id: "111", display_name: "Nguyễn A", email: "a@ut.edu.vn", registered_at: "2026-12-01T01:00:00Z" },
  { user_id: "u2", student_id: "222", display_name: "Trần B", email: "b@ut.edu.vn", registered_at: "2026-12-02T01:00:00Z" },
  { user_id: "u3", student_id: "333", display_name: "Lê C", email: "c@ut.edu.vn", registered_at: "2026-12-03T01:00:00Z" },
];
const attendance = [
  { user_id: "u1", checked_in_at: "2026-12-05T02:00:00Z", checked_in_by: "u1" },
  { user_id: "u2", checked_in_at: "2026-12-05T03:00:00Z", checked_in_by: "org1" },
  { user_id: "walk", checked_in_at: "2026-12-05T04:00:00Z", checked_in_by: "org1" },
];

test("mergeEventRoster gộp đăng ký + điểm danh và nhận diện người quét", () => {
  const { mergeEventRoster } = loadRoster();
  const roster = mergeEventRoster(registrations, attendance, { org1: "Admin Hùng" });
  assert.equal(roster.length, 4);
  const u1 = roster.find((e) => e.userId === "u1");
  const u2 = roster.find((e) => e.userId === "u2");
  const u3 = roster.find((e) => e.userId === "u3");
  const walk = roster.find((e) => e.userId === "walk");
  assert.equal(u1.checkedInByLabel, "Tự điểm danh");
  assert.equal(u2.checkedInByLabel, "Admin Hùng");
  assert.equal(u3.checkedIn, false);
  assert.equal(walk.registered, false);
  assert.equal(walk.checkedIn, true);
});

test("filterEventRoster lọc theo tab, tìm kiếm và sắp xếp", () => {
  const { mergeEventRoster, filterEventRoster } = loadRoster();
  const roster = mergeEventRoster(registrations, attendance);

  assert.deepEqual(
    filterEventRoster(roster, "registered", "").map((e) => e.userId),
    ["u3", "u2", "u1"]
  );
  assert.deepEqual(
    filterEventRoster(roster, "checked_in", "").map((e) => e.userId),
    ["walk", "u2", "u1"]
  );
  assert.deepEqual(
    filterEventRoster(roster, "not_checked_in", "").map((e) => e.userId),
    ["u3"]
  );
  assert.deepEqual(
    filterEventRoster(roster, "registered", "TRẦN").map((e) => e.userId),
    ["u2"]
  );
  assert.deepEqual(
    filterEventRoster(roster, "registered", "333").map((e) => e.userId),
    ["u3"]
  );
});

test("summarizeEventRoster tính số lượng và tỉ lệ điểm danh", () => {
  const { mergeEventRoster, summarizeEventRoster } = loadRoster();
  const summary = summarizeEventRoster(mergeEventRoster(registrations, attendance));
  assert.equal(summary.totalRegistered, 3);
  assert.equal(summary.totalCheckedIn, 3);
  assert.equal(summary.totalNotCheckedIn, 1);
  assert.equal(summary.checkInRate, 67);

  const empty = summarizeEventRoster(mergeEventRoster([], []));
  assert.deepEqual(empty, {
    totalRegistered: 0,
    totalCheckedIn: 0,
    totalNotCheckedIn: 0,
    checkInRate: 0,
  });
});
