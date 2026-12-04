const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadPaged() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/supabasePaged.ts"),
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

function rows(start, count) {
  return Array.from({ length: count }, (_, i) => ({ id: start + i }));
}

test("fetchAllRows đọc hết các trang khi trang cuối chưa đầy", async () => {
  const { fetchAllRows } = loadPaged();
  const calls = [];
  const result = await fetchAllRows(async (from, to) => {
    calls.push([from, to]);
    if (from === 0) return { data: rows(0, 1000), error: null };
    if (from === 1000) return { data: rows(1000, 500), error: null };
    return { data: [], error: null };
  });

  assert.equal(result.error, null);
  assert.equal(result.data.length, 1500);
  assert.equal(result.data[1499].id, 1499);
  assert.deepEqual(calls, [
    [0, 999],
    [1000, 1999],
    [1500, 2499],
  ]);
});

test("fetchAllRows không cắt dữ liệu khi server giới hạn trang nhỏ hơn pageSize", async () => {
  const { fetchAllRows } = loadPaged();
  const serverCap = 500;
  const total = 1200;
  const calls = [];
  const result = await fetchAllRows(async (from, to) => {
    calls.push([from, to]);
    const remaining = Math.max(0, total - from);
    const count = Math.min(serverCap, to - from + 1, remaining);
    return { data: rows(from, count), error: null };
  });

  assert.equal(result.error, null);
  assert.equal(result.data.length, total);
  assert.equal(calls.length, 4);
});

test("fetchAllRows dừng khi có trang rỗng sau trang đầy", async () => {
  const { fetchAllRows } = loadPaged();
  let call = 0;
  const result = await fetchAllRows(async () => {
    call += 1;
    return call === 1 ? { data: rows(0, 1000), error: null } : { data: [], error: null };
  });

  assert.equal(result.error, null);
  assert.equal(result.data.length, 1000);
  assert.equal(call, 2);
});

test("fetchAllRows trả lỗi kèm dữ liệu đã đọc để caller hủy bỏ", async () => {
  const { fetchAllRows } = loadPaged();
  const result = await fetchAllRows(async (from) => {
    if (from === 0) return { data: rows(0, 1000), error: null };
    return { data: null, error: { message: "boom" } };
  });

  assert.deepEqual(result.error, { message: "boom" });
  assert.equal(result.data.length, 1000);
});

test("fetchAllRows tôn trọng pageSize tùy chỉnh", async () => {
  const { fetchAllRows } = loadPaged();
  const calls = [];
  const result = await fetchAllRows(async (from, to) => {
    calls.push([from, to]);
    if (from === 0) return { data: rows(0, 2), error: null };
    if (from === 2) return { data: rows(2, 1), error: null };
    return { data: [], error: null };
  }, 2);

  assert.equal(result.data.length, 3);
  assert.deepEqual(calls, [
    [0, 1],
    [2, 3],
    [3, 4],
  ]);
});
