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
    id: "11111111-2222-3333-4444-555555555555",
    code: "INC-2026-000001",
    campus: "CS1",
    room_code: "H001",
    location_detail: "Dãy bàn đầu",
    category: "PROJECTOR_IT",
    severity: "HIGH",
    title: "TV hỏng rồi, ai tới fix giúp mình với",
    description: "Màn hình không lên nguồn",
    image_paths: [
      "89b9e317-e8bf-4ada-a600-6c1780e2151f/aabbccdd-1111-2222-3333-444455556666.webp",
    ],
    status: "SUBMITTED",
    row_version: 1,
    reporter_id: "89b9e317-e8bf-4ada-a600-6c1780e2151f",
    created_at: "2026-12-08T01:00:00Z",
    ...overrides,
  };
}

test("filterAndSortIncidents ưu tiên phiếu đang mở theo mức độ Khẩn cấp -> Cao -> Trung bình -> Thấp và an toàn với created_at rỗng", () => {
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
      id: "open-low-bad-date",
      code: "INC-2026-000005",
      severity: "LOW",
      status: "SUBMITTED",
      created_at: "not-a-date",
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
    [
      "open-critical",
      "open-high",
      "open-low",
      "open-low-bad-date",
      "closed-critical",
    ]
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

test("isValidIncidentUuid, isSafeIncidentImagePath & resolveIncidentImageUrls chặn UUID sai, khoảng trắng thừa, path traversal và URL ngoài", () => {
  const {
    isValidIncidentUuid,
    isSafeIncidentImagePath,
    resolveIncidentImageUrls,
  } = loadIncidentAdmin();

  assert.equal(
    isValidIncidentUuid("11111111-2222-3333-4444-555555555555"),
    true
  );
  assert.equal(isValidIncidentUuid("INC-2026-000001"), false);
  assert.equal(isValidIncidentUuid(""), false);

  const validKey =
    "89b9e317-e8bf-4ada-a600-6c1780e2151f/aabbccdd-1111-2222-3333-444455556666.webp";
  assert.equal(isSafeIncidentImagePath(validKey), true);
  assert.equal(isSafeIncidentImagePath(` ${validKey} `), false);
  assert.equal(isSafeIncidentImagePath("../secret.webp"), false);
  assert.equal(isSafeIncidentImagePath("https://evil.example/a.webp"), false);
  assert.equal(isSafeIncidentImagePath(""), false);

  const storage = {
    from: (bucket) => ({
      getPublicUrl: (p) => ({
        data: { publicUrl: `https://test.supabase.co/${bucket}/${p}` },
      }),
    }),
  };
  assert.deepEqual(
    resolveIncidentImageUrls(storage, ["../bad.webp", validKey, ` ${validKey}`]),
    [`https://test.supabase.co/media_uploads/${validKey}`]
  );
});

test("buildIncidentsCsv, csvCell & describeIncidentAdminError xử lý null, chống formula injection và dịch đủ mã lỗi RPC", () => {
  const {
    buildIncidentsCsv,
    csvCell,
    describeIncidentAdminError,
    isIncidentConflictError,
    INCIDENT_STATUS_META,
  } = loadIncidentAdmin();

  assert.equal(csvCell(null), '""');
  assert.equal(csvCell(undefined), '""');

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

  assert.equal(
    isIncidentConflictError({ message: "P0001: incident_conflict" }),
    true
  );
  assert.match(
    describeIncidentAdminError(new Error("INCIDENT_NOTE_TOO_LONG")),
    /1000 ký tự/
  );
  assert.equal(
    INCIDENT_STATUS_META.CANCELLED.badgeClass,
    "bg-slate-100 text-slate-600"
  );
});

test("AdminIncidentsPage & AdminIncidentDetailPage: tách sang trang riêng, đếm bộ lọc động, hiển thị ảnh trực tiếp, bỏ Đơn vị xử lý và xử lý ID không phải UUID", () => {
  const eventAdmin = loadTsModule("src/utils/eventAdmin.ts");
  const supabasePaged = loadTsModule("src/utils/supabasePaged.ts");
  const incidentAdmin = loadTsModule("src/utils/incidentAdmin.ts", {
    "./eventAdmin": eventAdmin,
  });

  const sample = makeIncident({
    image_paths: [
      "../invalid.webp",
      "89b9e317-e8bf-4ada-a600-6c1780e2151f/aabbccdd-1111-2222-3333-444455556666.webp",
    ],
  });
  const cs2Critical = makeIncident({
    id: "22222222-3333-4444-5555-666666666666",
    code: "INC-2026-000002",
    campus: "CS2",
    room_code: "B202",
    severity: "CRITICAL",
    status: "IN_PROGRESS",
  });

  let dbCalled = 0;
  const mockSupabase = {
    storage: {
      from: () => ({
        getPublicUrl: (p) => ({
          data: {
            publicUrl: `https://bvxilfcctwmgmrwrncvd.supabase.co/storage/v1/object/public/media_uploads/${p}`,
          },
        }),
      }),
    },
    from: () => {
      dbCalled += 1;
      return {
        select: () => ({
          order: () => ({
            order: () => ({
              range: () => Promise.resolve({ data: [sample, cs2Critical], error: null }),
            }),
          }),
          eq: () => ({
            maybeSingle: () => Promise.resolve({ data: sample, error: null }),
            order: () => Promise.resolve({ data: [], error: null }),
          }),
        }),
      };
    },
  };

  // 1. Render List Page (/admin/incidents) khi đang lọc campusFilter = "CS1":
  // Bộ đếm mức độ phải đếm động theo CS1 (Khẩn cấp = 0, Cao = 1) và có nút "Xóa bộ lọc",
  // đồng thời thumbnail lọc bỏ "../invalid.webp" nên chỉ còn 1 ảnh hợp lệ (không hiện +1 sai).
  let listStateCall = 0;
  const listStates = [
    [sample, cs2Critical],
    false,
    null,
    null,
    "ALL",
    "ALL",
    "CS1",
    "",
  ];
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
    "@/utils/supabasePaged": supabasePaged,
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;

  const listHtml = renderToStaticMarkup(React.createElement(ListPage));
  assert.match(listHtml, /Tất cả \(1\)/);
  assert.match(listHtml, /Khẩn cấp \(0\)/);
  assert.match(listHtml, /Cao \(1\)/);
  assert.match(listHtml, /Xóa bộ lọc/);
  assert.doesNotMatch(listHtml, /\+1/);
  assert.match(listHtml, /Máy chiếu &amp; CNTT/);
  assert.match(listHtml, /media_uploads\/89b9e317-e8bf-4ada-a600-6c1780e2151f/);
  assert.match(
    listHtml,
    /href="\/admin\/incidents\/11111111-2222-3333-4444-555555555555"/
  );
  assert.match(listHtml, /Tiếp nhận/);
  assert.doesNotMatch(listHtml, /Đóng chi tiết/);
  assert.doesNotMatch(listHtml, /Đơn vị xử lý/);

  // 2. Render Detail Page (/admin/incidents/[id]) ở chế độ DUPLICATE:
  // Hiển thị thẳng thẻ <img>, lịch sử from_status -> to_status, nhãn trạng thái trong option gộp trùng,
  // tuyệt đối không có Đơn vị xử lý, Phân công, Xem ảnh hiện trạng hay Chuyển trạng thái.
  let detailStateCall = 0;
  const detailStates = [
    sample,
    {
      id: sample.reporter_id,
      display_name: "Nguyễn Văn A",
      email: "2251120001@ut.edu.vn",
      student_id: "2251120001",
    },
    [
      {
        id: "log-2",
        from_status: "SUBMITTED",
        to_status: "ACKNOWLEDGED",
        note: null,
        created_at: "2026-12-08T02:00:00Z",
      },
    ],
    [cs2Critical],
    null,
    false,
    false,
    false,
    null,
    "DUPLICATE",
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
    "next/navigation": {
      useParams: () => ({ id: "11111111-2222-3333-4444-555555555555" }),
    },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/supabasePaged": supabasePaged,
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;

  const detailHtml = renderToStaticMarkup(React.createElement(DetailPage));
  assert.match(detailHtml, /href="\/admin\/incidents"/);
  assert.match(detailHtml, /Ảnh hiện trạng \(1\)/);
  assert.match(
    detailHtml,
    /<img[^>]+src="https:\/\/bvxilfcctwmgmrwrncvd\.supabase\.co\/storage\/v1\/object\/public\/media_uploads\//
  );
  assert.match(detailHtml, /Nguyễn Văn A · 2251120001/);
  assert.match(detailHtml, /Mới gửi/);
  assert.match(detailHtml, /→/);
  assert.match(detailHtml, /\[Đang xử lý\]/);
  assert.doesNotMatch(detailHtml, /Đơn vị xử lý/);
  assert.doesNotMatch(detailHtml, /Phân công/);
  assert.doesNotMatch(detailHtml, /Xem ảnh hiện trạng/);
  assert.doesNotMatch(detailHtml, /Chuyển trạng thái/);
  assert.doesNotMatch(detailHtml, /Phiên bản:/);

  // 3. Khi URL id không phải UUID (VD: /admin/incidents/INC-2026-000001):
  // loadDetail dừng ngay mà không gọi Supabase và hiển thị "Không tìm thấy báo cáo sự cố" (không phải lỗi mạng).
  dbCalled = 0;
  const effects = [];
  let badIdStateCall = 0;
  const badIdStates = [null, null, [], [], null, true, false, false, null, "NONE", "", ""];
  const DetailInvalidUuid = loadTsModule("src/app/admin/incidents/[id]/page.tsx", {
    react: {
      ...React,
      useState(init) {
        const idx = badIdStateCall++;
        if (!(idx in badIdStates)) badIdStates[idx] = init;
        return [
          badIdStates[idx],
          (next) => {
            badIdStates[idx] =
              typeof next === "function" ? next(badIdStates[idx]) : next;
          },
        ];
      },
      useEffect(fn) {
        effects.push(fn);
      },
    },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/navigation": { useParams: () => ({ id: "INC-2026-000001" }) },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/supabasePaged": supabasePaged,
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;

  renderToStaticMarkup(React.createElement(DetailInvalidUuid));
  for (const runEffect of effects) runEffect();
  assert.equal(dbCalled, 0);
  badIdStateCall = 0;
  const notFoundHtml = renderToStaticMarkup(React.createElement(DetailInvalidUuid));
  assert.match(notFoundHtml, /Không tìm thấy báo cáo sự cố/);
  assert.doesNotMatch(notFoundHtml, /Không tải được chi tiết sự cố/);
});
