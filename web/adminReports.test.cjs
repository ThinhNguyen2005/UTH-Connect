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
const reports = load("src/utils/adminReports.ts", {
  "./attendanceCsv": load("src/utils/attendanceCsv.ts"),
  "./supabasePaged": load("src/utils/supabasePaged.ts"),
});
function client(results) {
  const queries = [];
  return { queries, from(table) {
    const q = {
      table, filters: [], ranges: [], orders: [],
      select(value) { this.columns = value; return this; },
      order(...args) { this.orders.push(args); return this; },
      range(from, to) { this.ranges.push([from, to]); return this; },
      returns() { return this; },
      eq(...args) { this.filters.push(args); return this; },
      then(resolve, reject) {
        const result = results[table] ?? { data: [], error: null };
        const [from, to] = this.ranges.at(-1) ?? [0, undefined];
        const pageError = result.errorAt === undefined
          ? result.error
          : from >= result.errorAt ? result.error ?? { message: "page failed" } : null;
        const pageEnd = Math.min(to === undefined ? Infinity : to + 1, from + (result.pageLimit ?? Infinity));
        const page = pageError
          ? { data: null, error: pageError }
          : { data: (result.data ?? []).slice(from, pageEnd), error: null };
        return Promise.resolve(page).then(resolve, reject);
      },
    };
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
  const db = client({ profiles: { data: [{ id: "one", display_name: "Name", faculty: "Faculty", role: "organizer", student_id_verified: true }], error: null } });
  const result = await reports.buildUsersReport(db);
  assert.match(result.csv, /"Name","organizer"/); assert.match(result.csv, /"Faculty"/);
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

test("all report exports page past the API row cap with stable ordering and exact rows", async () => {
  const rows = Array.from({ length: 1001 }, (_, index) => ({
    id: `row-${index}`,
    user_id: `user-${index}`,
    title: `Title ${index}`,
    display_name: `Name ${index}`,
    start_at: "2026-12-07T03:00:00Z",
    end_at: "2026-12-07T04:00:00Z",
    created_at: "2026-12-07T03:00:00Z",
  }));
  const cases = [
    ["buildEventsReport", "events", rows, [], /Title 1000/],
    ["buildUsersReport", "profiles", rows, [], /Name 1000/],
    ["buildHousingReport", "housing_posts", rows, [], /Title 1000/],
    ["buildBooksReport", "book_listings", rows, [], /Title 1000/],
  ];

  for (const [fn, table, data, args, lastRow] of cases) {
    const db = client({ [table]: { data, error: null } });
    const report = await reports[fn](db, ...args);
    assert.match(report.csv, lastRow);
    assert.match(report.message, /1001/);
    assert.deepEqual(db.queries.map(query => query.ranges[0]), [[0, 999], [1000, 1999], [1001, 2000]]);
    assert.deepEqual(db.queries[0].orders.at(-1), ["id", { ascending: true }]);
  }

  const attendanceDb = client({
    registrations: { data: rows.map(row => ({ user_id: row.user_id, display_name: row.display_name })), error: null },
    attendance: { data: rows.map(row => ({ user_id: row.user_id, checked_in_at: row.created_at })), error: null },
  });
  const attendance = await reports.buildAttendanceReport(attendanceDb, "event-a", [{ id: "event-a", title: "Demo" }]);
  assert.match(attendance.csv, /Name 1000/);
  assert.equal(attendanceDb.queries.length, 6);
  assert.ok(attendanceDb.queries.every(query => query.ranges.length === 1));
  assert.ok(attendanceDb.queries.every(query => query.filters.some(([key, value]) => key === "event_id" && value === "event-a")));
});

test("paging advances by the returned page length when the server caps pages below the requested range", async () => {
  const data = Array.from({ length: 1200 }, (_, id) => ({ id: String(id), title: `Book ${id}` }));
  const db = client({ book_listings: { data, pageLimit: 300, error: null } });
  const report = await reports.buildBooksReport(db);
  assert.match(report.csv, /Book 1199/);
  assert.match(report.message, /1200/);
  assert.deepEqual(db.queries.map(query => query.ranges[0]), [
    [0, 999], [300, 1299], [600, 1599], [900, 1899], [1200, 2199],
  ]);
});

test("events and books exports request exactly their consumed columns", async () => {
  const db = client({});
  await reports.loadReportEvents(db);
  await reports.buildBooksReport(db);
  assert.equal(db.queries[0].columns, "id, title, campus, location, start_at, end_at, current_registered, max_participants, points, status, organizer_name");
  assert.equal(db.queries[1].columns, "id, title, subject, price_vnd, deal_type, condition, status, seller_name, contact, created_at");
});

test("an error on a later export page rejects the export instead of returning a partial file", async () => {
  const failure = { message: "second page denied" };
  const db = client({ book_listings: { data: Array.from({ length: 1001 }, (_, id) => ({ id: String(id) })), errorAt: 1000, error: failure } });
  await assert.rejects(reports.buildBooksReport(db), error => error === failure);
  assert.equal(db.queries.length, 2);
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
test("attendance panel shows filtered event rows with direct export actions and loading/empty behavior", () => {
  const Attendance = load("src/components/reports/AttendanceReport.tsx", {
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/admin/AdminWorklistToolbar": { AdminWorklistToolbar: ({ searchValue, filters }) => React.createElement("div", null, searchValue, filters) },
  }).default;
  const { renderToStaticMarkup } = require("react-dom/server");
  let exportedId;
  const props = { events: [{ id: "a", title: "Alpha", start_at: "2026-12-07", current_registered: 1 }, { id: "b", title: "Beta", start_at: "2026-12-07", current_registered: 2 }], searchEvent: "ALP", onSearch() {}, isExporting: false, onExport(id) { exportedId = id; }, loading: false, loadError: false };
  const html = renderToStaticMarkup(React.createElement(Attendance, props));
  assert.match(html, /Alpha/); assert.doesNotMatch(html, /Beta/);
  const tree = Attendance({ ...props, searchEvent: "" });
  const action = find(tree, node => node.type === "button" && node.props.children === "Tải CSV điểm danh");
  assert.ok(action); action.props.onClick(); assert.equal(exportedId, "a");
  assert.match(renderToStaticMarkup(tree), /2 đăng ký/);
  assert.match(renderToStaticMarkup(React.createElement(Attendance, { ...props, searchEvent: "absent" })), /Không có sự kiện phù hợp/);
  assert.match(renderToStaticMarkup(React.createElement(Attendance, { ...props, events: [] })), /Chưa có sự kiện/);
  const loading = renderToStaticMarkup(React.createElement(Attendance, { ...props, events: [], loading: true }));
  assert.match(loading, /Đang tải sự kiện/); assert.doesNotMatch(loading, /Tải CSV điểm danh/);
});
test("report page exports the clicked attendance event, unlocks after failure and prevents double export", async () => {
  const states = [], refs = []; let cursor = 0, refCursor = 0, downloads = 0, calls = 0, reject, resolve;
  const Attendance = () => null;
  const Page = load("src/app/admin/reports/page.tsx", {
    react: { ...React, useEffect() {}, useState(initial) { const i = cursor++; if (!(i in states)) states[i] = initial; return [states[i], value => { states[i] = typeof value === "function" ? value(states[i]) : value; }]; }, useRef(initial) { const i = refCursor++; return refs[i] ?? (refs[i] = { current: initial }); } },
    "@/components/layout/AdminLayout": { AdminLayout: () => null },
    "@/components/reports/AttendanceReport": { default: Attendance, __esModule: true },
    "@/features/admin-briefing/components/AdminBriefingCard": { AdminBriefingCard: () => null },
    "@/utils/supabase-client": { supabaseBrowserClient: {} },
    "@/utils/adminReports": { ...reports, buildAttendanceReport(_db, eventId) { calls++; exportedId = eventId; return new Promise((ok, fail) => { resolve = ok; reject = fail; }); } },
    "@/utils/downloadReportCsv": { downloadReportCsv() { downloads++; } },
    "lucide-react": new Proxy({}, { get: () => () => null }),
  }).default;
  const render = () => { cursor = refCursor = 0; return Page(); };
  let exportedId;
  const start = find(render(), node => node.type === Attendance).props.onExport;
  const first = start("event-b"); await start("event-a"); assert.equal(calls, 1); assert.equal(exportedId, "event-b");
  reject(new Error("denied")); await first;
  assert.equal(downloads, 0); assert.ok(find(render(), node => node.props.role === "alert"));
  const panel = find(render(), node => node.type === Attendance);
  assert.equal(panel.props.isExporting, false);
  const retry = panel.props.onExport("event-a"); resolve({ filename: "test.csv", csv: "test", message: "Exported" }); await retry;
  assert.equal(downloads, 1); assert.equal(calls, 2);
  assert.equal(find(render(), node => node.type === Attendance).props.isExporting, false);
});
