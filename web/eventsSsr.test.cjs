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

test("event list preserves published/future/deadline filters and scopes tickets to the verified UID", async () => {
  const { fetchEventListings, normalizeEventCampus } = load("src/utils/eventListings.ts");
  for (const input of [null, undefined, ["CS1"], "CS1,status.eq.DRAFT"]) assert.equal(normalizeEventCampus(input), "ALL");
  assert.equal(normalizeEventCampus("CS2"), "CS2");
  const calls = [];
  let registrationError = null;
  const client = { from: table => {
    calls.push(["from", table]);
    return {
      select() { return this; }, order() { return this; },
      eq(...args) { calls.push([table, ...args]); return this; },
      gt(...args) { calls.push([table, "gt", ...args]); return this; },
      or(value) { calls.push([table, "or", value]); return this; },
      returns: async () => ({ data: table === "events" ? [{ id: "event-1" }] : [{ event_id: "event-1" }], error: table === "registrations" ? registrationError : null }),
    };
  } };
  const now = "2026-12-07T00:00:00Z";
  const result = await fetchEventListings(client, "verified-uid", "CS2", now);
  assert.deepEqual(result.registeredEventIds, ["event-1"]);
  for (const expected of [
    ["events", "status", "PUBLISHED"], ["events", "campus", "CS2"],
    ["events", "gt", "start_at", now],
    ["events", "or", `registration_deadline.is.null,registration_deadline.gt.${now}`],
    ["registrations", "user_id", "verified-uid"], ["registrations", "status", "REGISTERED"],
  ]) assert.ok(calls.some(call => JSON.stringify(call) === JSON.stringify(expected)));
  calls.length = 0;
  const guest = await fetchEventListings(client, null, "ALL", now);
  assert.deepEqual(guest.registeredEventIds, []);
  assert.ok(!calls.some(call => call.includes("registrations")));
  registrationError = new Error("registrations unavailable");
  await assert.rejects(() => fetchEventListings(client, "verified-uid", "ALL", now), /registrations unavailable/);
});

test("event server page uses independent session clients, and query errors become a retry state", async () => {
  const helper = load("src/utils/eventListings.ts");
  let count = 0;
  let fail = false;
  const seen = [];
  const page = load("src/app/events/page.tsx", {
    "@/components/events/EventsList": () => null,
    "@/utils/supabase-server": { createClient: () => {
      const id = `user-${++count}`;
      return { id, auth: { getUser: async () => ({ data: { user: { id } } }) } };
    } },
    "@/utils/eventListings": { ...helper, fetchEventListings: async (client, uid, campus) => {
      seen.push([client.id, uid, campus]);
      if (fail) throw new Error("internal diagnostic");
      return { events: [], registeredEventIds: [uid] };
    } },
  });
  const first = await page.default({ searchParams: { campus: "CS2" } });
  const second = await page.default({});
  assert.equal(page.dynamic, "force-dynamic");
  assert.deepEqual(seen, [["user-1", "user-1", "CS2"], ["user-2", "user-2", "ALL"]]);
  assert.deepEqual(first.props.initialData.registeredEventIds, ["user-1"]);
  assert.deepEqual(second.props.initialData.registeredEventIds, ["user-2"]);
  fail = true;
  const failed = await page.default({});
  assert.deepEqual(failed.props.initialData, { events: [], registeredEventIds: [] });
  assert.ok(failed.props.initialError && !failed.props.initialError.includes("internal diagnostic"));
});

test("event client gates tickets and role actions across A to B to A without duplicate initial refresh", async () => {
  const effects = [];
  const state = [];
  const refs = [];
  let cursor = 0;
  let refCursor = 0;
  let currentIdentity = { id: "A", role: "organizer" };
  let authCallback;
  let refreshes = 0;
  let onCheckInSuccess;
  let unsubscribed = false;
  const router = { refresh: () => { refreshes++; } };
  const component = load("src/components/events/EventsList.tsx", {
    react: { ...React, useState: initial => { const i = cursor++; if (!(i in state)) state[i] = initial; return [state[i], value => { state[i] = value; }]; }, useEffect: effect => effects.push(effect), useRef: initial => { const i = refCursor++; return refs[i] ??= { current: initial }; } },
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/image": () => null,
    "next/navigation": { useRouter: () => router },
    "@refinedev/core": { useGetIdentity: () => ({ data: currentIdentity, refetch: async () => ({ data: currentIdentity }) }) },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/utils/roles": load("src/utils/roles.ts"),
    "@/components/layout/PortalLayout": { PortalLayout: ({ children }) => children },
    "@/components/events/TwoWayQrScannerModal": { TwoWayQrScannerModal: props => {
      onCheckInSuccess = props.onCheckInSuccess;
      return React.createElement("span", null, "QR scanner");
    } },
    "@/utils/supabase-client": { supabaseBrowserClient: { auth: { onAuthStateChange: callback => {
      authCallback = callback;
      return { data: { subscription: { unsubscribe: () => { unsubscribed = true; } } } };
    } } } },
  });
  const props = { initialUserId: "A", initialError: null, selectedCampus: "ALL", initialData: {
    events: [{ id: "1", title: "Event", start_at: "2026-12-08T00:00:00Z", max_participants: 100 }], registeredEventIds: ["1"],
  } };
  const render = p => { cursor = 0; refCursor = 0; return renderToStaticMarkup(component.default(p)); };
  const first = render(props);
  assert.ok(!first.includes("Đã có vé"));
  assert.ok(!first.includes("Quản lý sự kiện"));
  const cleanup = effects[0]();
  authCallback("INITIAL_SESSION", { user: { id: "A" } });
  await new Promise(resolve => setTimeout(resolve, 5));
  state[3] = true;
  assert.ok(render(props).includes("Đã có vé"));
  assert.ok(render(props).includes("QR scanner"));
  assert.equal(refreshes, 0);
  onCheckInSuccess();
  assert.equal(refreshes, 1);
  authCallback("SIGNED_IN", { user: { id: "B" } });
  assert.ok(!render(props).includes('href="/admin/events"'));
  currentIdentity = { id: "B", role: "organizer" };
  await new Promise(resolve => setTimeout(resolve, 5));
  assert.ok(render(props).includes('href="/admin/events"'));
  assert.ok(!render(props).includes("\u0110\u00e3 c\u00f3 v\u00e9"));
  authCallback("SIGNED_IN", { user: { id: "A" } });
  assert.ok(!render(props).includes('href="/admin/events"'));
  currentIdentity = { id: "A", role: "organizer" };
  await new Promise(resolve => setTimeout(resolve, 5));
  assert.ok(render(props).includes("\u0110\u00e3 c\u00f3 v\u00e9"));
  authCallback("SIGNED_OUT", null);
  const after = render(props);
  assert.ok(!after.includes("Đã có vé"));
  assert.ok(!after.includes("QR scanner"));
  assert.ok(!after.includes("Quản lý sự kiện"));
  assert.equal(state[3], false);
  const error = render({ ...props, initialError: "Server unavailable" });
  assert.ok(error.includes("Server unavailable"));
  assert.ok(error.includes("Thử lại"));
  cleanup();
  assert.equal(unsubscribed, true);
});
