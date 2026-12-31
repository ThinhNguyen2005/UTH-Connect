import { readFileSync, writeFileSync } from "node:fs";
import { randomBytes, randomUUID, randomInt } from "node:crypto";
import { execFileSync } from "node:child_process";
const [statusPath, outputPath] = process.argv.slice(2);
function check(ok, code) { if (!ok) throw new Error(code); }
check(statusPath && outputPath, "QA_PATHS_REQUIRED");
for (const name of ["SUPABASE_ACCESS_TOKEN","SUPABASE_URL","DATABASE_URL","GROQ_API_KEY","OPENAI_API_KEY","VIETTEL_AI_API_KEY"]) {
  check(!process.env[name], "REMOTE_CREDENTIALS_NOT_ALLOWED");
}
const status = JSON.parse(readFileSync(statusPath, "utf8"));
const origin = new URL(status.API_URL);
const db = new URL(status.DB_URL);
check(origin.protocol === "http:" && ["127.0.0.1","localhost"].includes(origin.hostname) &&
  origin.port && origin.pathname === "/" && !origin.username && !origin.password && !origin.search && !origin.hash, "QA_LOCAL_API_ONLY");
check(["postgres:","postgresql:"].includes(db.protocol) && ["127.0.0.1","localhost"].includes(db.hostname) &&
  db.port && db.pathname === "/postgres" && !db.search && !db.hash, "QA_LOCAL_DB_ONLY");
const anon = status.PUBLISHABLE_KEY;
const admin = status.SERVICE_ROLE_KEY || status.SECRET_KEY;
check(typeof anon === "string" && anon.startsWith("sb_publishable_") && typeof admin === "string" && admin !== anon, "QA_LOCAL_KEYS_REQUIRED");

async function request(path, {token, key=anon, body, method="GET"}={}) {
  const url = new URL(path, origin);
  check(url.origin === origin.origin, "QA_LOCAL_HTTP_ONLY");
  const res = await fetch(url, {
    method, redirect:"error", signal:AbortSignal.timeout(15000),
    headers:{apikey:key, authorization:"Bearer "+(token || key), "content-type":"application/json"},
    ...(body ? {body:JSON.stringify(body)} : {}),
  });
  let value;
  try { value = await res.json(); } catch {}
  return [res.status, value];
}
async function createAuthUser(asAdmin = false) {
  const email = "buddy-android-"+randomUUID()+"@buddy-qa.example.edu.vn";
  const password = randomBytes(24).toString("base64url")+"!Aa7";
  const [created,user] = await request("/auth/v1/admin/users", {
    method:"POST",key:admin,body:{email,password,email_confirm:true,user_metadata:{displayName:"Synthetic Android QA"}},
  });
  check([200,201].includes(created) && typeof user?.id==="string" && /^[0-9a-f-]{36}$/i.test(user.id), "QA_USER_CREATE_FAILED");
  if (asAdmin) {
    // Bootstrap only a freshly created synthetic administrator in local postgres.
    // No student profile is edited by this SQL. Actual student approval is via RPC.
    const result=execFileSync("psql",["-X","-q","-t","-A","-v","ON_ERROR_STOP=1","-c",
      "update public.profiles set role='admin' where id='"+user.id+"'::uuid and email='"+email+"' returning id"],{
      env:{PATH:process.env.PATH,PGHOST:db.hostname,PGPORT:db.port,PGDATABASE:"postgres",
        PGUSER:decodeURIComponent(db.username),PGPASSWORD:decodeURIComponent(db.password),PGSSLMODE:"disable",PGCONNECT_TIMEOUT:"5"},
      encoding:"utf8",stdio:["ignore","pipe","pipe"],timeout:20000,
    }).trim();
    check(result===user.id,"QA_LOCAL_ADMIN_BOOTSTRAP_FAILED");
  }
  const [logged,session] = await request("/auth/v1/token?grant_type=password",{method:"POST",body:{email,password}});
  check(logged===200 && session?.user?.id===user.id && typeof session?.access_token==="string", "QA_USER_AUTH_FAILED");
  const token=session.access_token;
  const header=JSON.parse(Buffer.from(token.split(".")[0],"base64url").toString("utf8"));
  const claims=JSON.parse(Buffer.from(token.split(".")[1],"base64url").toString("utf8"));
  check(header.alg==="ES256" && claims.iss==="http://kong:8000/auth/v1", "QA_REAL_ASYMMETRIC_AUTH_REQUIRED");
  return {email,password,id:user.id,token};
}
const moderator=await createAuthUser(true);
async function createFixture() {
  const user=await createAuthUser();
  const studentId=String(randomInt(900_000_000,999_999_999));
  const [submitted,requestResult]=await request("/rest/v1/rpc/submit_student_verification_request",
    {method:"POST",token:user.token,body:{p_student_id:studentId}});
  check(submitted===200 && requestResult?.status==="PENDING" &&
    typeof requestResult?.request_id==="string", "QA_STUDENT_REQUEST_PENDING_REQUIRED");
  const [preRead,preRows]=await request("/rest/v1/profiles?select=student_id_verified,role&id=eq."+encodeURIComponent(user.id),{token:user.token});
  check(preRead===200 && preRows?.length===1 && preRows[0].student_id_verified===false && preRows[0].role==="student","QA_MUST_NOT_SELF_APPROVE");
  const [approved]=await request("/rest/v1/rpc/admin_review_student_verification",
    {method:"POST",token:moderator.token,body:{p_request_id:requestResult.request_id,p_decision:"APPROVED"}});
  check([200,204].includes(approved),"QA_REAL_ADMIN_APPROVAL_FAILED");
  const [read,rows]=await request("/rest/v1/profiles?select=student_id,student_id_verified,role&id=eq."+encodeURIComponent(user.id),{token:user.token});
  check(read===200 && Array.isArray(rows) && rows.length===1 &&
    rows[0].student_id===studentId && rows[0].student_id_verified===true && rows[0].role==="student","QA_ACTUAL_PROFILE_REQUIRED");
  return {email:user.email,password:user.password};
}
const a=await createFixture();
const b=await createFixture();
writeFileSync(outputPath, JSON.stringify({publishableKey:anon,a,b}), {mode:0o600,flag:"wx"});
console.log("Verified two isolated synthetic students using real Auth and actual pending student request + synthetic local admin approval. Credentials kept in runner-only file.");
