const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");
const emptyIncidentWorklist = {
  incidentStatusGroupFromQuery: () => "ALL",
  loadIncidentWorklistPage: async () => ({
    items: [], page: 0, pageSize: 25, totalCount: 0,
    severityCounts: { CRITICAL: 0, HIGH: 0, MEDIUM: 0, LOW: 0 },
    statusCounts: { ALL: 0, OPEN: 0, SUBMITTED: 0, PROCESSING: 0, RESOLVED: 0, CLOSED_OTHER: 0 },
  }),
};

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
    if (id === "@/utils/incidentListActions") return loadTsModule("src/utils/incidentListActions.ts");
    if (id === "@/utils/downloadReportCsv") return loadTsModule("src/utils/downloadReportCsv.ts");
    if (id === "@/utils/incidentWorklist") return emptyIncidentWorklist;
    if (id === "@/components/admin/AdminWorklistToolbar") return {
      AdminWorklistToolbar: ({ searchLabel, filters }) => React.createElement("div", null, searchLabel, filters),
    };
    if (id === "@/components/admin/AdminRowActions") return {
      AdminRowActions: function AdminRowActionsStub({ primary, actions, busy }) {
        return React.createElement("div", null, [primary, ...actions].filter(Boolean).map(action =>
          React.createElement("button", { key: action.label, disabled: Boolean(busy || action.disabled), onClick: action.onClick }, action.label)
        ));
      },
    };
    if (id === "@/components/ui/FullImageFrame") {
      return {
        FullImageFrame: ({ src, alt, fallback, overlay }) =>
          React.createElement(
            "div",
            null,
            src ? React.createElement("img", { src, alt, className: "object-contain" }) : fallback,
            overlay
          ),
      };
    }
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
    [sample, makeIncident({ id: "duplicate-target", code: "INC-DUP", status: "DUPLICATE", image_paths: [] })], 0, 1,
    { CRITICAL: 0, HIGH: 1, MEDIUM: 0, LOW: 0 },
    { ALL: 2, OPEN: 2, SUBMITTED: 1, PROCESSING: 1, RESOLVED: 0, CLOSED_OTHER: 0 },
    false, null, null, "ALL", "ALL", "CS1", "", "", true, null,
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
  assert.match(listHtml, /Mọi mức độ \(1\)/);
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
  assert.doesNotMatch(listHtml, /<option value="11111111-2222-3333-4444-555555555555"/, "bulk merge options stay hidden until selection");
  assert.doesNotMatch(listHtml, /<option value="duplicate-target"/);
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
  const badIdStates = [
    null,
    null,
    [],
    [],
    null,
    true,
    false,
    false,
    false,
    false,
    null,
    "NONE",
    "",
    "",
  ];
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

function findElements(node, predicate, out = []) {
  if (!node || typeof node !== "object") return out;
  if (Array.isArray(node)) {
    for (const child of node) findElements(child, predicate, out);
    return out;
  }
  if (predicate(node)) out.push(node);
  if (node.type?.name === "AdminRowActionsStub") findElements(node.type(node.props), predicate, out);
  if (node.props && node.props.children) {
    findElements(node.props.children, predicate, out);
  }
  return out;
}

test("AdminIncidentsPage: khóa thao tác nhanh khi đang loading và dùng row_version trả về từ RPC", async () => {
  const eventAdmin = loadTsModule("src/utils/eventAdmin.ts");
  const supabasePaged = loadTsModule("src/utils/supabasePaged.ts");
  const incidentAdmin = loadTsModule("src/utils/incidentAdmin.ts", {
    "./eventAdmin": eventAdmin,
  });

  const sample = makeIncident({ status: "SUBMITTED", row_version: 2 });
  const states = [
    [sample], 0, 1,
    { CRITICAL: 0, HIGH: 1, MEDIUM: 0, LOW: 0 },
    { ALL: 1, OPEN: 1, SUBMITTED: 1, PROCESSING: 0, RESOLVED: 0, CLOSED_OTHER: 0 },
    true, null, null, "ALL", "ALL", "ALL", "", "", true, null,
  ];
  const refs = [];
  let stateCursor = 0;
  let refCursor = 0;
  let rpcCalls = 0;
  let rpcArgs;
  let worklistLoads = 0;

  const mockSupabase = {
    storage: {
      from: () => ({ getPublicUrl: () => ({ data: { publicUrl: "" } }) }),
    },
    rpc: async (_name, args) => {
      rpcCalls += 1;
      rpcArgs = args;
      return { data: 9, error: null };
    },
    from: () => ({
      select: () => ({
        order: () => ({
          order: () => ({
            range: () => Promise.resolve({ data: [], error: null }),
          }),
        }),
      }),
    }),
  };

  const ListPage = loadTsModule("src/app/admin/incidents/page.tsx", {
    react: {
      ...React,
      useEffect() {},
      useCallback(fn) {
        return fn;
      },
      useMemo(fn) {
        return fn();
      },
      useState(init) {
        const idx = stateCursor++;
        if (!(idx in states)) states[idx] = init;
        return [
          states[idx],
          (next) => {
            states[idx] = typeof next === "function" ? next(states[idx]) : next;
          },
        ];
      },
      useRef(init) {
        const idx = refCursor++;
        return refs[idx] ?? (refs[idx] = { current: init });
      },
    },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/utils/incidentWorklist": {
      incidentStatusGroupFromQuery: () => "ALL",
      loadIncidentWorklistPage: async () => {
        worklistLoads += 1;
        return { items: [{ ...sample, status: "ACKNOWLEDGED", row_version: 9 }], totalCount: 1,
          severityCounts: { CRITICAL: 0, HIGH: 1, MEDIUM: 0, LOW: 0 },
          statusCounts: { ALL: 1, OPEN: 1, SUBMITTED: 0, PROCESSING: 1, RESOLVED: 0, CLOSED_OTHER: 0 } };
      },
    },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/eventAdmin": eventAdmin,
    "@/utils/supabasePaged": supabasePaged,
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;

  const renderTree = () => {
    stateCursor = 0;
    refCursor = 0;
    const wrapped = ListPage();
    return wrapped.props.children.type();
  };

  // Khi loading=true, cả nút mobile & desktop Tiếp nhận phải disabled và không gọi RPC
  const loadingTree = renderTree();
  const loadingQuickButtons = findElements(
    loadingTree,
    (el) => el.type === "button" && el.props?.children === "Tiếp nhận"
  );
  assert.equal(loadingQuickButtons.length, 2);
  assert.ok(loadingQuickButtons.every((btn) => btn.props.disabled === true));
  await loadingQuickButtons[0].props.onClick();
  assert.equal(rpcCalls, 0);

  // Khi loading=false, bấm Tiếp nhận cập nhật status + dùng đúng nextVersion (9) trả về từ RPC và không kẹt loading
  states[5] = false;
  const readyTree = renderTree();
  const readyQuickButtons = findElements(
    readyTree,
    (el) => el.type === "button" && el.props?.children === "Tiếp nhận"
  );
  assert.ok(readyQuickButtons.every((btn) => btn.props.disabled === false));
  await readyQuickButtons[0].props.onClick();
  assert.equal(rpcCalls, 1);
  assert.equal(rpcArgs.p_expected_version, 2);
  assert.equal(worklistLoads, 1);
  assert.equal(states[5], false);
  assert.equal(states[0][0].status, "ACKNOWLEDGED");
  assert.equal(states[0][0].row_version, 9);
});

test("AdminIncidentDetailPage: cảnh báo rõ lỗi truy vấn phụ (profile/logs/original) và không nháy dữ liệu cũ khi chuyển phiếu", async () => {
  const eventAdmin = loadTsModule("src/utils/eventAdmin.ts");
  const supabasePaged = loadTsModule("src/utils/supabasePaged.ts");
  const incidentAdmin = loadTsModule("src/utils/incidentAdmin.ts", {
    "./eventAdmin": eventAdmin,
  });

  const sample = makeIncident({
    status: "DUPLICATE",
    duplicate_of_id: "33333333-4444-5555-6666-777777777777",
  });
  const states = [
    null,
    { id: "old", display_name: "Người Cũ", email: "old@ut.edu.vn", student_id: "000" },
    [{ id: "old-log", from_status: null, to_status: "SUBMITTED", note: "old", created_at: "2026-12-01T00:00:00Z" }],
    [],
    { id: "old-orig", code: "INC-OLD", title: "Phiếu cũ" },
    true,
    false,
    false,
    false,
    false,
    null,
    "NONE",
    "",
    "",
  ];
  const refs = [];
  const effects = [];
  let stateCursor = 0;
  let refCursor = 0;

  const mockSupabase = {
    storage: {
      from: () => ({ getPublicUrl: () => ({ data: { publicUrl: "" } }) }),
    },
    from(table) {
      if (table === "profiles") {
        return {
          select: () => ({
            eq: () => ({
              maybeSingle: () =>
                Promise.resolve({ data: null, error: { message: "rls denied" } }),
            }),
          }),
        };
      }
      if (table === "incident_status_logs") {
        return {
          select: () => ({
            eq: () => ({
              order: () =>
                Promise.resolve({ data: null, error: { message: "logs failed" } }),
            }),
          }),
        };
      }
      return {
        select(cols) {
          return {
            eq: () => ({
              maybeSingle: () =>
                cols === "id, code, title"
                  ? Promise.resolve({ data: null, error: { message: "orig failed" } })
                  : Promise.resolve({ data: sample, error: null }),
            }),
          };
        },
      };
    },
  };

  const DetailPage = loadTsModule("src/app/admin/incidents/[id]/page.tsx", {
    react: {
      ...React,
      useEffect(fn) {
        effects.push(fn);
      },
      useState(init) {
        const idx = stateCursor++;
        if (!(idx in states)) states[idx] = init;
        return [
          states[idx],
          (next) => {
            states[idx] = typeof next === "function" ? next(states[idx]) : next;
          },
        ];
      },
      useRef(init) {
        const idx = refCursor++;
        return refs[idx] ?? (refs[idx] = { current: init });
      },
    },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/navigation": { useParams: () => ({ id: sample.id }) },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/supabasePaged": supabasePaged,
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;

  renderToStaticMarkup(React.createElement(DetailPage));
  for (const runEffect of effects) runEffect();
  await new Promise((resolve) => setTimeout(resolve, 10));

  // Dữ liệu cũ phải được xóa sạch và lỗi truy vấn phụ phải hiện cảnh báo rõ ràng
  assert.equal(states[1], null);
  assert.deepEqual(states[2], []);
  assert.equal(states[4], null);
  assert.equal(states[7], true); // reporterLoadError
  assert.equal(states[8], true); // logsLoadError
  assert.match(states[14] ?? "", /thông tin người báo cáo/);
  assert.match(states[14] ?? "", /lịch sử trạng thái/);
  assert.match(states[14] ?? "", /thông tin phiếu gốc/);

  stateCursor = 0;
  refCursor = 0;
  const html = renderToStaticMarkup(React.createElement(DetailPage));
  assert.match(html, /Không tải được thông tin người báo cáo/);
  assert.match(html, /Không tải được lịch sử trạng thái/);
  assert.doesNotMatch(html, /Chưa có lịch sử ghi nhận/);
  assert.doesNotMatch(html, /Người Cũ/);
});

test("Gộp trùng giữ cả xác nhận và cảnh báo tải phiếu gốc; làm mới thành công chỉ xóa cảnh báo", async () => {
  const eventAdmin = loadTsModule("src/utils/eventAdmin.ts");
  const supabasePaged = loadTsModule("src/utils/supabasePaged.ts");
  const incidentAdmin = loadTsModule("src/utils/incidentAdmin.ts", { "./eventAdmin": eventAdmin });
  const original = { id: "33333333-4444-5555-6666-777777777777", code: "INC-ORIGINAL", title: "Phiếu gốc" };
  const submitted = makeIncident();
  const merged = makeIncident({ status: "DUPLICATE", duplicate_of_id: original.id, rejection_reason: "Trùng phiếu" });
  const states = [submitted, null, [], [], null, false, false, false, false, false, null, "DUPLICATE", "Trùng phiếu", original.id, null];
  const refs = [];
  let stateCursor = 0;
  let refCursor = 0;
  let originalFails = true;
  let rpcCalls = 0;
  const mockSupabase = {
    storage: { from: () => ({ getPublicUrl: () => ({ data: { publicUrl: "" } }) }) },
    rpc: async () => { rpcCalls++; return { error: null }; },
    from(table) {
      if (table === "profiles") return { select: () => ({ eq: () => ({ maybeSingle: async () => ({ data: null, error: null }) }) }) };
      if (table === "incident_status_logs") return { select: () => ({ eq: () => ({ order: async () => ({ data: [], error: null }) }) }) };
      return { select: (cols) => ({ eq: () => ({ maybeSingle: async () => cols === "id, code, title"
        ? (originalFails ? { data: null, error: { message: "network" } } : { data: original, error: null })
        : { data: merged, error: null } }) }) };
    },
  };
  const DetailPage = loadTsModule("src/app/admin/incidents/[id]/page.tsx", {
    react: { ...React, useEffect() {}, useCallback: (fn) => fn, useMemo: (fn) => fn(),
      useState(init) { const i = stateCursor++; if (!(i in states)) states[i] = init; return [states[i], (next) => { states[i] = typeof next === "function" ? next(states[i]) : next; }]; },
      useRef(init) { const i = refCursor++; return refs[i] ?? (refs[i] = { current: init }); },
    },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/navigation": { useParams: () => ({ id: submitted.id }) },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/supabasePaged": supabasePaged,
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;
  const render = () => { stateCursor = 0; refCursor = 0; return DetailPage().props.children.type(); };
  let tree = render();
  const mergeButton = findElements(tree, (el) => el.type === "button" && el.props.children === "Xác nhận gộp trùng")[0];
  assert.ok(mergeButton);
  mergeButton.props.onClick();
  await new Promise((resolve) => setTimeout(resolve, 10));
  assert.equal(rpcCalls, 1);
  tree = render();
  let html = renderToStaticMarkup(tree);
  assert.match(html, /Đã chuyển trạng thái/);
  assert.match(html, /Không tải được thông tin phiếu gốc/);
  assert.doesNotMatch(html, /Xem phiếu gốc INC-ORIGINAL/);

  originalFails = false;
  const refreshButton = findElements(tree, (el) => el.type === "button" && findElements(el, (child) => child.type === "span" && child.props.children === "Làm mới").length > 0)[0];
  assert.ok(refreshButton);
  refreshButton.props.onClick();
  await new Promise((resolve) => setTimeout(resolve, 10));
  tree = render();
  html = renderToStaticMarkup(tree);
  assert.match(html, /Đã chuyển trạng thái/);
  assert.doesNotMatch(html, /Không tải được thông tin phiếu gốc/);
  assert.match(html, /Xem phiếu gốc INC-ORIGINAL/);
});

test("Issue #166: tách lỗi tải khỏi rỗng thật, thử lại thành công xóa loadError (giữ notice) và refresh lỗi giữ dữ liệu cũ", async () => {
  const originalWindow = global.window;
  global.window = { setTimeout, clearTimeout, location: { search: "?status=OPEN" } };
  const incidentAdmin = loadIncidentAdmin();
  const eventAdmin = loadTsModule("src/utils/eventAdmin.ts");
  const incidentWorklist = loadTsModule("src/utils/incidentWorklist.ts", {
    "./eventAdmin": eventAdmin,
    "./incidentAdmin": incidentAdmin,
  });
  const { resolveIncidentListViewState } = incidentAdmin;

  assert.equal(
    resolveIncidentListViewState({
      loading: false,
      hasLoadedOnce: false,
      totalCount: 0,
      filteredCount: 0,
      loadError: "network error",
    }),
    "error"
  );
  assert.equal(
    resolveIncidentListViewState({
      loading: false,
      hasLoadedOnce: true,
      totalCount: 0,
      filteredCount: 0,
      loadError: null,
    }),
    "empty"
  );
  assert.equal(
    resolveIncidentListViewState({
      loading: false,
      hasLoadedOnce: true,
      totalCount: 2,
      filteredCount: 2,
      loadError: "refresh failed",
    }),
    "content"
  );

  // Full render simulation of IncidentsContent: fail -> retry success -> refresh fail -> empty success
  let mode = "fail";
  const sample = makeIncident({ id: "11111111-2222-3333-4444-555555555555", code: "INC-2026-000166", image_paths: [] });
  const mockSupabase = {
    storage: { from: () => ({ getPublicUrl: (p) => ({ data: { publicUrl: `https://x/${p}` } }) }) },
    rpc: async () => ({ data: 2, error: null }),
  };
  const supabasePaged = {
    fetchAllRows: async () => {
      if (mode === "fail") return { data: [], error: { message: "network" } };
      if (mode === "empty") return { data: [], error: null };
      return { data: [sample], error: null };
    },
  };

  let stateCursor = 0;
  let refCursor = 0;
  const states = [];
  const refs = [];
  const effectFns = [];
  const Page = loadTsModule("src/app/admin/incidents/page.tsx", {
    react: {
      ...React,
      useEffect(fn) {
        effectFns.push(fn);
      },
      useCallback: (fn) => fn,
      useMemo: (fn) => fn(),
      useState(init) {
        const i = stateCursor++;
        if (!(i in states)) states[i] = init;
        return [
          states[i],
          (next) => {
            states[i] = typeof next === "function" ? next(states[i]) : next;
          },
        ];
      },
      useRef(init) {
        const i = refCursor++;
        return refs[i] ?? (refs[i] = { current: init });
      },
    },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => children },
    "@/utils/incidentWorklist": {
      incidentStatusGroupFromQuery: incidentWorklist.incidentStatusGroupFromQuery,
      loadIncidentWorklistPage: async (_client, criteria) => {
        assert.equal(criteria.statusGroup, "OPEN");
        if (mode === "fail") throw new Error("network");
        return {
          items: mode === "empty" ? [] : [sample], page: 0, pageSize: 25,
          totalCount: mode === "empty" ? 0 : 1,
          severityCounts: { CRITICAL: 0, HIGH: 1, MEDIUM: 0, LOW: 0 },
          statusCounts: { ALL: mode === "empty" ? 0 : 1, OPEN: 1, SUBMITTED: 1, PROCESSING: 0, RESOLVED: 0, CLOSED_OTHER: 0 },
        };
      },
    },
    "@/utils/supabase-client": { supabaseBrowserClient: mockSupabase },
    "@/utils/eventAdmin": eventAdmin,
    "@/utils/supabasePaged": supabasePaged,
    "@/utils/incidentAdmin": incidentAdmin,
  }).default;

  const render = () => {
    stateCursor = 0;
    refCursor = 0;
    return Page().props.children.type();
  };

  // 1) Initial load fails -> must show error + Retry, NEVER "Hiện chưa có báo cáo"
  render();
  effectFns[0]();
  render();
  effectFns.at(-1)();
  await new Promise((r) => setTimeout(r, 15));
  let tree = render();
  let html = renderToStaticMarkup(tree);
  assert.match(html, /Không tải được báo cáo sự cố/);
  assert.match(html, /Thử lại/);
  assert.doesNotMatch(html, /Hiện chưa có báo cáo sự cố nào/);

  // 2) Retry succeeds -> clears loadError and shows content
  mode = "data";
  const retryBtn = findElements(
    tree,
    (el) => el.type === "button" && findElements(el, (c) => c.type === "span" && c.props.children === "Thử lại").length > 0
  )[0];
  assert.ok(retryBtn);
  retryBtn.props.onClick();
  await new Promise((r) => setTimeout(r, 15));
  tree = render();
  html = renderToStaticMarkup(tree);
  assert.match(html, /INC-2026-000166/);
  assert.doesNotMatch(html, /Không tải được báo cáo sự cố/);

  // 2b) Trigger a quick action to seed action notice before testing refresh error & retry
  const quickBtn = findElements(
    tree,
    (el) => el.type === "button" && el.props.children === "Tiếp nhận"
  )[0];
  assert.ok(quickBtn);
  quickBtn.props.onClick();
  await new Promise((r) => setTimeout(r, 15));
  tree = render();
  html = renderToStaticMarkup(tree);
  assert.match(html, /Đã chuyển phiếu INC-2026-000166 sang &quot;Đã tiếp nhận&quot;/);

  // 3) Refresh fails while data exists -> keeps existing row + preserves notice + shows retry banner
  mode = "fail";
  const refreshBtn = findElements(
    tree,
    (el) => el.type === "button" && findElements(el, (c) => c.type === "span" && c.props.children === "Làm mới").length > 0
  )[0];
  assert.ok(refreshBtn);
  refreshBtn.props.onClick();
  await new Promise((r) => setTimeout(r, 15));
  tree = render();
  html = renderToStaticMarkup(tree);
  assert.match(html, /INC-2026-000166/);
  assert.match(html, /Đã chuyển phiếu INC-2026-000166 sang &quot;Đã tiếp nhận&quot;/);
  assert.match(html, /Không tải được báo cáo sự cố/);
  assert.match(html, /Thử lại/);

  // 4) Load succeeds with 0 rows -> shows true empty state, clears loadError, still preserves notice
  mode = "empty";
  const retryBannerBtn = findElements(
    tree,
    (el) => el.type === "button" && findElements(el, (c) => c.type === "span" && c.props.children === "Thử lại").length > 0
  )[0];
  retryBannerBtn.props.onClick();
  await new Promise((r) => setTimeout(r, 15));
  tree = render();
  html = renderToStaticMarkup(tree);
  assert.match(html, /Hiện chưa có báo cáo sự cố nào/);
  assert.match(html, /Đã chuyển phiếu INC-2026-000166 sang &quot;Đã tiếp nhận&quot;/);
  assert.doesNotMatch(html, /Không tải được báo cáo sự cố/);
  if (originalWindow === undefined) delete global.window;
  else global.window = originalWindow;
});


