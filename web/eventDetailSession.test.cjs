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
const tick = () => new Promise(resolve => setImmediate(resolve));
const event = id => ({ id, title: id, status: "PUBLISHED", start_at: "2099-01-01T00:00:00Z", end_at: "2099-01-02T00:00:00Z", registration_deadline: null, current_registered: 0, max_participants: 10 });

function harness() {
  const states = [], refs = [], requests = [];
  let cursor = 0, refCursor = 0;
  let identity = { id: "A" }, id = "event-A", effect, cleanup, loader;
  const pending = (kind, filters) => new Promise((resolve, reject) => requests.push({ kind, filters, resolve, reject }));
  const client = {
    from: table => {
      const filters = [];
      return { select() { return this; }, eq(...args) { filters.push(args); return this; }, maybeSingle() { return pending(table, filters); } };
    },
    rpc: (_fn, args) => pending("join", args),
  };
  const component = load("src/app/events/[id]/page.tsx", {
    react: { ...React,
      useState: initial => { const i = cursor++; if (!(i in states)) states[i] = initial; return [states[i], value => { states[i] = typeof value === "function" ? value(states[i]) : value; }]; },
      useRef: initial => { const i = refCursor++; return refs[i] ?? (refs[i] = { current: initial }); },
      useCallback: fn => { loader = fn; return fn; },
      useEffect: fn => { effect = fn; },
    },
    "next/link": () => null, "next/image": () => null,
    "next/navigation": { useParams: () => ({ id }), useRouter: () => ({ push() {} }) },
    "@refinedev/core": { useGetIdentity: () => ({ data: identity }) },
    "@/components/layout/PortalLayout": { PortalLayout: () => null },
    "@/utils/supabase-client": { supabaseBrowserClient: client },
    "@/utils/eventQr": load("src/utils/eventQr.ts"),
    "@/utils/eventTime": load("src/utils/eventTime.ts"),
    "@/utils/errorMessage": load("src/utils/errorMessage.ts"),
    "lucide-react": new Proxy({}, { get: () => () => null }),
  });
  return {
    states, requests,
    render(user = identity, eventId = id) { identity = user; id = eventId; cursor = refCursor = 0; return component.default(); },
    runEffect() { if (cleanup) cleanup(); cleanup = effect(); },
    load: () => loader(),
    dispose() { if (cleanup) cleanup(); },
  };
}

async function ready(h, registered = false) {
  h.render(); h.runEffect();
  h.requests[0].resolve({ data: event("event-A"), error: null }); await tick();
  h.requests[1].resolve({ data: registered ? { event_id: "event-A" } : null, error: null }); await tick();
}
function joinButton(tree) {
  if (!tree || typeof tree !== "object") return null;
  if (tree.type === "button" && tree.props.onClick && typeof tree.props.disabled === "boolean") return tree;
  const children = React.Children.toArray(tree.props?.children);
  for (const child of children) { const found = joinButton(child); if (found) return found; }
  return null;
}

test("event detail clears a prior ticket when identity becomes guest", async () => {
  const h = harness(); await ready(h, true);
  h.render(null); h.runEffect();
  h.requests[2].resolve({ data: event("event-A"), error: null }); await tick();
  assert.equal(h.states[1], false);
  assert.equal(h.states[2], false);
  h.dispose();
});

test("old registration response cannot mark another user's event as registered", async () => {
  const h = harness(); h.render(); h.runEffect();
  h.requests[0].resolve({ data: event("event-A"), error: null }); await tick();
  const oldRegistration = h.requests[1];
  h.render({ id: "B" }, "event-B"); h.runEffect();
  h.requests[2].resolve({ data: event("event-B"), error: null }); await tick();
  h.requests[3].resolve({ data: null, error: null }); await tick();
  oldRegistration.resolve({ data: { event_id: "event-A" }, error: null }); await tick();
  assert.equal(h.states[0].id, "event-B");
  assert.equal(h.states[1], false);
  h.dispose();
});

test("old join success cannot increment or mark a newly opened event", async () => {
  const h = harness(); await ready(h);
  const joining = joinButton(h.render()).props.onClick();
  const oldJoin = h.requests[2];
  h.render({ id: "B" }, "event-B"); h.runEffect();
  h.requests[3].resolve({ data: event("event-B"), error: null }); await tick();
  h.requests[4].resolve({ data: null, error: null }); await tick();
  oldJoin.resolve({ error: null }); await joining;
  assert.equal(h.requests[5].kind, "events");
  assert.deepEqual(h.requests[5].filters, [["id", "event-B"]]);
  h.requests[5].resolve({ data: event("event-B"), error: null }); await tick();
  assert.ok(h.requests[6].filters.some(([key, value]) => key === "user_id" && value === "B"));
  h.requests[6].resolve({ data: { event_id: "event-B" }, error: null }); await tick();
  assert.equal(h.states[0].current_registered, 0);
  assert.equal(h.states[1], true);
  assert.equal(h.states[4], null);
  h.dispose();
});

test("rapid join clicks send only one RPC and rejected RPC releases busy state", async () => {
  const h = harness(); await ready(h);
  const onClick = joinButton(h.render()).props.onClick;
  const first = onClick();
  const second = onClick();
  assert.equal(h.requests.filter(r => r.kind === "join").length, 1);
  h.requests[2].reject(new Error("Failed to fetch"));
  await Promise.all([first, second]);
  assert.equal(h.states[3], false);
  assert.equal(h.states[4].kind, "error");
  h.dispose();
});

test("stale event fetch is ignored before it can start an old user's registration query", async () => {
  const h = harness(); h.render(); h.runEffect();
  h.render({ id: "B" }, "event-B"); h.runEffect();
  h.requests[0].resolve({ data: event("event-A"), error: null }); await tick();
  assert.equal(h.requests.length, 2);
  assert.equal(h.states[0], null);
  h.requests[1].resolve({ data: event("event-B"), error: null }); await tick();
  h.requests[2].resolve({ data: { event_id: "event-B" }, error: null }); await tick();
  assert.equal(h.states[0].id, "event-B");
  assert.equal(h.states[1], true);
  h.dispose();
});

test("load failure releases loading and a retry can recover", async () => {
  const h = harness(); h.render();
  const first = h.load();
  h.requests[0].reject(new Error("Failed to fetch"));
  await assert.doesNotReject(() => first);
  assert.equal(h.states[2], false);
  assert.equal(h.states[4].kind, "error");
  const retry = h.load();
  h.requests[1].resolve({ data: event("event-A"), error: null }); await tick();
  h.requests[2].resolve({ data: null, error: null }); await retry;
  assert.equal(h.states[0].id, "event-A");
  assert.equal(h.states[4], null);
  assert.equal(h.states[2], false);
});

test("current event join success still marks the ticket and increments the current count", async () => {
  const h = harness(); await ready(h);
  const joining = joinButton(h.render()).props.onClick();
  h.requests[2].resolve({ error: null }); await joining;
  assert.equal(h.states[1], true);
  assert.equal(h.states[0].current_registered, 1);
  assert.equal(h.states[4].kind, "success");
  assert.equal(h.states[3], false);
  h.dispose();
});
