const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const src = fs.readFileSync(path.join(__dirname, "src/components/assistant/StudentAssistantChat.tsx"), "utf8");
const code = ts.transpileModule(src, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, jsx: ts.JsxEmit.ReactJSX } }).outputText;

function find(node, predicate) {
  if (Array.isArray(node)) {
    for (const child of node) { const result = find(child, predicate); if (result) return result; }
  } else if (node && typeof node === "object" && node.props) {
    if (predicate(node)) return node;
    return find(node.props.children, predicate);
  }
  return null;
}

test("chat defaults provider consent off, retries the exact original request, and ignores stale responses after reset", async () => {
  const states = [], refs = [], effects = [];
  let stateCursor = 0, refCursor = 0, effectCursor = 0;
  const calls = [];
  const answers = [];
  const storage = new Map();
  global.localStorage = { getItem: k => storage.get(k), setItem: (k,v) => storage.set(k,v), removeItem: k => storage.delete(k) };
  global.window = { setTimeout() { return 1; }, clearTimeout() {} };
  global.fetch = (_url, init) => {
    const request = JSON.parse(init.body);
    calls.push(request);
    return new Promise(resolve => answers.push(resolve));
  };
  const react = {
    ...React,
    useState(initial) {
      const i = stateCursor++;
      if (!(i in states)) states[i] = initial;
      return [states[i], value => { states[i] = typeof value === "function" ? value(states[i]) : value; }];
    },
    useRef(initial) { const i = refCursor++; return refs[i] ?? (refs[i] = { current: initial }); },
    useEffect(effect) { const i = effectCursor++; if (!(i in effects)) effects[i] = effect; },
  };
  const user = { id: "account-a", role: "student", studentIdVerified: true };
  let elapsed = 0;
  const receiptSource=fs.readFileSync(path.join(__dirname,"src/utils/studentAssistantContext.ts"),"utf8");
  const receiptCode=ts.transpileModule(receiptSource,{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText;
  const receiptModule={exports:{}};
  new Function("module","exports",receiptCode)(receiptModule,receiptModule.exports);
  class TestReceipt extends receiptModule.exports.StudentAssistantContextReceipt {
    constructor(){super(()=>elapsed);}
  }
  const deps = {
    react, "next/link": { default: () => null }, "next/image": { default: () => null },
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@refinedev/core": { useGetIdentity: () => ({ data: user }) },
    "@/utils/studentAssistantClarification": { validatedAssistantClarification: () => null, validatedAssistantSummary: () => null },
    "@/utils/studentAssistantContext": { StudentAssistantContextReceipt: TestReceipt },
  };
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(id => deps[id] ?? require(id), mod, mod.exports);
  const root = mod.exports.StudentAssistantChat();
  const session = root.type;
  const render = () => { stateCursor = refCursor = effectCursor = 0; return session(root.props); };
  const settle = () => new Promise(resolve => setImmediate(resolve));
  const byLabel = label => find(render(), n => n.props["aria-label"] === label);
  const byText = label => find(render(), n => n.type === "button" && n.props.children === label);
  render(); effects[0]();
  byLabel("Mở UTH AI").props.onClick();
  const input = () => byLabel("Nhập câu hỏi cho UTH AI");
  input().props.onChange({ target: { value: "first" } });
  find(render(), n => n.type === "form").props.onSubmit({ preventDefault() {} });
  assert.equal(calls[0].groqConsent, false);
  assert.equal(calls[0].viettelConsent, false);
  assert.equal(calls[0].providerConsentVersion, 1);
  assert.equal(calls[0].expectedUserId, "account-a");
  input().props.onChange({ target: { value: "next draft" } });
  answers[0]({ ok: false, status: 503 });
  await settle();
  byText("Thử lại câu hỏi").props.onClick();
  assert.deepEqual(calls[1], calls[0]);
  assert.equal(input().props.value, "next draft");
  byText("Cuộc trò chuyện mới").props.onClick();
  answers[1]({ ok: true, json: async () => ({ requestId: calls[1].requestId, items: [], messageCode: "SEARCH_MATCHES", status: "EXACT_MATCH", context: "old-context" }) });
  await settle();
  assert.equal(input().props.value, "");
  assert.equal(find(render(), n => n.props.children === "first"), null);
  // Fill the actual UI past its RAM limit; keep exactly four prior completed pairs
  // and one current pair. A failed current turn remains present for exact retry.
  const sendQuestion = text => {
    input().props.onChange({ target: { value: text } });
    find(render(), n => n.type === "form").props.onSubmit({ preventDefault() {} });
  };
  const answerLatest = (context, followUp = "follow-up") => answers.at(-1)({
    ok: true,
    json: async () => ({ requestId: calls.at(-1).requestId, items: [], messageCode: "SEARCH_MATCHES",
      status: "EXACT_MATCH", context, followUps: [followUp] }),
  });
  const token = expiry => `v2.${expiry}.payload.signature`;
  const originalNow = Date.now;
  let now = originalNow();
  Date.now = () => now;
  try {
    for (let i = 1; i <= 6; i++) {
      sendQuestion(`bounded-question-${i}`);
      answerLatest(token(now + 302_000), `follow-up-${i}`);
      await settle();
    }
    assert.equal(find(render(), n => n.props.children === "bounded-question-1"), null);
    for (let i = 2; i <= 6; i++) assert.ok(find(render(), n => n.props.children === `bounded-question-${i}`));
    assert.equal(byText("follow-up-2").props.disabled, true);
    assert.equal(byText("follow-up-6").props.disabled, false);
    sendQuestion("pending-seven");
    answers.at(-1)({ ok: false, status: 503 });
    await settle();
    assert.ok(find(render(), n => n.props.children === "pending-seven"));
    assert.equal(find(render(), n => n.props.children === "bounded-question-2"), null);
    const failed = calls.at(-1);
    byText("Thử lại câu hỏi").props.onClick();
    assert.deepEqual(calls.at(-1), failed);
    answerLatest(token(now + 60_000), "expiry-followup");
    await settle();
    now += 86_400_000;
    assert.equal(byText("expiry-followup").props.disabled, false, "wall change does not expire receipt");
    elapsed += 300_000;
    assert.equal(byText("expiry-followup").props.disabled, true);
    byText("expiry-followup").props.onClick();
    assert.equal(input().props.value, "");
    byText("expiry-followup").props.onClick();
    assert.equal(input().props.value, "");
    sendQuestion("after-expiry");
    assert.equal(calls.at(-1).context, undefined);
    answerLatest(token(now - 60_000));
    await settle();
    sendQuestion("retry-context-expiry");
    const priorCallCount=calls.length;
    assert.ok(calls.at(-1).context,"server clock behind still accepts structural receipt");
    answers.at(-1)({ok:false,status:503});
    await settle();
    elapsed+=300000;
    byText("Thử lại câu hỏi").props.onClick();
    assert.equal(calls.length,priorCallCount,"expired context cannot be replayed by retry");
    assert.equal(input().props.value,"retry-context-expiry");
    byText("Cuộc trò chuyện mới").props.onClick();
    assert.equal(find(render(), n => n.props.children === "after-expiry"), null);
    sendQuestion("after-reset");
    assert.equal(calls.at(-1).context, undefined);
    answerLatest(undefined);
    await settle();
  } finally {
    Date.now = originalNow;
  }

  user.id = "account-b";
  const changed = mod.exports.StudentAssistantChat();
  assert.notEqual(changed.key, root.key);
  delete global.localStorage;
  delete global.window;
});
