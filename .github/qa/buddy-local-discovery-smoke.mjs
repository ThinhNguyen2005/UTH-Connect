import { readFileSync, appendFileSync } from "node:fs";
import { randomBytes, randomUUID, randomInt } from "node:crypto";
import { execFileSync } from "node:child_process";
const [statusPath] = process.argv.slice(2);
function check(ok, code) { if (!ok) throw new Error(code); }
check(statusPath && process.env.CI === "true" && process.env.BUDDY_DISPOSABLE_DISCOVERY_QA === "1", "QA_DISPOSABLE_RUNNER_REQUIRED");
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
  users.push(user.id);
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
const users=[];
let moderator;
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
  return user;
}

const fixtures={housing_posts:[], book_listings:[], events:[], lost_found_items:[]};
const results=[];
const lit=x=>x===null?"NULL":typeof x==="number"?String(x):typeof x==="boolean"?String(x):"'"+String(x).replaceAll("'","''")+"'";
function sql(query){
  return execFileSync("psql",["-X","-q","-t","-A","-v","ON_ERROR_STOP=1","-c",query],{
    env:{PATH:process.env.PATH,PGHOST:db.hostname,PGPORT:db.port,PGDATABASE:"postgres",PGUSER:decodeURIComponent(db.username),PGPASSWORD:decodeURIComponent(db.password),PGSSLMODE:"disable",PGCONNECT_TIMEOUT:"5"},
    encoding:"utf8",stdio:["ignore","pipe","pipe"],timeout:20000
  }).trim();
}
function record(id,ok){
  results.push({id,ok:!!ok});
  console.log(id+": "+(ok?"PASS":"FAIL"));
}
function insert(table,fields){
  const id=randomUUID(); fixtures[table].push(id);
  const columns=["id",...Object.keys(fields)];
  const values=[id,...Object.values(fields)];
  sql("begin; "+(table==="housing_posts"?"select set_config('housing.bypass_guard','on',true); ":"")+"insert into public."+table+"("+columns.join(",")+") values("+values.map(lit).join(",")+"); commit;");
  return id;
}
const privacyMarker="QA_PRIVATE_CONTACT_NOT_FOR_BUDDY";
function noPrivate(p){
  return !JSON.stringify(p??{}).includes(privacyMarker) && !(p?.items??[]).some(i=>Object.keys(i).some(k=>/contact|phone|email|studentId|hostName|sellerName|description|addressLabel|userId|authorId/i.test(k)));
}
const exactIds=(p,ids)=>Array.isArray(p?.items)&&p.items.length===ids.length&&new Set(p.items.map(i=>i.id)).size===ids.length&&ids.every(id=>p.items.some(i=>i.id===id));
const hasFilter=(p,field,value)=>p.appliedFilters?.some(f=>f.field===field&&f.value===value&&f.preference==="REQUIRED");
function searchOkay(p,topic,ids){
  return p?.topic===topic&&["EXACT_MATCH","PARTIAL","ALTERNATIVES"].includes(p.status)&&p.items.every(i=>i.topic===topic)&&exactIds(p,ids)&&p.items.length<=5&&p.usedGroq===false&&noPrivate(p)&&typeof p.context==="string";
}
async function ask(id,user,question,assertion,context,cap=true){
  const [http,p]=await request("/functions/v1/student-assistant?documentCitations=1&aiAnswer=1&smartClarify=1&tuitionClarification=1"+(cap?"&academicClarification=1&academicAnswer=1":""),{
    token:user?.token,method:"POST",body:{question,requestId:randomUUID(),locale:"vi",providerConsentVersion:1,groqConsent:false,viettelConsent:false,...(context?{context}:{})}
  });
  record(id,http===200&&p?.usedGroq===false&&noPrivate(p)&&typeof assertion==="function"&&assertion(p));
  return p;
}
async function visible(table,user,ids){
  const [http,rows]=await request("/rest/v1/"+table+"?select=id&order=id.asc",{token:user?.token});
  return http===200&&Array.isArray(rows)&&rows.length===ids.length&&ids.every(id=>rows.some(r=>r.id===id));
}
async function run(){
  // Require an empty disposable fixture catalog before any write; never overlay real rows.
  check(sql("select count(*) from vault.decrypted_secrets")==="0","QA_VAULT_MUST_BE_EMPTY");
  for(const table of Object.keys(fixtures)) check(sql("select count(*) from public."+table)==="0","QA_CATALOG_MUST_BE_EMPTY");
  moderator=await createAuthUser(true);
  const a=await createFixture(), b=await createFixture(), c=await createAuthUser();
  check(new Set([a.id,b.id,c.id,moderator.id]).size===4,"QA_DISTINCT_IDENTITIES_REQUIRED");
  record("LOCAL_GENUINE_AUTH_VERIFIED_AND_UNVERIFIED",true);
  const housing=(owner,title,price,slots,status,campus="CS2_THU_DUC",type="ROOM_FOR_RENT")=>insert("housing_posts",{author_id:owner.id,type,campus,title,monthly_rent_vnd:price,available_slots:slots,status,host_name:"Synthetic QA",host_student_id:"",contact_phone:"0900000000",address_label:"Thu Duc QA",description:privacyMarker});
  const cheap=housing(b,"Phòng học vụ QA giá tiết kiệm",1200000,1,"OPEN");
  const dear=housing(b,"Phòng QA giá cao hơn",2400000,1,"OPEN");
  const pending=housing(a,"Phòng QA đang chờ duyệt",1000000,1,"PENDING");
  const closed=housing(b,"Phòng QA đã kết thúc",900000,1,"FULFILLED");
  const hidden=housing(b,"Phòng QA bị ẩn",800000,1,"HIDDEN_BY_REPORTS");
  const empty=housing(a,"Phòng QA hết chỗ",700000,0,"OPEN","CS1_QUANG_TRUNG");

  const book=(title,price,status="AVAILABLE",hidden=false,deal="SALE")=>insert("book_listings",{owner_user_id:b.id,title,subject:"Giải tích",condition:"GOOD",deal_type:deal,price_vnd:price,status,is_hidden:hidden,seller_name:"Synthetic QA",contact:privacyMarker,description:privacyMarker});
  const books=Array.from({length:7},(_,i)=>book("Giải tích QA tập "+String(i+1),70000+i*10000));
  const bookExpensive=book("Giải tích QA giá cao",300000);
  const bookSold=book("Giải tích QA đã bán",50000,"SOLD");
  const bookHidden=book("Giải tích QA bị ẩn",40000,"AVAILABLE",true);
  const exchange=book("Giải tích QA đổi sách",null,"AVAILABLE",false,"EXCHANGE");

  // Construct the next day in UTC+07, far from midnight; runtime clocks use actual timestamps.
  const tomorrow=new Date(Date.now()+7*3600000+86400000).toISOString().slice(0,10);
  const start=Date.parse(tomorrow+"T14:00:00+07:00"), end=start+2*3600000;
  const ev=(title,capacity,current,deadline,status="PUBLISHED",startAt=start,endAt=end)=>insert("events",{title,description:privacyMarker,location:"Thu Duc QA",campus:"CS2_THU_DUC",start_at:new Date(startAt).toISOString(),end_at:new Date(endAt).toISOString(),registration_deadline:new Date(deadline).toISOString(),max_participants:capacity,current_registered:current,status,category:"WORKSHOP",organizer_id:moderator.id});
  const eventOpen=ev("Hội thảo QA còn chỗ",10,0,start-3600000);
  const eventFull=ev("Hội thảo QA hết chỗ",1,1,start-3600000);
  const eventExpired=ev("Hội thảo QA hết hạn",10,0,Date.now()-3600000);
  const eventDraft=ev("Hội thảo QA bản nháp",10,0,start-3600000,"DRAFT");
  const past=Date.now()-86400000;
  const eventPast=ev("Hội thảo QA đã kết thúc",10,0,past-3600000,"COMPLETED",past,past+3600000);
  const nextWeek=ev("Hội thảo QA tuần sau",10,0,start+5*86400000-3600000,"PUBLISHED",start+5*86400000,end+5*86400000);

  const lost=(title,kind="FOUND",category="WALLET_PAPERS",resolved=false,hidden=false,owner=b)=>insert("lost_found_items",{user_id:owner.id,title,kind,category,is_resolved:resolved,is_hidden:hidden,location:"Thư viện QA",date:tomorrow,contact_name:privacyMarker,contact_phone:"0900000000",description:"Ví da màu nâu"});
  const wallet=lost("Ví da màu nâu");
  const resolved=lost("Ví da màu nâu đã trả","FOUND","WALLET_PAPERS",true);
  const hiddenWallet=lost("Ví da màu nâu bị ẩn","FOUND","WALLET_PAPERS",false,true,a);
  const lostWallet=lost("Ví da màu nâu bị mất","LOST");
  const electronics=lost("Điện thoại QA","FOUND","ELECTRONICS");

  // RLS controls use actual REST with real user JWTs, not admin reads.
  record("RLS_HOUSING_VERIFIED",await visible("housing_posts",a,[cheap,dear,pending,empty]));
  record("RLS_HOUSING_UNVERIFIED",await visible("housing_posts",c,[]));
  record("RLS_BOOK_HIDDEN_DENIED",await visible("book_listings",a,[...books,bookExpensive,bookSold,exchange]));
  record("RLS_EVENT_DRAFT_DENIED",await visible("events",a,[eventOpen,eventFull,eventExpired,eventPast,nextWeek]));
  record("RLS_LOST_HIDDEN_NONOWNER_DENIED",await visible("lost_found_items",b,[wallet,resolved,lostWallet,electronics]));
  record("RLS_LOST_OWNER_CAN_VIEW",await visible("lost_found_items",a,[wallet,resolved,hiddenWallet,lostWallet,electronics]));

  const first=await ask("HOUSING_NATURAL_BUDGET",a,"Tìm phòng trọ dưới 3 triệu",p=>searchOkay(p,"HOUSING_SEARCH",[cheap,dear])&&hasFilter(p,"MAX_PRICE_VND",3000000));
  await ask("HOUSING_SHORT_REFINE",a,"còn dưới 2 triệu thì sao",p=>searchOkay(p,"HOUSING_SEARCH",[cheap])&&p.items[0].priceVnd===1200000&&hasFilter(p,"MAX_PRICE_VND",2000000),first?.context);
  await ask("HOUSING_RESTRICTED_UNVERIFIED",c,"Tìm phòng trọ dưới 3 triệu",p=>p.topic==="HOUSING_SEARCH"&&p.status==="NO_MATCH"&&exactIds(p,[]));
  await ask("HOUSING_HARD_EMPTY",a,"Tìm phòng trọ dưới 500 nghìn",p=>p.topic==="HOUSING_SEARCH"&&p.status==="NO_MATCH"&&exactIds(p,[]));
  await ask("CROSS_USER_SIGNED_CONTEXT",c,"dưới 2 triệu",p=>p.status==="NEEDS_CLARIFICATION"&&p.messageCode==="CONTEXT_EXPIRED"&&exactIds(p,[]),first?.context);

  const bk=await ask("BOOK_CAP_SEVEN_ELIGIBLE",a,"Tìm sách Giải tích",p=>p.topic==="BOOK_SEARCH"&&["EXACT_MATCH","PARTIAL"].includes(p.status)&&p.items.length===5&&new Set(p.items.map(i=>i.id)).size===5&&p.items.every(i=>[...books,bookExpensive,exchange].includes(i.id)&&i.topic==="BOOK_SEARCH")&&typeof p.context==="string",first?.context);
  await ask("BOOK_SHORT_PRICE_BOUND",a,"dưới 90k",p=>searchOkay(p,"BOOK_SEARCH",books.slice(0,2))&&p.items.every(i=>i.priceVnd<90000)&&hasFilter(p,"MAX_PRICE_VND",90000),bk?.context);
  await ask("BOOK_OLD_CLIENT",b,"Tìm sách Giải tích dưới 90k",p=>searchOkay(p,"BOOK_SEARCH",books.slice(0,2)),undefined,false);

  const event=await ask("EVENT_OPEN_ONLY",b,"Có sự kiện nào còn đăng ký được không?",p=>searchOkay(p,"EVENT_SEARCH",[eventOpen,nextWeek])&&p.items.every(i=>i.registrationOpen===true)&&hasFilter(p,"OPEN_REGISTRATION_ONLY",true));
  await ask("EVENT_SHORT_DAY_PREFERENCE",b,"ngày mai",p=>searchOkay(p,"EVENT_SEARCH",[eventOpen,nextWeek])&&p.items[0].id===eventOpen&&p.items[0].registrationOpen===true&&p.items.some(i=>i.id===nextWeek&&i.matchType==="ALTERNATIVE"&&i.differences?.includes("DATE")),event?.context);
  await ask("EVENT_SHORT_EXPLICIT_DAY",b,"chỉ ngày mai",p=>searchOkay(p,"EVENT_SEARCH",[eventOpen])&&p.items[0].registrationOpen===true&&p.appliedFilters?.some(f=>f.field==="START_AT"&&f.preference==="REQUIRED"&&Date.parse(f.value)===Date.parse(tomorrow+"T00:00:00+07:00")),event?.context);

  const lf=await ask("LOST_FOUND_NATURAL_OWNER_HIDDEN_EXCLUDED",a,"Mình mất ví, có ai nhặt được không?",p=>searchOkay(p,"LOST_FOUND_SEARCH",[wallet])&&p.items[0].kind==="FOUND"&&p.followUps?.some(f=>/nhặt được/.test(f)));
  await ask("LOST_FOUND_CHIP_CONTEXT",a,"Chỉ xem tin nhặt được cùng loại",p=>searchOkay(p,"LOST_FOUND_SEARCH",[wallet])&&p.items[0].kind==="FOUND",lf?.context);
  await ask("LOST_FOUND_NONOWNER_HIDDEN_EXCLUDED",b,"Mình mất ví, có ai nhặt được không?",p=>searchOkay(p,"LOST_FOUND_SEARCH",[wallet])&&p.items[0].kind==="FOUND");
  // Verify live database transition, not cached fixture response.
  sql("update public.book_listings set status='SOLD' where id="+lit(books[0]));
  await ask("BOOK_REAL_ROW_TRANSITION",b,"Tìm sách Giải tích dưới 90k",p=>searchOkay(p,"BOOK_SEARCH",[books[1]])&&p.items[0].priceVnd===80000);
  const [unauth]=await request("/functions/v1/student-assistant",{method:"POST",body:{question:"Tìm sách",requestId:randomUUID(),locale:"vi"}});
  record("UNAUTHENTICATED_EDGE_DENIED",[401,403].includes(unauth));
  record("PROVIDER_QUOTA_ZERO",sql("select coalesce(sum(reserved_count),0) from public.student_assistant_ai_global_daily_usage")==="0");
}
async function cleanup(){
  const statements=[];
  for(const [table,ids] of Object.entries(fixtures))if(ids.length)statements.push("delete from public."+table+" where id in ("+ids.map(lit).join(",")+")");
  const dispatch=[...fixtures.events.map(id=>"events:"+id),...fixtures.housing_posts.map(id=>"housing_posts:"+id)];
  if(dispatch.length) statements.push("delete from public.notification_dispatch_progress where dedupe_key in ("+dispatch.map(lit).join(",")+")");
  if(users.length)statements.push("delete from public.student_assistant_request_windows where actor_hash in (select sha256(convert_to(id::text,'UTF8')) from auth.users where id in ("+users.map(lit).join(",")+"))");
  if(statements.length)sql("begin; "+statements.join("; ")+"; commit;");
  for(const id of users.reverse()){
    const [http]=await request("/auth/v1/admin/users/"+encodeURIComponent(id),{method:"DELETE",key:admin});
    check([200,204,404].includes(http),"QA_USER_CLEANUP_FAILED");
  }
  for(const [table,ids] of Object.entries(fixtures))if(ids.length)check(sql("select count(*) from public."+table+" where id in ("+ids.map(lit).join(",")+")")==="0","QA_FIXTURE_CLEANUP_FAILED");
}
try{await run()}catch(e){record(/^[A-Z0-9_]+$/.test(e?.message??"")?e.message:"DISCOVERY_BOOTSTRAP_OR_SQL_FAILURE",false)}
finally{try{await cleanup();record("FIXTURE_CLEANUP",true)}catch{record("FIXTURE_CLEANUP",false)}}
if(process.env.GITHUB_STEP_SUMMARY)appendFileSync(process.env.GITHUB_STEP_SUMMARY,"\n## Isolated discovery acceptance\n\n"+results.map(r=>"- "+r.id+": "+(r.ok?"PASS":"FAIL")).join("\n")+"\n\nActual local Auth, REST, Edge, PostgreSQL; synthetic catalog fixtures, external providers disabled, no user data. No Android UI test.\n");
if(results.some(r=>!r.ok))process.exitCode=1;
