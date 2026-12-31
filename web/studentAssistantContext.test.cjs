const {test}=require("node:test");
const assert=require("node:assert/strict");
const fs=require("node:fs");
const path=require("node:path");
const ts=require("typescript");
const code=ts.transpileModule(fs.readFileSync(path.join(__dirname,"src/utils/studentAssistantContext.ts"),"utf8"),{
  compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}
}).outputText;
const mod={exports:{}};
new Function("module","exports",code)(mod,mod.exports);
const {StudentAssistantContextReceipt}=mod.exports;

test("local context receipt ignores wall skew and bounds expiry and repeated tokens monotonically",()=>{
  let elapsed=100;
  let wall=1_800_000_000_000;
  const receipt=new StudentAssistantContextReceipt(()=>elapsed);
  const ahead=`v2.${wall+302000}.opaque.signature`;
  assert.equal(receipt.receive(ahead),ahead);
  wall+=86400000;
  elapsed+=1000;
  assert.equal(receipt.activeToken(),ahead);
  const behind=`v1.${wall-60000}.opaque.signature`;
  assert.equal(receipt.receive(behind),behind);
  elapsed+=299999;
  assert.equal(receipt.receive(behind),behind);
  assert.equal(receipt.remainingMillis(),1);
  elapsed+=1;
  assert.equal(receipt.activeToken(),undefined);
  assert.equal(receipt.receive(behind),undefined);
  const fresh=`v2.${wall+300000}.fresh.signature`;
  assert.equal(receipt.receive(fresh),fresh);
  receipt.clear();
  assert.equal(receipt.activeToken(),undefined);
});

test("structural receipt validation keeps token opaque, denies invalid inputs and rollback",()=>{
  let elapsed=100;
  const receipt=new StudentAssistantContextReceipt(()=>elapsed);
  for(const invalid of [null, "", "v3.1.a.b", "v2.0.a.b", "v2.-1.a.b", "v2.+1.a.b", "v2.1.a", "v2.1..b", "v2.1.a.", "v2.1.a.b.c", "v2.1.a b.c", "v2.1.a.b=", "v2.99999999999999999999.a.b", `v2.1.${"a".repeat(3072)}.b`]){
    assert.equal(receipt.receive(invalid),undefined);
    assert.equal(receipt.activeToken(),undefined);
  }
  const valid="v2.1.opaque.signature";
  assert.equal(receipt.receive(valid),valid);
  elapsed=99;
  assert.equal(receipt.activeToken(),undefined);
  elapsed=101;
  assert.equal(receipt.receive(valid),undefined);
});
