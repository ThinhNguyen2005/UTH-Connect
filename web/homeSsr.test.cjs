const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function load(file, mocks = {}, browser) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, file), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", "window", code)(
    name => Object.hasOwn(mocks, name) ? mocks[name] : require(name), mod, mod.exports, browser,
  );
  return mod.exports;
}

const helper = load("src/utils/homeData.ts");

test("home queries preserve audience/status/limits and retain successful sections on partial failure", async () => {
  const queries = [];
  const client = { from: table => {
    const index = queries.length;
    const calls = [["from", table]];
    queries.push(calls);
    const query = { then: resolve => Promise.resolve({
      data: index >= 3 ? [{ id: `row-${index}` }] : null,
      count: 12, error: index === 1 ? new Error("count unavailable") : null,
    }).then(resolve) };
    for (const method of ["select", "eq", "gt", "is", "order", "limit", "returns"]) {
      query[method] = (...args) => { calls.push([method, ...args]); return query; };
    }
    return query;
  } };
  const data = await helper.fetchHomeData(client);
  assert.equal(queries.length, 6);
  for (const index of [1, 3]) {
    assert.ok(queries[index].some(call => JSON.stringify(call) === JSON.stringify(["is", "user_id", null])));
    assert.ok(queries[index].some(call => JSON.stringify(call) === JSON.stringify(["is", "recipient_id", null])));
  }
  for (const index of [0, 4]) {
    assert.ok(queries[index].some(call => call[0] === "eq" && call[1] === "status" && call[2] === "PUBLISHED"));
    const time = queries[index].find(call => call[0] === "gt" && call[1] === "start_at");
    assert.ok(time && !Number.isNaN(Date.parse(time[2])));
    assert.deepEqual(time, queries[0].find(call => call[0] === "gt"));
  }
  for (const index of [2, 5]) assert.ok(queries[index].some(call => call[0] === "eq" && call[2] === "OPEN"));
  assert.deepEqual(queries[3].find(call => call[0] === "limit"), ["limit", 4]);
  for (const index of [4, 5]) assert.deepEqual(queries[index].find(call => call[0] === "limit"), ["limit", 3]);
  assert.equal(data.hasError, true);
  assert.equal(data.stats.notificationsCount, 0);
  assert.equal(data.stats.eventsCount, 12);
  assert.deepEqual(data.notifications, [{ id: "row-3" }]);
});

test("home server page creates independent request data and reports total query failures", async () => {
  let count = 0;
  let fail = false;
  const page = load("src/components/home/HomeContent.tsx", {
    "@/components/home/PortalHome": () => null,
    "@/utils/supabase-server": { createClient: () => {
      const id = `user-${++count}`;
      return { id, auth: { getUser: async () => ({ data: { user: { id } } }) } };
    } },
    "@/utils/homeData": { ...helper, fetchHomeData: async client => {
      if (fail) throw new Error("internal diagnostic");
      return { ...helper.emptyHomeData(), notifications: [{ id: client.id }] };
    } },
  });
  const first = await page.default();
  const second = await page.default();
  assert.match(fs.readFileSync(path.join(__dirname, "src/app/page.tsx"), "utf8"), /force-dynamic/);
  assert.deepEqual(first.props.initialData.notifications, [{ id: "user-1" }]);
  assert.deepEqual(second.props.initialData.notifications, [{ id: "user-2" }]);
  fail = true;
  const failed = await page.default();
  assert.equal(failed.props.initialData.hasError, true);
  assert.deepEqual(failed.props.initialData.notifications, []);
  assert.equal(first.props.initialData.hasError, false);
});

function homeHarness(browser) {
  const state = [];
  const effects = [];
  const refs = [];
  let cursor = 0;
  let refCursor = 0;
  let currentIdentity = { id: "A", name: "QA lecturer", role: "lecturer" };
  let refetch = async () => ({ data: currentIdentity });
  let callback;
  let refreshes = 0;
  let unsubscribed = false;
  const router = { refresh: () => { refreshes++; } };
  const roles = load("src/utils/roles.ts");
  const component = load("src/components/home/PortalHome.tsx", {
    react: { ...React, useState: initial => { const i = cursor++; if (!(i in state)) state[i] = initial; return [state[i], value => { state[i] = value; }]; }, useEffect: effect => effects.push(effect), useRef: initial => { const i = refCursor++; return refs[i] ??= { current: initial }; } },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/image": () => null,
    "next/navigation": { useRouter: () => router },
    "@refinedev/core": { useGetIdentity: () => ({ data: currentIdentity, refetch: () => refetch() }) },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/utils/homeData": helper,
    "@/utils/roles": roles,
    "@/utils/announcement-access": load("src/utils/announcement-access.ts", { "@/utils/roles": roles }),
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/utils/supabase-client": { supabaseBrowserClient: { auth: { onAuthStateChange: fn => {
      callback = fn;
      return { data: { subscription: { unsubscribe: () => { unsubscribed = true; } } } };
    } } } },
  }, browser);
  const props = { initialUserId: "A", initialData: { ...helper.emptyHomeData(), notifications: [
    { id: "notice", title: "Account A notice", category: "GENERAL", published_at: "2026-12-06T18:00:00Z", is_pinned: false },
  ] } };
  return {
    props, effects,
    render(p = props) { cursor = 0; refCursor = 0; return renderToStaticMarkup(component.default(p)); },
    setIdentity(value) { currentIdentity = value; },
    setRefetch(value) { refetch = value; },
    auth: (...args) => callback(...args),
    refreshes: () => refreshes,
    unsubscribed: () => unsubscribed,
  };
}

test("home renders public SSR data and gates role actions through A to B to A and logout", async () => {
  const h = homeHarness();
  const initial = h.render();
  assert.ok(initial.includes("Account A notice"));
  assert.ok(!initial.includes("Đăng thông báo"));
  h.effects[0]();
  const cleanup = h.effects[1]();
  h.auth("INITIAL_SESSION", { user: { id: "A" } });
  assert.equal(h.refreshes(), 0);
  await new Promise(resolve => setTimeout(resolve, 5));
  assert.ok(h.render().includes("Account A notice"));
  assert.ok(h.render().includes("7/12/2026"));
  assert.ok(h.render().includes("Đăng thông báo"));
  h.auth("SIGNED_IN", { user: { id: "B" } });
  assert.ok(!h.render().includes("QA lecturer"));
  h.setIdentity({ id: "B", name: "QA organizer", role: "organizer" });
  await new Promise(resolve => setTimeout(resolve, 5));
  assert.ok(h.render().includes("QA organizer"));
  h.auth("SIGNED_IN", { user: { id: "A" } });
  assert.ok(!h.render().includes("QA organizer"));
  h.setIdentity({ id: "A", name: "QA lecturer", role: "lecturer" });
  await new Promise(resolve => setTimeout(resolve, 5));
  assert.ok(h.render().includes("QA lecturer"));
  h.auth("SIGNED_OUT", null);
  const pending = h.render();
  assert.ok(h.refreshes() >= 1);
  assert.ok(pending.includes("Account A notice"));
  assert.ok(!pending.includes("Đăng thông báo"));
  assert.ok(!pending.includes("QA lecturer"));
  const failed = h.render({ ...h.props, initialData: { ...helper.emptyHomeData(), hasError: true } });
  assert.ok(failed.includes("Một phần dữ liệu chưa tải được"));
  cleanup();
  assert.equal(h.unsubscribed(), true);
});

test("home ignores out-of-order identity responses across A to B to A", async () => {
  const h = homeHarness();
  const pending = [];
  h.setRefetch(() => new Promise(resolve => pending.push(resolve)));
  h.render();
  h.effects[0]();
  const cleanup = h.effects[1]();
  h.auth("INITIAL_SESSION", { user: { id: "A" } });
  await new Promise(resolve => setTimeout(resolve, 5));
  h.auth("SIGNED_IN", { user: { id: "B" } });
  await new Promise(resolve => setTimeout(resolve, 5));
  h.auth("SIGNED_IN", { user: { id: "A" } });
  await new Promise(resolve => setTimeout(resolve, 5));
  assert.equal(pending.length, 3);
  pending[1]({ data: { id: "B", name: "Stale B", role: "admin" } });
  pending[0]({ data: { id: "A", name: "Stale A", role: "lecturer" } });
  await new Promise(resolve => setImmediate(resolve));
  assert.ok(!h.render().includes("QA lecturer"));
  pending[2]({ data: { id: "A", name: "QA lecturer", role: "lecturer" } });
  await new Promise(resolve => setImmediate(resolve));
  assert.ok(h.render().includes("QA lecturer"));
  cleanup();
});
test("home keeps legacy code callback and recovery/error hash redirects", () => {
  for (const [search, hash, expected] of [
    ["?code=fixture-code&next=%2Fevents", "", "/auth/callback?code=fixture-code&next=%2Fevents"],
    ["", "#type=recovery&fixture=1", "/reset-password#type=recovery&fixture=1"],
    ["", "#error_code=expired", "/reset-password#error_code=expired"],
  ]) {
    const browser = { location: { search, hash, href: "" } };
    const effects = [];
    const redirect = load("src/components/home/RecoveryRedirect.tsx", { react: { useEffect: fn => effects.push(fn) } }, browser);
    redirect.default();
    effects[0]();
    assert.equal(browser.location.href, expected);
  }
});
