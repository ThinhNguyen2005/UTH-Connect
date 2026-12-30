import { readFileSync, appendFileSync } from 'node:fs'
import { randomUUID, randomBytes } from 'node:crypto'
import { execFileSync } from 'node:child_process'
const status = JSON.parse(readFileSync(process.argv[2], 'utf8'))
const seed = JSON.parse(readFileSync('supabase/seeds/uth_tuition_2026_2027_draft.json', 'utf8'))
const origin = new URL(status.API_URL)
const db = new URL(status.DB_URL)
function check(ok, code) { if (!ok) throw new Error(code) }
check(origin.protocol === 'http:' && ['127.0.0.1','localhost'].includes(origin.hostname) && origin.port && origin.pathname === '/' && !origin.search && !origin.hash && !origin.username && !origin.password, 'LOCAL_API_ONLY')
check(['postgres:','postgresql:'].includes(db.protocol) && ['127.0.0.1','localhost'].includes(db.hostname) && db.port && db.pathname === '/postgres' && !db.search && !db.hash, 'LOCAL_DB_ONLY')
check(!process.env.SUPABASE_ACCESS_TOKEN && !process.env.SUPABASE_URL && !process.env.DATABASE_URL && !process.env.GROQ_API_KEY && !process.env.VIETTEL_AI_API_KEY && !process.env.OPENAI_API_KEY,'NO_REMOTE_OR_PROVIDER_CREDENTIALS')
const anon = status.ANON_KEY || status.PUBLISHABLE_KEY
const admin = status.SERVICE_ROLE_KEY || status.SECRET_KEY
check(typeof anon === 'string' && typeof admin === 'string' && anon !== admin, 'LOCAL_KEYS_REQUIRED')
const results = []
function record(id, pass, detail = '') {
  results.push({ id, pass, detail })
  console.log(id + ': ' + (pass ? 'PASS' : 'FAIL') + (detail ? ' ('+detail+')' : ''))
}
function sql(query) {
  return execFileSync('psql',['-X','-q','-t','-A','-v','ON_ERROR_STOP=1','-c',query],{
    env:{PATH:process.env.PATH, PGHOST:db.hostname, PGPORT:db.port, PGDATABASE:'postgres', PGUSER:decodeURIComponent(db.username), PGPASSWORD:decodeURIComponent(db.password), PGSSLMODE:'disable', PGCONNECT_TIMEOUT:'5'},
    encoding:'utf8',stdio:['ignore','pipe','pipe'],timeout:20000
  }).trim()
}
const lit = x => x === null ? 'NULL' : typeof x === 'number' ? String(x) : "'" + String(x).replaceAll("'","''") + "'"
async function request(path, {token, key=anon, body, method='GET'}={}) {
  const url = new URL(path, origin)
  check(url.origin === origin.origin, 'LOCAL_HTTP_ONLY')
  const start = performance.now()
  const res = await fetch(url,{method,redirect:'error',signal:AbortSignal.timeout(15000),headers:{apikey:key,authorization:'Bearer '+(token||key),'content-type':'application/json'},...(body ? {body:JSON.stringify(body)} : {})})
  let json=null
  try { json=await res.json() } catch {}
  const rawCode=json?.messageCode??json?.code??json?.error_code
  const category=typeof rawCode==='string' && /^[A-Z0-9_]{1,70}$/.test(rawCode)?rawCode:
    /invalid jwt/i.test(json?.message??'')?'GATEWAY_INVALID_JWT':
    /invalid token/i.test(json?.message??'')?'GATEWAY_INVALID_TOKEN':
    res.headers.get('x-supabase-server-error')!==null?'SERVER_AUTH_ERROR':'-'
  return {status:res.status,json,category,ms:Math.round(performance.now()-start)}
}
async function newUser() {
  const email='buddy-qa-'+randomUUID()+'@buddy-qa.example.edu.vn'
  const password=randomBytes(24).toString('base64url')+'!Aa7'
  const created=await request('/auth/v1/admin/users',{method:'POST',key:admin,body:{email,password,email_confirm:true,user_metadata:{displayName:'Synthetic QA'}}})
  check([200,201].includes(created.status) && created.json?.id,'AUTH_CREATE_'+created.status)
  const logged=await request('/auth/v1/token?grant_type=password',{method:'POST',body:{email,password}})
  check(logged.status===200 && logged.json?.user?.id===created.json.id && logged.json?.access_token,'AUTH_LOGIN_'+logged.status)
  const token=logged.json.access_token
  const header=JSON.parse(Buffer.from(token.split('.')[0],'base64url').toString('utf8'))
  const claims=JSON.parse(Buffer.from(token.split('.')[1],'base64url').toString('utf8'))
  check(header.alg==='ES256' && typeof header.kid==='string' && claims.iss==='http://kong:8000/auth/v1','AUTH_EXPECTED_ES256_ISSUER')
  const jwks=await request('/auth/v1/.well-known/jwks.json')
  check(jwks.status===200 && jwks.json?.keys?.some(k=>k.kid===header.kid && k.kty==='EC' && !k.d),'AUTH_PUBLIC_JWKS_MISMATCH')
  return {id:created.json.id,token}
}
const exact=(p,amount)=>p?.status==='EXACT_MATCH' && Array.isArray(p.citations) && p.citations.length>0 && amount.test(p.aiSummary??'')
const clarify=p=>p?.status==='INSUFFICIENT_EVIDENCE' && !p.aiSummary && p.citations?.length===0
const noClaim=p=>['INSUFFICIENT_EVIDENCE','SOURCE_UNAVAILABLE','NEEDS_CLARIFICATION'].includes(p?.status) && !p.aiSummary && p.citations?.length===0
async function ask(id,user,question,context,predicate){
  const r=await request('/functions/v1/student-assistant?documentCitations=1&aiAnswer=1&tuitionClarification=1',{method:'POST',token:user.token,key:status.PUBLISHABLE_KEY||anon,body:{question,locale:'vi',requestId:randomUUID(),providerConsentVersion:1,groqConsent:false,viettelConsent:false,documentCitations:true,aiAnswer:true,...(context?{context}:{})}})
  const pass=r.status===200 && r.json?.usedGroq===false && predicate(r.json)
  const code=r.category
  record(id,pass,'HTTP '+r.status+'; '+code+'; '+r.ms+'ms')
  return {pass,p:r.json}
}
async function run(){
  check(sql("select count(*) from vault.decrypted_secrets where name in ('SUPABASE_FUNCTIONS_URL','WEBHOOK_SHARED_SECRET')")==='0','LOCAL_VAULT_NOT_EMPTY')
  const applied=sql("select count(*) from supabase_migrations.schema_migrations where version in ('20261229025411','20261229124019','20261229174000')")
  check(applied==='3','REQUIRED_MIGRATIONS_MISSING')
  record('MIGRATIONS_AND_VAULT',true,'3 required migrations; notification secrets absent')
  check(sql("select public.is_edu_vn_email('synthetic@buddy-qa.example.edu.vn')::text || '|' || public.is_edu_vn_email('synthetic@example.test')::text")==='true|false','AUTH_DOMAIN_POLICY')
  record('AUTH_DOMAIN_POLICY',true,'synthetic .edu.vn allowed; .test denied')
  const a=await newUser(),b=await newUser()
  check(a.id!==b.id,'AUTH_DISTINCT')
  record('AUTH_TWO_LOCAL_ACCOUNTS',true,'ES256; issuer and public JWKS match')
  const s=seed.source
  const rows=seed.rates.map(r=>'('+[r.id,s.id,r.academic_year_start,r.cohort_min,r.cohort_max,r.program,r.module_language,r.level,r.amount_vnd,r.source_page,r.section].map(lit).join(',')+')').join(',')
  sql("begin; insert into public.uth_tuition_sources(id,title,source_url,revision,source_date,source_sha256,review_status,reviewed_at) values ("+[s.id,s.title,s.source_url,s.revision,s.source_date,s.source_sha256,'APPROVED'].map(lit).join(',')+",now()); insert into public.uth_tuition_rates(id,source_id,academic_year_start,cohort_min,cohort_max,program,module_language,level,amount_vnd,source_page,section) values "+rows+"; commit;")
  check(sql("select count(*) from public.uth_tuition_rates where source_id="+lit(s.id))==='10','SEED_TEN_REQUIRED')
  record('PUBLIC_TUITION_SEED',true,'10 rates from tracked source; synthetic local approval')
  const own=await request('/rest/v1/profiles?select=id&id=eq.'+b.id,{token:b.token})
  const denied=await request('/rest/v1/profiles?select=id&id=eq.'+b.id,{token:a.token})
  record('PROFILE_RLS_ISOLATION',own.status===200 && own.json?.length===1 && own.json[0].id===b.id && denied.status===200 && denied.json?.length===0)
  const rpc=await request('/rest/v1/rpc/lookup_uth_tuition_rate',{method:'POST',token:a.token,body:{p_academic_year_start:2026,p_cohort:2023,p_program:'STANDARD',p_module_language:'NOT_APPLICABLE',p_level:'UNDERGRADUATE'}})
  record('RLS_TUITION_RPC',rpc.status===200 && rpc.json?.length===1 && rpc.json[0].amount_vnd===400000,'expected 400000')
  const anonResult=await request('/functions/v1/student-assistant',{method:'POST',body:{question:'Học phí',locale:'vi',requestId:randomUUID()}})
  record('ANONYMOUS_DENIED',[401,403].includes(anonResult.status),'HTTP '+anonResult.status)
  const bits=a.token.split('.')
  bits[2]=(bits[2][0]==='A'?'B':'A')+bits[2].slice(1)
  const tampered=await request('/functions/v1/student-assistant',{method:'POST',token:bits.join('.'),key:status.PUBLISHABLE_KEY||anon,body:{question:'Học phí',locale:'vi',requestId:randomUUID()}})
  record('TAMPERED_JWT_DENIED',[401,403].includes(tampered.status),'HTTP '+tampered.status)
  const step1=await ask('TUITION_SCOPE',a,'Học phí 1 tín chỉ hệ thường',null,p=>clarify(p)&&typeof p.context==='string')
  const step2=step1.pass ? await ask('TUITION_LATEST',a,'Gần nhất là được',step1.p.context,p=>clarify(p)&&typeof p.context==='string') : null
  const step3=step2?.pass ? await ask('TUITION_RATE',a,'K2023 nhé',step2.p.context,p=>exact(p,/400[.,]000/)&&typeof p.context==='string') : null
  if(step3?.pass){
    const step4=await ask('TUITION_TOTAL',a,'Vậy 4 tín chỉ?',step3.p.context,p=>exact(p,/1[.,]600[.,]000/))
    if(step4.pass) await ask('TUITION_LANGUAGE_CHANGE',a,'tiếng Anh',step4.p.context,clarify)
    else record('TUITION_LANGUAGE_CHANGE',false,'blocked by prerequisite')
    await ask('TOKEN_CROSS_ACCOUNT',b,'4 tín chỉ',step3.p.context,p=>p.messageCode==='CONTEXT_EXPIRED' && !p.aiSummary && p.citations?.length===0)
  } else {
    for(const id of ['TUITION_TOTAL','TUITION_LANGUAGE_CHANGE','TOKEN_CROSS_ACCOUNT']) record(id,false,'blocked by prerequisite')
    if(!step2) record('TUITION_LATEST',false,'blocked by prerequisite')
    if(!step3) record('TUITION_RATE',false,'blocked by prerequisite')
  }
  await ask('TUITION_SPECIAL_TERM',a,'Học phí 1 tín chỉ K2023 hệ chuẩn 2026–2027 học kỳ 3',null,clarify)
  await ask('FUTURE_YEAR_UNSUPPORTED',b,'Học phí 1 tín chỉ hệ thường K2023 năm học 2035–2036',null,noClaim)
  await ask('REGULATION_HELDOUT',b,'Sinh viên K2023 còn nợ học phí kỳ trước thì có được đăng ký học phần kỳ tiếp theo không?',null,p=>p.status==='EXACT_MATCH' && p.citations?.some(c=>/750/.test(JSON.stringify(c)) && /tạm ngừng đăng ký học phần/.test(JSON.stringify(c))))
  await ask('REGULATION_NO_SOURCE',b,'Sinh viên K2023 được giảm bao nhiêu phần trăm học phí vì đi xe buýt?',null,noClaim)
  // Withdraw only our dedicated synthetic local source. Check fresh read; never mutate a hosted project.
  sql("update public.uth_tuition_sources set review_status='WITHDRAWN',reviewed_at=now() where id="+lit(s.id))
  await ask('TUITION_WITHDRAWAL',b,'Học phí 1 tín chỉ hệ thường K2023 năm học 2026–2027',null,noClaim)
  const quota=sql("select coalesce(sum(reserved_count),0) from public.student_assistant_ai_global_daily_usage")
  record('PROVIDER_QUOTA_ZERO',quota==='0')
}
try { await run() } catch(e) {
  // Error messages from HTTP/psql are not written; only safe known error categories.
  const msg=typeof e.message==='string' && /^[A-Z0-9_]{1,90}$/.test(e.message)?e.message:'BOOTSTRAP_OR_SQL_OR_HTTP_FAILURE'
  record('BOOTSTRAP',false,msg)
}
if(process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY,'## Isolated Buddy smoke\n\n'+results.map(r=>'- '+r.id+': '+(r.pass?'PASS':'FAIL')+' '+r.detail).join('\n')+'\n\nActual local Auth/REST/Edge/PG only. Synthetic accounts and ten official-source rows. Android, Web UI, hosted deployment wrapper and live provider not run.\n')
if(results.some(r=>!r.pass)) process.exitCode=1
