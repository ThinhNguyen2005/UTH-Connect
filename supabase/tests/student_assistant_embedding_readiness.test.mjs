import assert from "node:assert/strict";
import test from "node:test";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";

if (!process.env.PGLITE_ROOT) throw new Error("PGLITE_ROOT required");
const [{PGlite}, {pg_trgm}, {vector}] = await Promise.all([
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href),
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/contrib/pg_trgm.js")).href),
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/vector/index.js")).href),
]);
const db = new PGlite({extensions:{pg_trgm, vector}});
await db.exec(`
 create role anon; create role authenticated; create role service_role bypassrls;
 create schema auth;
 create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
 create function auth.jwt() returns jsonb language sql stable as $$ select coalesce(nullif(current_setting('request.jwt.claims',true),''),'{}')::jsonb $$;
 grant usage on schema public,auth to anon,authenticated,service_role;
 grant execute on function auth.uid(),auth.jwt() to anon,authenticated,service_role;
`);
for (const migration of ["20261217193000_student_assistant_restricted_rag.sql","20261217213000_student_assistant_rag_corpus_seed.sql","20261218020000_student_assistant_hybrid_vector_rag.sql","20261231120500_uth_regulation_embedding_readiness.sql"]) {
  await db.exec(await readFile("supabase/migrations/"+migration,"utf8"));
}
test.after(()=>db.close());
const actor="10000000-0000-4000-8000-000000000099";
async function readReady(model, anonymous=false){
  await db.query("select set_config('request.jwt.claim.sub',$1,false)",[actor]);
  await db.query("select set_config('request.jwt.claims',$1,false)", [JSON.stringify({sub:actor,aud:"authenticated",role:"authenticated",is_anonymous:anonymous})]);
  await db.exec("set role authenticated");
  try{return (await db.query("select public.uth_regulation_embedding_readiness($1) as dims",[model])).rows[0].dims;}
  finally{await db.exec("reset role");}
}
test("actual in-process SQL readiness denies empty, partial, wrong model, mixed dimensions, anonymous; accepts same-model coverage only",async()=>{
  assert.equal(await readReady("VAI-Embedding-1B"),0);
  // Synthetic vectors test the readiness predicate, not retrieval quality.
  await db.exec("update public.uth_document_passages set embedding='[1,0]', embedding_model='VAI-Embedding-1B',embedded_at=now() where id='uth-aca-011'");
  assert.equal(await readReady("VAI-Embedding-1B"),0);
  await db.exec("update public.uth_document_passages set embedding='[1,0]', embedding_model='VAI-Embedding-1B',embedded_at=now() where review_status='APPROVED'");
  assert.equal(await readReady("VAI-Embedding-1B"),2);
  assert.equal(await readReady("OTHER"),0);
  assert.equal(await readReady("VAI-Embedding-1B",true),0);
  await db.exec("update public.uth_document_passages set embedding='[1,0,0]' where id='uth-aca-011'");
  assert.equal(await readReady("VAI-Embedding-1B"),0);
  await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='uth-aca-011'");
  assert.equal(await readReady("VAI-Embedding-1B"),2);
});
