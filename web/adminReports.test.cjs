const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");

function load(file, mocks = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, file), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(name => Object.hasOwn(mocks, name) ? mocks[name] : require(name), mod, mod.exports);
  return mod.exports;
}
const reports = load("src/utils/adminReports.ts", { "./attendanceCsv": load("src/utils/attendanceCsv.ts") });
function client(results) {
  const queries = [];
  return { queries, from(table) {
    const q = { table, filters: [], select(value) { this.columns = value; return this; }, order() { return this; }, returns() { return this; }, eq(...args) { this.filters.push(args); return this; }, then(resolve, reject) { return Promise.resolve(results[table] ?? { data: [], error: null }).then(resolve, reject); } };
    queries.push(q); return q;
  } };
}

test("every report rejects database errors instead of reporting an empty success", async () => {
  for (const [fn, table, args] of [
    ["buildAttendanceReport", "registrations", ["event-a", []]],
    ["buildAttendanceReport", "attendance", ["event-a", []]],
    ["buildEventsReport", "events", []], ["buildUsersReport", "profiles", []],
    ["buildHousingReport", "housing_posts", []], ["buildBooksReport", "book_listings", []],
    ["loadReportEvents", "events", []],
  ]) {
    const failure = { message: "denied" };
    await assert.rejects(reports[fn](client({ [table]: { data: null, error: failure } }), ...args), error => error === failure);
  }
});

test("attendance export scopes both queries and preserves checked-in and absent students", async () => {
  const db = client({
    registrations: { data: [{ user_id: "one", display_name: "=formula", student_id: "001" }, { user_id: "two", student_id: "002" }], error: null },
    attendance: { data: [{ user_id: "one", checked_in_at: "2026-12-07T03:00:00Z", checked_in_by: "operator" }], error: null },
  });
  const result = await reports.buildAttendanceReport(db, "event-a", [{ id: "event-a", title: "Demo" }]);
  assert.equal(result.filename, "attendance-event-a.csv");
  assert.ok(db.queries.every(q => JSON.stringify(q.filters) === JSON.stringify([["event_id", "event-a"]])));
  assert.match(result.csv, /"'\=formula"/);
  assert.match(result.csv, /Đã điểm danh/); assert.match(result.csv, /Chưa điểm danh/);
  assert.match(result.csv, /Asia\/Ho_Chi_Minh/); assert.match(result.csv, /operator/);
});

test("profile export uses the actual display_name and faculty schema fields", async () => {
  const db = client({ profiles: { data: [{ id: "one", display_name: "Name", faculty: "Faculty", role: "lecturer", student_id_verified: true }], error: null } });
  const result = await reports.buildUsersReport(db);
  assert.match(result.csv, /"Name","lecturer"/); assert.match(result.csv, /"Faculty"/);
  assert.doesNotMatch(db.queries[0].columns, /full_name|department/);
  assert.match(result.message, /1 tài khoản/);
});

test("event, housing and book exports retain their row values and filenames", async () => {
  const fixtures = [
    ["buildEventsReport", "events", { id: "event-a", title: "Demo", start_at: "2026-12-07T03:00:00Z", end_at: "2026-12-07T04:00:00Z", current_registered: 2, max_participants: 10, points: 5, status: "PUBLISHED" }, "events-report-", /"2","10","5","PUBLISHED"/],
    ["buildHousingReport", "housing_posts", { id: "housing-a", title: "Room", monthly_rent_vnd: 2500000, status: "OPEN" }, "housing-report-", /"2500000"/],
    ["buildBooksReport", "book_listings", { id: "book-a", title: "Book", price_vnd: 0, deal_type: "EXCHANGE", status: "AVAILABLE" }, "books-report-", /"0","EXCHANGE"/],
  ];
  for (const [fn, table, row, prefix, pattern] of fixtures) {
    const result = await reports[fn](client({ [table]: { data: [row], error: null } }));
    assert.ok(result.filename.startsWith(prefix)); assert.match(result.csv, pattern);
    assert.match(result.csv, new RegExp(row.id)); assert.match(result.message, /1 /);
  }
});

test("events and books exports request exactly their consumed columns", async () => {
  const db = client({});
  await reports.loadReportEvents(db);
  await reports.buildBooksReport(db);
  assert.equal(db.queries[0].columns, "id, title, campus, location, start_at, end_at, current_registered, max_participants, points, status, organizer_name");
  assert.equal(db.queries[1].columns, "id, title, subject, price_vnd, deal_type, condition, status, seller_name, contact, created_at");
});

test("CSV download writes BOM, escapes formulas and releases its object URL", async () => {
  const { downloadReportCsv } = load("src/utils/downloadReportCsv.ts");
  const originalDocument = global.document;
  const originalUrl = global.URL;
  let blob, clicked = 0, removed = 0, revoked;
  const link = { click() { clicked++; }, remove() { removed++; } };
  global.document = { createElement: () => link, body: { appendChild() {} } };
  global.URL = { createObjectURL(value) { blob = value; return "blob:report"; }, revokeObjectURL(value) { revoked = value; } };
  try {
    downloadReportCsv({ filename: "test.csv", csv: reports.serializeCsv([["=1+1", 'A"B', null]]) });
    assert.equal(link.download, "test.csv"); assert.equal(clicked, 1);
    const bytes = new Uint8Array(await blob.arrayBuffer());
    assert.deepEqual([...bytes.slice(0, 3)], [239, 187, 191]);
    assert.equal(await blob.text(), '"\'=1+1","A""B",""');
    assert.equal(removed, 1); assert.equal(revoked, "blob:report");
    link.click = () => { throw new Error("download failed"); };
    assert.throws(() => downloadReportCsv({ filename: "test.csv", csv: "" }));
    assert.equal(removed, 2);
  } finally { global.document = originalDocument; global.URL = originalUrl; }
});

function find(tree, predicate) {
  if (!tree || typeof tree !== "object") return null;
  if (predicate(tree)) return tree;
  for (const child of React.Children.toArray(tree.props?.children)) { const result = find(child, predicate); if (result) return result; }
  return null;
}
test("attendance panel preserves search, selection and loading/empty behavior", () => {
  const Attendance = load("src/components/reports/AttendanceReport.tsx", {
    "lucide-react": new Proxy({}, { get: () => () => null }),
  }).default;
  const { renderToStaticMarkup } = require("react-dom/server");
  const props = { events: [{ id: "a", title: "Alpha", start_at: "2026-12-07", current_registered: 1 }, { id: "b", title: "Beta", start_at: "2026-12-07", current_registered: 2 }], selectedEventId: "a", onSelect() {}, searchEvent: "ALP", onSearch() {}, isExporting: false, onExport() {}, loading: false, loadError: false };
  const html = renderToStaticMarkup(React.createElement(Attendance, props));
  assert.match(html, /Alpha/); assert.doesNotMatch(html, /Beta/);
  assert.match(renderToStaticMarkup(React.createElement(Attendance, { ...props, searchEvent: "absent" })), /Không có sự kiện phù hợp/);
  const loading = renderToStaticMarkup(React.createElement(Attendance, { ...props, events: [], loading: true }));
  assert.match(loading, /Đang tải sự kiện/); assert.match(loading, /disabled/);
});
test("report page unlocks after failure, prevents double export and only downloads successful data", async () => {
  const states = [], refs = []; let cursor = 0, refCursor = 0, downloads = 0, calls = 0, reject, resolve;
  const Attendance = () => null;
  const Page = load("src/app/admin/reports/page.tsx", {
    react: { ...React, useEffect() {}, useState(initial) { const i = cursor++; if (!(i in states)) states[i] = initial; return [states[i], value => { states[i] = typeof value === "function" ? value(states[i]) : value; }]; }, useRef(initial) { const i = refCursor++; return refs[i] ?? (refs[i] = { current: initial }); } },
    "@/components/layout/AdminLayout": { AdminLayout: () => null },
    "@/components/reports/AttendanceReport": { default: Attendance, __esModule: true },
    "@/utils/supabase-client": { supabaseBrowserClient: {} },
    "@/utils/adminReports": { ...reports, buildAttendanceReport() { calls++; return new Promise((ok, fail) => { resolve = ok; reject = fail; }); } },
    "@/utils/downloadReportCsv": { downloadReportCsv() { downloads++; } },
    "lucide-react": new Proxy({}, { get: () => () => null }),
  }).default;
  const render = () => { cursor = refCursor = 0; return Page(); };
  const start = find(render(), node => node.type === Attendance).props.onExport;
  const first = start(); await start(); assert.equal(calls, 1);
  reject(new Error("denied")); await first;
  assert.equal(downloads, 0); assert.ok(find(render(), node => node.props.role === "alert"));
  const panel = find(render(), node => node.type === Attendance);
  assert.equal(panel.props.isExporting, false);
  const retry = panel.props.onExport(); resolve({ filename: "test.csv", csv: "test", message: "Exported" }); await retry;
  assert.equal(downloads, 1); assert.equal(calls, 2);
  assert.equal(find(render(), node => node.type === Attendance).props.isExporting, false);
});
