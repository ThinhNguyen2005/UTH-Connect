const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const src = fs.readFileSync(path.join(__dirname, "src/utils/studentAssistantClarification.ts"), "utf8");
const code = ts.transpileModule(src, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText;
const mod = { exports: {} };
new Function("module", "exports", code)(mod, mod.exports);
const { validatedAssistantClarification, validatedAssistantSummary } = mod.exports;
const clarificationText = "Bạn học khóa nào và chương trình nào?";
const tuition = { topic: "UTH_REGULATION", status: "INSUFFICIENT_EVIDENCE", messageCode: "REGULATION_INSUFFICIENT_EVIDENCE", regulationHint: "TUITION_PRICE", items: [], citations: [], clarificationText };

test("validated clarification shows tuition prompt and generic context prompt without claiming grounded answer", () => {
  assert.equal(validatedAssistantClarification(tuition), clarificationText);
  assert.equal(validatedAssistantClarification({ ...tuition, status: "SOURCE_UNAVAILABLE", messageCode: "REGULATION_SOURCE_UNAVAILABLE" }), clarificationText);
  assert.equal(validatedAssistantClarification({ status: "NEEDS_CLARIFICATION", messageCode: "SEARCH_CLARIFY", context: "v2.fixture", items: [], citations: [], clarificationText }), clarificationText);
});

test("clarification rejects ungrounded envelopes, evidence mixing, missing context, unsafe text and mislabelled status", () => {
  for (const patch of [
    { topic: "HOUSING_SEARCH" }, { regulationHint: "CREDIT_MEANING" },
    { messageCode: "SEARCH_MATCHES" }, { status: "EXACT_MATCH" },
    { items: [{}] }, { citations: [{}] }, { parts: [{}] }, { aiSummary: "A summary" },
    { clarificationText: "a".repeat(361) }, { clarificationText: "https://example.invalid" },
    { clarificationText: "0912345678" }, { clarificationText: "<script>x</script>" },
    { clarificationText: "" }, { clarificationText: undefined },
  ]) assert.equal(validatedAssistantClarification({ ...tuition, ...patch }), null, JSON.stringify(patch));
  assert.equal(validatedAssistantClarification({ status: "NEEDS_CLARIFICATION", messageCode: "SEARCH_CLARIFY", items: [], citations: [], clarificationText }), null);
  assert.equal(validatedAssistantClarification({ status: "NEEDS_CLARIFICATION", messageCode: "SEARCH_CLARIFY", context: "v2.fixture", topic: "BLOCKED", items: [], citations: [], clarificationText }), null);
  const chat = fs.readFileSync(path.join(__dirname, "src/components/assistant/StudentAssistantChat.tsx"), "utf8");
  assert.match(chat, /validatedAssistantClarification\(data\) \?\?/);
});

test("new academic capability accepts only explicit regulation non-evidence envelopes", () => {
  const academic = { topic: "UTH_REGULATION", items: [], citations: [], clarificationText };
  for (const [status, messageCode] of [
    ["NEEDS_CLARIFICATION", "SEARCH_CLARIFY"],
    ["INSUFFICIENT_EVIDENCE", "REGULATION_INSUFFICIENT_EVIDENCE"],
    ["SOURCE_UNAVAILABLE", "REGULATION_SOURCE_UNAVAILABLE"],
  ]) {
    assert.equal(validatedAssistantClarification({ ...academic, status, messageCode }), clarificationText);
    assert.equal(validatedAssistantClarification({ ...academic, status, messageCode, citations: [{}] }), null);
    assert.equal(validatedAssistantClarification({ ...academic, status, messageCode, aiSummary: "claim" }), null);
    assert.equal(validatedAssistantClarification({ ...academic, status, messageCode, topic: "HOUSING_SEARCH" }), null);
  }
});


test("extended summary is restricted to validated source-backed academic envelopes",()=>{
  const summary="Nội dung quy định ".repeat(40).trim();
  const academic={topic:"UTH_REGULATION",status:"EXACT_MATCH",messageCode:"REGULATION_SOURCE_MATCH",items:[],citations:[{}],aiSummary:summary};
  assert.equal(validatedAssistantSummary(academic,1),summary);
  for (const patch of [
    {topic:"BOOK_SEARCH"},{status:"INSUFFICIENT_EVIDENCE"},{messageCode:"SEARCH_MATCHES"},{items:[{}]},
    {parts:[{}]},{aiSummary:"a".repeat(1001)},{aiSummary:"https://evil.invalid"},
  ]) assert.equal(validatedAssistantSummary({...academic,...patch},1),null,JSON.stringify(patch));
  assert.equal(validatedAssistantSummary(academic,0),null);
  assert.equal(validatedAssistantSummary({...academic,citations:[{},{}]},1),null);
  assert.equal(validatedAssistantSummary({topic:"BOOK_SEARCH",status:"EXACT_MATCH",items:[{}],citations:[],aiSummary:"a".repeat(361)},0),null);
});
