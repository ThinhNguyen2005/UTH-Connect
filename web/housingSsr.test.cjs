const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function load(file, mocks = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, file), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(
    name => Object.hasOwn(mocks, name) ? mocks[name] : require(name), mod, mod.exports,
  );
  return mod.exports;
}

test("housing query allows known campus values only and retains OPEN plus legacy campus matching", async () => {
  const { normalizeHousingCampus, fetchHousingListings } = load("src/utils/housingListings.ts");
  for (const input of [undefined, null, ["CS2_THU_DUC"], "ALL", "CS2_THU_DUC,status.eq.PENDING"]) {
    assert.equal(normalizeHousingCampus(input), "ALL");
  }
  assert.equal(normalizeHousingCampus("CS2_THU_DUC"), "CS2_THU_DUC");
  const calls = [];
  const query = {
    select() { return this; }, order() { return this; },
    eq(...args) { calls.push(args); return this; },
    or(value) { calls.push(value); return this; },
    returns: async () => ({ data: [{ id: "approved" }], error: null }),
  };
  const rows = await fetchHousingListings({ from: () => query }, "CS2_THU_DUC");
  assert.deepEqual(rows, [{ id: "approved" }]);
  assert.deepEqual(calls, [["status", "OPEN"], "campus.eq.CS2_THU_DUC,campus.eq.CS2"]);
  query.returns = async () => ({ data: null, error: new Error("denied") });
  await assert.rejects(() => fetchHousingListings({ from: () => query }), /denied/);
});

test("housing server page uses each request's client and normalizes the URL filter", async () => {
  const helper = load("src/utils/housingListings.ts");
  let count = 0;
  const seen = [];
  const page = load("src/app/housing/page.tsx", {
    "@/components/housing/HousingListings": () => null,
    "@/utils/supabase-server": { createClient: () => {
      const id = `user-${++count}`;
      return { id, auth: { getUser: async () => ({ data: { user: { id } } }) } };
    } },
    "@/utils/housingListings": { ...helper, fetchHousingListings: async (client, campus) => {
      seen.push([client.id, campus]);
      return [{ id: client.id }];
    } },
  });
  const a = await page.default({ searchParams: { campus: "CS3_TO_KY" } });
  const b = await page.default({ searchParams: { campus: "invalid" } });
  assert.equal(page.dynamic, "force-dynamic");
  assert.deepEqual(seen, [["user-1", "CS3_TO_KY"], ["user-2", "ALL"]]);
  assert.deepEqual(a.props.initialPosts, [{ id: "user-1" }]);
  assert.deepEqual(b.props.initialPosts, [{ id: "user-2" }]);
});

test("housing hides old session rows until refreshed server props arrive, without an initial duplicate refresh", () => {
  const effects = [];
  let cursor = 0;
  let currentUserId;
  let callback;
  let refreshes = 0;
  let unsubscribed = false;
  const router = { refresh: () => { refreshes++; } };
  const component = load("src/components/housing/HousingListings.tsx", {
    react: { ...React, useState: initial => cursor++ === 0
      ? [currentUserId, value => { currentUserId = value; }]
      : [initial, () => {}], useEffect: effect => effects.push(effect) },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/navigation": { useRouter: () => router },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/utils/zaloUrl": { getSafeHttpsImages: () => [] },
    "@/utils/supabase-client": { supabaseBrowserClient: { auth: { onAuthStateChange: fn => {
      callback = fn;
      return { data: { subscription: { unsubscribe: () => { unsubscribed = true; } } } };
    } } } },
  });
  const props = { initialPosts: [{ id: "1", title: "Account A listing", type: "ROOM_FOR_RENT" }], initialError: null, initialUserId: "A", selectedCampus: "ALL" };
  const render = p => { cursor = 0; return renderToStaticMarkup(component.default(p)); };
  assert.ok(!render(props).includes("Account A listing"));
  const cleanup = effects[0]();
  callback("INITIAL_SESSION", { user: { id: "A" } });
  assert.ok(render(props).includes("Account A listing"));
  assert.equal(refreshes, 0);
  callback("SIGNED_IN", { user: { id: "B" } });
  assert.equal(refreshes, 1);
  const pending = render(props);
  assert.ok(!pending.includes("Account A listing"));
  assert.ok(pending.includes("Đang tải tin trọ"));
  const failed = render({ ...props, initialUserId: null, initialPosts: [], initialError: "Server unavailable" });
  assert.ok(failed.includes("Server unavailable"));
  assert.ok(!failed.includes("Account A listing"));
  assert.ok(render({ ...props, initialUserId: "B", initialPosts: [] }).includes("Chưa có tin đã duyệt"));
  cleanup();
  assert.equal(unsubscribed, true);
});

test("housing detail refreshes router cache only when mark_housing_listing_fulfilled succeeds", async () => {
  const states = [];
  let cursor = 0;
  let refreshes = 0;
  let rpcResult = { error: null };
  const effects = [];
  const page = load("src/app/housing/[id]/page.tsx", {
    react: {
      ...React,
      useState: initial => {
        const i = cursor++;
        if (!(i in states)) states[i] = initial;
        return [states[i], v => { states[i] = typeof v === "function" ? v(states[i]) : v; }];
      },
      useEffect: fn => effects.push(fn),
    },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/navigation": { useRouter: () => ({ refresh: () => { refreshes++; } }) },
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => React.createElement("div", null, children) },
    "@/utils/campusReference": { isReferencePoint: () => false },
    "@/utils/zaloUrl": { getSafeHttpsImages: () => [], resolveHousingZaloUrl: () => null },
    "@/utils/supabase-client": {
      supabaseBrowserClient: {
        from: () => ({ select() { return this; }, eq() { return this; }, maybeSingle: async () => ({ data: null, error: null }) }),
        rpc: async () => rpcResult,
      },
    },
  });

  // Render once to initialize state slots, then populate post(0) and viewer(5) as post owner.
  page.default({ params: { id: "h-1" } });
  states[0] = {
    id: "h-1", author_id: "user-1", title: "Phòng test", status: "OPEN",
    type: "ROOM_FOR_RENT", campus: "CS1_QUANG_TRUNG", address_label: "Q.Bình Thạnh",
    monthly_rent_vnd: 2000000, deposit_vnd: 0, utilities_included: true, area_m2: 20,
    available_slots: 2, gender_preference: "ANY", amenities: [], contact_phone: "0901234567",
    contact_zalo_enabled: false, contact_zalo_url: null, images: [], description: "",
    host_name: "Host", host_student_id: "123", verified: true, schedule_note: "",
    latitude: null, longitude: null, created_at: "2026-12-08T00:00:00Z",
  };
  states[1] = false; // loading
  states[5] = { id: "user-1", role: "student", studentIdVerified: true }; // viewer
  cursor = 0;
  const tree = page.default({ params: { id: "h-1" } });

  function findFulfillBtn(node) {
    if (!node || typeof node !== "object") return null;
    if (node.type === "button" && JSON.stringify(node.props?.children).includes("hết phòng")) return node;
    for (const c of React.Children.toArray(node.props?.children)) {
      const found = findFulfillBtn(c);
      if (found) return found;
    }
    return null;
  }
  const btn = findFulfillBtn(tree);
  assert.ok(btn);

  // Error case must not refresh router cache.
  rpcResult = { error: { message: "failed" } };
  await btn.props.onClick();
  assert.equal(refreshes, 0);

  // Success case must call router.refresh().
  rpcResult = { error: null };
  await btn.props.onClick();
  assert.equal(refreshes, 1);
});
