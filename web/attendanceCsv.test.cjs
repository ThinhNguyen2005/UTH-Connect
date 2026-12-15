const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadCsv() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/attendanceCsv.ts"),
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

test("escapeCsvCell chặn formula injection và escape dấu nháy", () => {
  const { escapeCsvCell } = loadCsv();
  assert.equal(escapeCsvCell("=1+1"), '"\'=1+1"');
  assert.equal(escapeCsvCell('Tên "A"'), '"Tên ""A"""');
  assert.equal(escapeCsvCell(null), '""');
});

test("buildAttendanceCsv gộp điểm danh theo user_id", () => {
  const { buildAttendanceCsv } = loadCsv();
  const csv = buildAttendanceCsv({
    eventTitle: "Hội thảo UTH",
    exportedAt: "03/12/2026 10:00",
    registrations: [
      { user_id: "u1", student_id: "123456", display_name: "Nguyễn A", email: "a@ut.edu.vn" },
      { user_id: "u2", student_id: "654321", display_name: "Trần B", email: "b@ut.edu.vn" },
    ],
    attendance: [
      { user_id: "u1", checked_in_at: "2026-12-03T03:00:00Z", checked_in_by: "admin" },
    ],
  });

  assert.equal(csv.charCodeAt(0) === 0xfeff, false);
  const lines = csv.split("\r\n");
  assert.equal(lines[0], '"Sự kiện","Hội thảo UTH"');
  assert.equal(lines[1], '"Thời gian xuất báo cáo","03/12/2026 10:00"');
  assert.ok(lines.find((l) => l.startsWith('"123456"')).includes('"Đã điểm danh"'));
  assert.ok(lines.find((l) => l.startsWith('"654321"')).includes('"Chưa điểm danh"'));
});
