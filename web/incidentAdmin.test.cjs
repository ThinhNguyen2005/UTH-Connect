const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function loadTsModule(relativePath, mocks = {}) {
  const src = fs.readFileSync(path.join(__dirname, relativePath), "utf8");
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      jsx: ts.JsxEmit.React,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  function mockRequire(id) {
    if (Object.hasOwn(mocks, id)) return mocks[id];
    return require(id);
  }
  new Function("require", "module", "exports", code)(mockRequire, mod, mod.exports);
  return mod.exports;
}

function loadIncidentAdmin() {
  const eventAdmin = loadTsModule("src/utils/eventAdmin.ts");
  return loadTsModule("src/utils/incidentAdmin.ts", {
    "./eventAdmin": eventAdmin,
  });
}

function makeIncident(overrides = {}) {
  return {
    id: "inc-1",
    code: "INC-2026-000001",
    campus: "CS1",
    room_code: "H001",
    location_detail: "Dãy bàn đầu",
    category: "PROJECTOR_IT",
    severity: "HIGH",
    title: "TV hỏng rồi, ai tới fix giúp mình với",
    description: "Màn hình không lên nguồn",
    image_paths: ["89b9e317-e8bf-4ada-a600-6c1780e2151f/aabbccdd-1111-2222-3333-444455556666.webp"],
    status: "SUBMITTED",
    row_version: 1,
    reporter_id: "89b9e317-e8bf-4ada-a600-6c1780e2151f",
    created_at: "2026-12-08T01:00:00Z",
    ...overrides,
  };
}

test("filterAndSortIncidents ưu tiên phiếu đang mở theo mức độ Khẩn cấp -> Cao -> Trung bình -> Thấp", () => {
  const { filterAndSortIncidents } = loadIncidentAdmin();
  const items = [
    makeIncident({
      id: "closed-critical",
      code: "INC-2026-000004",
      severity: "CRITICAL",
      status: "CLOSED",
      created_at: "2026-12-08T05:00:00Z",
    }),
    makeIncident({
      id: "open-low",
      code: "INC-2026-000002",
      severity: "LOW",
      status: "SUBMITTED",
      created_at: "2026-12-08T04:00:00Z",
    }),
    makeIncident({
      id: "open-critical",
      code: "INC-2026-000003",
      severity: "CRITICAL",
      status: "IN_PROGRESS",
      created_at: "2026-12-08T02:00:00Z",
    }),
    makeIncident({
      id: "open-high",
      code: "INC-2026-000001",
      severity: "HIGH",
      status: "ACKNOWLEDGED",
      created_at: "2026-12-08T03:00:00Z",
    }),
  ];

  const sorted = filterAndSortIncidents(items, {
    severity: "ALL",
    statusGroup: "ALL",
    campus: "ALL",
    search: "",
  });

  assert.deepEqual(
    sorted.map((i) => i.id),
    ["open-critical", "open-high", "open-low", "closed-critical"]
  );
});

test("filterAndSortIncidents lọc chính xác theo mức độ, nhóm trạng thái, cơ sở và nhãn tiếng Việt", () => {
  const { filterAndSortIncidents } = loadIncidentAdmin();
  const items = [
    makeIncident({
      id: "1",
      campus: "Cơ sở 1 - Võ Oanh",
      category: "ELECTRICAL",
      severity: "CRITICAL",
      status: "SUBMITTED",
    }),
    makeIncident({
      id: "2",
      campus: "CS2",
      category: "HYGIENE",
      severity: "LOW",
      status: "RESOLVED",
    }),
  ];

  assert.deepEqual(
    filterAndSortIncidents(items, {
      severity: "CRITICAL",
      statusGroup: "OPEN",
      campus: "CS1",
      search: "điện & đèn",
    }).map((i) => i.id),
    ["1"]
  );

  assert.deepEqual(
    filterAndSortIncidents(items, {
      severity: "ALL",
      statusGroup: "RESOLVED",
      campus: "ALL",
      search: "",
    }).map((i) => i.id),
    ["2"]
  );
});

test("getQuickIncidentAction trả đúng thao tác 1-click không cần nhập ghi chú", () => {
  const { getQuickIncidentAction } = loadIncidentAdmin();
  assert.deepEqual(getQuickIncidentAction("SUBMITTED"), {
    targetStatus: "ACKNOWLEDGED",
    label: "Tiếp nhận",
  });
  assert.deepEqual(getQuickIncidentAction("ACKNOWLEDGED"), {
    targetStatus: "IN_PROGRESS",
    label: "Bắt đầu xử lý",
  });
  assert.deepEqual(getQuickIncidentAction("REOPENED"), {
    targetStatus: "IN_PROGRESS",
    label: "Bắt đầu xử lý",
  });
  assert.equal(getQuickIncidentAction("IN_PROGRESS"), null);
  assert.equal(getQuickIncidentAction("RESOLVED"), null);
});

test("isSafeIncidentImagePath chặn path traversal và URL ngoài", () => {
  const { isSafeIncidentImagePath } = loadIncidentAdmin();
  assert.equal(
    isSafeIncidentImagePath(
      "89b9e317-e8bf-4ada-a600-6c1780e2151f/aabbccdd-1111-2222-3333-444455556666.webp"
    ),
    true
  );
  assert.equal(isSafeIncidentImagePath("../secret.webp"), false);
  assert.equal(isSafeIncidentImagePath("https://evil.example/a.webp"), false);
  assert.equal(isSafeIncidentImagePath(""), false);
});

test("buildIncidentsCsv Việt hóa mức độ/hạng mục và chống CSV formula injection", () => {
  const { buildIncidentsCsv } = loadIncidentAdmin();
  const csv = buildIncidentsCsv([
    makeIncident({
      title: "=CMD|' /C calc'!A0",
      severity: "HIGH",
      category: "PROJECTOR_IT",
      status: "ACKNOWLEDGED",
    }),
  ]);
  assert.match(csv, /"'=CMD\|' \/C calc'!A0"/);
  assert.match(csv, /"Máy chiếu & CNTT"/);
  assert.match(csv, /"Cao"/);
  assert.match(csv, /"Đã tiếp nhận"/);
  assert.doesNotMatch(csv, /Đơn vị xử lý/);
});

test("AdminIncidentsPage & AdminIncidentDetailPage: tách sang trang riêng, hiển thị ảnh trực tiếp, bỏ Đơn vị xử lý và dropdown chuyển trạng thái", () => {
  const eventAdmin = loadTsModule("src/utils/eventAdmin.ts");
  const incidentAdmin = loadTsModule("src/utils/incidentAdmin.ts", {
    "./eventAdmin": eventAdmin,
  });

  const sample = makeIncident();
  const mockSupabase = {
    storage: {
      from: () => ({
        getPublicUrl: (p) => ({
          data: { publicUrl: `https://bvxilfcctwmgmrwrncvd.supabase.co/storage/v1/object/public/media_uploads/${p}` },
        }),
      }),
    },
    from: () => ({
      select: () => ({
        order: () => ({ limit: () => Promise.resolve({ data: [sample], error: null }) }),
        eq: () => ({
          maybeSingle: () => Promise.resolve({ data: sample, error: null }),
          order: () => Promise.resolve({ data: [], error: null }),
        }),
      }),
    }),
  };

  // 1. Render List Page (/admin/incidents) với sẵn 1 phiếu SUBMITTED có ảnh
  let listStateCall = 0;
  const listStates = [[sample], false, null, null, "ALL", "ALL", "ALL", ""];
  const mockReactForList = {
    ...React,
    useState(init) {
      const idx = listStateCall++;
      const val = idx < listStates.length ? listStates[idx] : init;
      return [val, () => {}];
    },
  };

  const ListPage = loadTsModule("src/app/admin/incidents/page.tsx", {
    react: mockReactForList,
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/eventAdmin": eventAdmin,
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;

  const listHtml = renderToStaticMarkup(React.createElement(ListPage));
  // Có thanh phân loại mức độ tiếng Việt & ảnh thumbnail trực tiếp
  assert.match(listHtml, /Khẩn cấp \(0\)/);
  assert.match(listHtml, /Cao \(1\)/);
  assert.match(listHtml, /Trung bình \(0\)/);
  assert.match(listHtml, /Thấp \(0\)/);
  assert.match(listHtml, /Máy chiếu &amp; CNTT/);
  assert.match(listHtml, /media_uploads\/89b9e317-e8bf-4ada-a600-6c1780e2151f/);
  // Link sang trang riêng /admin/incidents/inc-1 và thao tác 1-click Tiếp nhận
  assert.match(listHtml, /href="\/admin\/incidents\/inc-1"/);
  assert.match(listHtml, /Tiếp nhận/);
  // Không còn khung chi tiết chung 1 trang hay Đơn vị xử lý
  assert.doesNotMatch(listHtml, /Đóng chi tiết/);
  assert.doesNotMatch(listHtml, /Đơn vị xử lý/);

  // 2. Render Detail Page (/admin/incidents/[id]) với sẵn dữ liệu phiếu & ảnh
  let detailStateCall = 0;
  const detailStates = [
    sample,
    { id: sample.reporter_id, display_name: "Nguyễn Văn A", email: "2251120001@ut.edu.vn", student_id: "2251120001" },
    [{ id: "log-1", from_status: null, to_status: "SUBMITTED", note: null, created_at: "2026-12-08T01:00:00Z" }],
    [],
    null,
    false,
    false,
    false,
    null,
    "NONE",
    "",
    "",
  ];
  const mockReactForDetail = {
    ...React,
    useState(init) {
      const idx = detailStateCall++;
      const val = idx < detailStates.length ? detailStates[idx] : init;
      return [val, () => {}];
    },
  };

  const DetailPage = loadTsModule("src/app/admin/incidents/[id]/page.tsx", {
    react: mockReactForDetail,
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/navigation": { useParams: () => ({ id: "inc-1" }) },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;

  const detailHtml = renderToStaticMarkup(React.createElement(DetailPage));
  // Có link quay lại danh sách, hiển thị thẳng thẻ <img> ảnh hiện trạng & tên/MSSV người gửi
  assert.match(detailHtml, /href="\/admin\/incidents"/);
  assert.match(detailHtml, /<img[^>]+src="https:\/\/bvxilfcctwmgmrwrncvd\.supabase\.co\/storage\/v1\/object\/public\/media_uploads\//);
  assert.match(detailHtml, /Nguyễn Văn A · 2251120001/);
  assert.match(detailHtml, /Tiếp nhận xử lý ngay/);
  // Tuyệt đối không còn Đơn vị xử lý, Phân công, link Xem ảnh hiện trạng hay dropdown Chuyển trạng thái
  assert.doesNotMatch(detailHtml, /Đơn vị xử lý/);
  assert.doesNotMatch(detailHtml, /Phân công/);
  assert.doesNotMatch(detailHtml, /Xem ảnh hiện trạng/);
  assert.doesNotMatch(detailHtml, /Chuyển trạng thái/);
  assert.doesNotMatch(detailHtml, /Phiên bản:/);
});

