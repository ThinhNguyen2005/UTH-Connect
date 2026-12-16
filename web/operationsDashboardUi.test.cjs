const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function loadTsModule(relativePath, mocks = {}) {
  const source = fs.readFileSync(path.join(__dirname, relativePath), "utf8");
  const code = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      jsx: ts.JsxEmit.ReactJSX,
      esModuleInterop: true,
    },
  }).outputText;
  const module = { exports: {} };
  new Function("require", "module", "exports", code)(
    (name) => Object.hasOwn(mocks, name) ? mocks[name] : require(name),
    module,
    module.exports,
  );
  return module.exports;
}

const link = ({ href, children, ...props }) => React.createElement("a", { href, ...props }, children);
const infoModule = loadTsModule("src/components/admin/operations/OperationsMetricInfo.tsx", {
  "lucide-react": { Info: () => null },
});
const dateModule = { formatBusinessTimestamp: (value) => value };
const metricCard = loadTsModule("src/components/admin/operations/OperationsMetricCard.tsx", {
  "next/link": link,
  "@/utils/operationsDashboard": {},
  "./OperationsMetricInfo": infoModule,
}).OperationsMetricCard;
const workQueue = loadTsModule("src/components/admin/operations/OperationsWorkQueue.tsx", {
  "next/link": link,
  "@/utils/operationsDashboard": {},
  "@/utils/operationsDateRange": dateModule,
}).OperationsWorkQueue;
const activitySummary = loadTsModule("src/components/admin/operations/OperationsActivitySummary.tsx", {
  "@/utils/operationsDashboard": {},
  "./OperationsMetricInfo": infoModule,
}).OperationsActivitySummary;

test("failed initial KPI data is unavailable rather than an endless loading skeleton", () => {
  const html = renderToStaticMarkup(React.createElement(metricCard, {
    label: "Tài khoản",
    description: "Tổng số hồ sơ tài khoản hiện có.",
    href: "/admin/users",
    actionLabel: "Quản lý tài khoản",
    metric: { status: "error" },
  }));

  assert.match(html, /Không tải được số liệu/);
  assert.match(html, /href="\/admin\/users"/);
  assert.doesNotMatch(html, /Đang tải số liệu/);
});

test("failed initial queue and activity data show errors instead of loading placeholders", () => {
  const queueHtml = renderToStaticMarkup(React.createElement(workQueue, {
    queues: null,
    oldestPendingAt: null,
    loadFailed: true,
  }));
  assert.match(queueHtml, /Không tải được danh sách/);
  assert.doesNotMatch(queueHtml, /aria-label="Đang tải"/);

  const activityHtml = renderToStaticMarkup(React.createElement(activitySummary, {
    activity: null,
    loading: false,
    range: { from: "2026-03-01", to: "2026-03-07" },
    periodControls: null,
  }));
  assert.equal((activityHtml.match(/Không tải được số liệu/g) ?? []).length, 3);
  assert.doesNotMatch(activityHtml, /Đang tải…/);
});

test("activity chart shares one scale and distinguishes zero from unavailable counts", () => {
  const available = (value) => ({ status: "available", value });
  const html = renderToStaticMarkup(React.createElement(activitySummary, {
    activity: {
      newAccounts: { current: available(8), previous: available(4) },
      activeRegistrations: { current: available(2), previous: available(0) },
      incidentsSubmitted: { current: { status: "error" }, previous: available(500) },
    },
    loading: false,
    range: { from: "2025-12-28", to: "2026-01-03" },
    periodControls: null,
  }));
  assert.deepEqual(html.match(/width:\d+%/g), ["width:100%", "width:50%", "width:25%", "width:0%"]);
  assert.match(html, /2025.*2026/);
  assert.match(html, /<summary[^>]*>Xem bảng số liệu/);
  assert.match(html, /Chưa có số liệu<\/td><td[^>]*>500/);
});

test("trend renders daily data, skips missing series and avoids division by zero", () => {
  const metric = { current: { status: "available", value: 3, daily: [0, 3] }, previous: { status: "available", value: 0 } };
  const missing = { current: { status: "error" }, previous: { status: "error" } };
  const html = renderToStaticMarkup(React.createElement(activitySummary, {
    activity: { newAccounts: metric, activeRegistrations: missing, incidentsSubmitted: missing },
    loading: false,
    range: { from: "2026-03-01", to: "2026-03-02" },
    periodControls: null,
  }));
  assert.match(html, /type="range"/);
  assert.match(html, /Chỉ vẽ các chỉ số/);
  assert.match(html, /Tăng 3 · kỳ trước 0/);
  assert.doesNotMatch(html, /NaN|Infinity/);
});

test("role donut requires a reconciled total, verification requires eligible students", () => {
  const accounts = loadTsModule("src/components/admin/operations/OperationsAccountAnalytics.tsx").OperationsAccountAnalytics;
  const count = value => ({ status: "available", value });
  const render = total => renderToStaticMarkup(React.createElement(accounts, {
    totalAccounts: count(total),
    roleDistribution: { student: count(3), organizer: count(0), lecturer: count(1), admin: count(1) },
    accountVerification: { eligibleStudents: count(0), verifiedStudents: count(0) },
  }));
  assert.match(render(5), /conic-gradient/);
  assert.doesNotMatch(render(6), /conic-gradient/);
});

test("operations dashboard layout avoids decorative hero gradients, rainbow KPI bubbles, and modal-only card rounding", () => {
  const adminPage = fs.readFileSync(path.join(__dirname, "src/app/admin/page.tsx"), "utf8");
  const metricCardSrc = fs.readFileSync(
    path.join(__dirname, "src/components/admin/operations/OperationsMetricCard.tsx"),
    "utf8",
  );
  const capacitySrc = fs.readFileSync(
    path.join(__dirname, "src/components/admin/operations/OperationsEventCapacityList.tsx"),
    "utf8",
  );

  assert.match(adminPage, /className="admin-heading"/);
  assert.doesNotMatch(adminPage, /bg-gradient-to-r|bg-indigo-100|bg-rose-100/);
  assert.doesNotMatch(metricCardSrc, /rounded-2xl/);
  assert.doesNotMatch(capacitySrc, /bg-gradient-to-r|rounded-2xl/);
});
