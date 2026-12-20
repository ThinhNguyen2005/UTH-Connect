const assert = require("node:assert/strict");
const fs = require("node:fs");
const Module = require("node:module");
const path = require("node:path");
const test = require("node:test");
const ts = require("typescript");

const sourcePath = path.join(__dirname, "src/utils/lostFound.ts");
const source = fs.readFileSync(sourcePath, "utf8");
const compiled = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;
const loaded = new Module(sourcePath, module);
loaded.filename = sourcePath;
loaded.paths = Module._nodeModulePaths(path.dirname(sourcePath));
const nativeRequire = loaded.require.bind(loaded);
loaded.require = (specifier) => specifier === "@/types/lostFound"
  ? { LOST_FOUND_CATEGORIES: ["STUDENT_CARD", "ELECTRONICS", "WALLET_PAPERS", "PERSONAL_ITEMS", "OTHER"], LOST_FOUND_KINDS: ["LOST", "FOUND"] }
  : nativeRequire(specifier);
loaded._compile(compiled, sourcePath);
const lostFound = loaded.exports;

const queryPath = path.join(__dirname, "src/features/lost-found/queries.ts");
const querySource = fs.readFileSync(queryPath, "utf8");
const queryCompiled = ts.transpileModule(querySource, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;
const queryModule = new Module(queryPath, module);
queryModule.filename = queryPath;
queryModule.paths = Module._nodeModulePaths(path.dirname(queryPath));
const queryRequire = queryModule.require.bind(queryModule);
queryModule.require = (specifier) => {
  if (specifier === "@/utils/lostFound") return lostFound;
  if (specifier === "@/utils/sessionCacheCoordinator") return { invalidateSessionCaches() {} };
  return queryRequire(specifier);
};
queryModule._compile(queryCompiled, queryPath);
const queries = queryModule.exports;

function mockClient(results) {
  const calls = [];
  const client = {
    calls,
    from(table) {
      const call = { table, filters: [], orders: [] };
      calls.push(call);
      const builder = {
        select(columns, options) { call.columns = columns; call.selectOptions = options; return this; },
        eq(column, value) { call.filters.push([column, value]); return this; },
        or(value) { call.or = value; return this; },
        order(column, options) { call.orders.push([column, options]); return this; },
        range(from, to) { call.range = [from, to]; return this; },
        delete() { call.operation = "delete"; return this; },
        update(values) { call.operation = "update"; call.values = values; return this; },
        maybeSingle() { return Promise.resolve(results.shift()); },
        then(resolve, reject) { return Promise.resolve(results.shift()).then(resolve, reject); },
      };
      return builder;
    },
    storage: { from() { return { remove: async (paths) => { calls.push({ operation: "remove", paths }); } }; } },
  };
  return client;
}

test("Lost & Found draft validation rejects malformed values and accepts valid entries", () => {
  const valid = {
    title: "Thẻ sinh viên",
    description: "",
    kind: "LOST",
    category: "STUDENT_CARD",
    location: "Thư viện",
    date: "2026-12-19",
    contact_name: "Minh",
    contact_phone: "0901234567",
  };
  assert.equal(lostFound.validateLostFoundDraft(valid), null);
  assert.match(lostFound.validateLostFoundDraft({ ...valid, date: "2026-02-30" }), /Ngày xảy ra/);
  assert.match(lostFound.validateLostFoundDraft({ ...valid, kind: "OTHER" }), /không hợp lệ/);
  assert.match(lostFound.validateLostFoundDraft({ ...valid, contact_phone: "123" }), /Số điện thoại/);
});

test("Lost & Found image validation and cleanup URL parser stay bounded", () => {
  assert.equal(lostFound.isLostFoundImage({ type: "image/png", size: 128 }), true);
  assert.equal(lostFound.isLostFoundImage({ type: "image/svg+xml", size: 128 }), false);
  assert.equal(lostFound.isLostFoundImage({ type: "image/jpeg", size: 5 * 1024 * 1024 + 1 }), false);
  const base = "https://project.supabase.co";
  const owner = "11111111-1111-4111-8111-111111111111";
  const file = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa.jpg";
  const valid = `${base}/storage/v1/object/public/lost-found/items/${owner}/${file}`;
  assert.equal(lostFound.lostFoundStoragePath(valid, base), `items/${owner}/${file}`);
  assert.equal(lostFound.lostFoundStoragePath(valid.replace("project.supabase.co", "other.supabase.co"), base), null);
  assert.equal(lostFound.lostFoundStoragePath(`${base}/storage/v1/object/public/lost-found/items/${owner}/../${file}`, base), null);
  assert.equal(lostFound.lostFoundStoragePath(`${valid}?token=elsewhere`, base), null);
});

test("Lost & Found search sanitization strips PostgREST grammar delimiters", () => {
  assert.equal(lostFound.sanitizeLostFoundSearch("ví,(đỏ)\nabc"), "ví  đỏ  abc");
  assert.equal(lostFound.sanitizeLostFoundSearch("x".repeat(150)).length, 100);
});

test("Lost & Found paging filters visible posts and preserves stable page ordering", async () => {
  const row = { id: "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", is_hidden: false };
  const client = mockClient([
    { data: null, count: null, error: { code: "42703", message: "column lost_found_items.is_hidden does not exist" } },
    { data: [row], count: 1, error: null },
  ]);
  const result = await queries.fetchLostFoundPage(client, { page: 1 });
  assert.equal(result.items[0].is_hidden, false);
  assert.equal(client.calls.length, 2);
  assert.deepEqual(client.calls[0].filters, [["is_hidden", false]]);
  assert.equal(client.calls[1].columns.includes("is_hidden"), false);
  assert.deepEqual(client.calls[1].orders, [["created_at", { ascending: false }], ["id", { ascending: true }]]);
  assert.deepEqual(client.calls[1].range, [25, 49]);
});

test("student Lost & Found market query omits free-text descriptions", async () => {
  const client = mockClient([{ data: [], count: 0, error: null }]);
  await queries.fetchLostFoundPage(client, { page: 0, includeDescription: false });
  assert.equal(client.calls[0].columns.includes("description"), false);
  assert.equal(client.calls[0].columns.includes("contact_phone"), false);
  assert.equal(client.calls[0].columns.includes("user_id"), false);
  assert.equal(client.calls[0].columns.includes("is_hidden"), false);
  assert.deepEqual(client.calls[0].filters, [["is_hidden", false]]);
});

test("Lost & Found paging does not use the old-schema fallback for permission failures", async () => {
  const client = mockClient([{ data: null, count: null, error: { code: "42501", message: "permission denied for is_hidden" } }]);
  await assert.rejects(queries.fetchLostFoundPage(client, { page: 0 }), /Không tải được danh sách/);
  assert.equal(client.calls.length, 1);
});

test("Lost & Found moderation returns only the updated row fields", async () => {
  const client = mockClient([{ data: { id: "item-1", is_hidden: true }, error: null }]);
  const result = await queries.moderateLostFoundItem(client, "item-1", { is_hidden: true });
  assert.deepEqual(result, { id: "item-1", is_hidden: true });
  assert.equal(client.calls[0].operation, "update");
  assert.deepEqual(client.calls[0].values, { is_hidden: true });
  assert.equal(client.calls[0].columns, "id,is_hidden");
  assert.deepEqual(client.calls[0].filters, [["id", "item-1"]]);
});

test("Lost & Found delete with no returned row does not clean up storage", async () => {
  const client = mockClient([{ data: null, error: null }]);
  await assert.rejects(queries.deleteLostFoundItem(client, "missing", "https://project.supabase.co"), /Không xóa được/);
  assert.equal(client.calls.some((call) => call.operation === "remove"), false);
});
