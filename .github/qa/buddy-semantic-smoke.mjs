import { readFileSync, appendFileSync } from 'node:fs'
import { randomUUID, randomBytes } from 'node:crypto'
import { execFileSync, spawnSync } from 'node:child_process'
const status = JSON.parse(readFileSync(process.argv[2], 'utf8'))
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

const SOURCE='https://daotao.ut.edu.vn/wp-content/uploads/2026/12/2026.09.18-Quy-che-dao-tao-trinh-do-dai-hoc-UTH.pdf'
// Real provider transport is performed ONLY inside candidate Edge Function.
// This driver holds local Auth keys only; no provider secret or remote API access.
check(!process.env.BUDDY_QA_GROQ_API_KEY, 'QA_KEY_MUST_NOT_REACH_DRIVER')
const quota = () => Number(sql("select coalesce(sum(reserved_count),0) from public.student_assistant_ai_global_daily_usage"))
function outcome(requestId) {
  return sql("select outcome from public.student_assistant_ai_reservations where request_id="+lit(requestId)+"::uuid")
}
const expected = p => p.status==='EXACT_MATCH' && p.citations?.map(c=>c.id).join(',')==='uth-reg26-registration'
  && p.citations.every(c=>c.url===SOURCE)&&typeof p.aiSummary==='string'&&/Cổng thông tin sinh viên/.test(p.aiSummary)
const abstain = p => ['INSUFFICIENT_EVIDENCE','SOURCE_UNAVAILABLE','NEEDS_CLARIFICATION'].includes(p?.status)
  && !p.aiSummary && (!p.citations||p.citations.length===0)
async function probe(id,user,question,consent,expectedDelta,predicate,expectUsed=expectedDelta===1) {
  const before=quota()
  const requestId=randomUUID()
  const response=await request('/functions/v1/student-assistant?documentCitations=1&aiAnswer=1&smartClarify=1',{
    method:'POST', token:user.token,key:status.PUBLISHABLE_KEY||anon,
    body:{question,locale:'vi',requestId,...consent,viettelConsent:false}
  })
  const after=quota()
  const reservation=outcome(requestId)
  const safeStatus=response.status===200 && response.json?.requestId===requestId
  const verified=safeStatus && after-before===expectedDelta &&
      (expectedDelta===1 ? reservation==='success' && response.json?.usedGroq===expectUsed : reservation==='' && response.json?.usedGroq===false) &&
      predicate(response.json ?? {})
  record(id,verified,'HTTP '+response.status+'; '+response.category+'; reservations '+(after-before)+'; '+response.ms+'ms')
  // Do not continue after an unexpected response or quota consumption.
  check(verified,id+'_FAILED')
}
function plannerMetrics(log) {
  const result=[]
  for(const line of log.split(/\r?\n/)){
    const start=line.indexOf('{"event":"student_assistant_structured_intent"')
    if(start<0) continue
    const raw=line.slice(start,line.indexOf('}',start)+1)
    try {
      const m=JSON.parse(raw)
      if(m.kind==='ACADEMIC') result.push({sent:m.sent,valid:m.valid,outcome:m.outcome})
    }catch{}
  }
  return result
}
async function run(){
  check(sql("select count(*) from vault.decrypted_secrets where name in ('SUPABASE_FUNCTIONS_URL','WEBHOOK_SHARED_SECRET')")==='0','LOCAL_VAULT_NOT_EMPTY')
  check(sql("select count(*) from public.uth_document_passages where document_id='src-uth-qd260918-06' and review_status='APPROVED'")==='43','APPROVED_CORPUS_REQUIRED')
  check(quota()===0,'EXPECTED_EMPTY_PROVIDER_QUOTA')
  const user=await newUser()
  record('LOCAL_AUTH_ES256',true)
  await probe('NO_PERSONAL_CONSENT',user,'K2026 môn mới chọn trên trang nào?',{providerConsentVersion:1,groqConsent:false},0,abstain)
  await probe('LEGACY_TRUE_WITHOUT_VERSION',user,'K2026 môn mới chọn trên trang nào?',{groqConsent:true},0,abstain)
  await probe('DETERMINISTIC_K26_NO_PROVIDER',user,'K2026 không đóng tiền học có đăng kí môn mới được không',{providerConsentVersion:1,groqConsent:true},0,
    p=>p.status==='EXACT_MATCH'&&p.citations?.some(c=>c.id==='uth-reg26-tuition-lock'))
  await probe('SEMANTIC_K26_PORTAL',user,'K2026 môn mới chọn trên trang nào?',{providerConsentVersion:1,groqConsent:true},1,expected)
  await probe('SEMANTIC_K26_PARAPHRASE',user,'K2026 môn mới chọn ở hệ thống nào?',{providerConsentVersion:1,groqConsent:true},1,expected)
  await probe('SEMANTIC_K23_LEGACY_ABSTAIN',user,'K2023 môn mới chọn trên trang nào?',{providerConsentVersion:1,groqConsent:true},1,abstain,false)
  const routedResult='K2026 quy định công bố kết quả ghi danh trước ngày bắt đầu học kỳ bao lâu?'
  await probe('SCOPED_EVIDENCE_GAP_NO_CONSENT',user,routedResult,{providerConsentVersion:1,groqConsent:false},0,abstain)
  await probe('SCOPED_SEMANTIC_EVIDENCE_RECOVERY',user,routedResult,{providerConsentVersion:1,groqConsent:true},1,
    p=>p.status==='EXACT_MATCH'&&p.citations?.map(c=>c.id).join(',')==='uth-reg26-registration-result'&&/01 tuần/.test(p.aiSummary))
  await probe('POST_PROBE_CONSENT_OFF',user,'K2026 môn mới chọn trên trang nào?',{providerConsentVersion:1,groqConsent:false},0,abstain)
  const improve='K2023 học cải thiện có được giữ điểm cao nhất không?'
  const extractive=p=>p.status==='EXACT_MATCH'&&
    ['uth-aca-007-b','uth-aca-007-c'].every(id=>p.citations?.some(c=>c.id===id)) &&
    typeof p.aiSummary==='string'&&p.aiSummary.length<=360&&p.citations.every(c=>p.aiSummary.includes(c.excerpt))
  await probe('EXTRACTIVE_CLAIM_NO_CONSENT',user,improve,{providerConsentVersion:1,groqConsent:false},0,extractive)
  await probe('REAL_COMPLETE_APPROVED_CLAIM_PLAN',user,improve,{providerConsentVersion:1,groqConsent:true},1,extractive)
  check(quota()===5,'EXACT_FIVE_RESERVATIONS')
  check(sql("select coalesce(sum(used_count),0) from public.student_assistant_embedding_daily_usage")==='0','EMBEDDING_QUOTA_MUST_STAY_ZERO')
  // Logs are ingested locally only. Never emit raw provider, transport, or Edge logs.
  await new Promise(resolve=>setTimeout(resolve,1000))
  let logText=readFileSync(process.argv[3],'utf8')
  let metrics=plannerMetrics(logText)
  if(metrics.length===0 || !logText.includes('student_assistant_grounded_synthesis')) {
    const localDockerLogs=spawnSync('docker',['logs','--tail','200','supabase_edge_runtime_buddy-regulation-qa'],{encoding:'utf8',stdio:['ignore','pipe','pipe'],timeout:10000})
    check(localDockerLogs.status===0,'LOCAL_METRIC_LOG_UNAVAILABLE')
    logText=localDockerLogs.stdout+'\n'+localDockerLogs.stderr
    metrics=plannerMetrics(logText)
  }
  const proven=metrics.length===4&&metrics.every(m=>m.sent===true&&m.valid===true&&m.outcome==='SUCCESS')
  record('REAL_ACADEMIC_ADAPTER_EVIDENCE',proven,'categorical successful sends: '+metrics.filter(m=>m.sent===true&&m.valid===true&&m.outcome==='SUCCESS').length+'; reservations: '+quota())
  check(proven,'ACADEMIC_METRIC_ASSERTION_FAILED')
  const synth=logText.split(/\r?\n/).flatMap(line=>{
    const start=line.indexOf('{"event":"student_assistant_grounded_synthesis"')
    if(start<0)return []
    try{return [JSON.parse(line.slice(start,line.indexOf('}',start)+1))]}catch{return []}
  }).filter(row=>row.kind==='ACADEMIC')
  const verified=synth.length===1&&synth[0].sent===true&&synth[0].valid===true&&synth[0].outcome==='SUCCESS'
  record('REAL_APPROVED_CLAIM_PLAN_TRANSPORT',verified,'categorical complete source-plan send/validation; reservations '+quota())
  check(verified,'ACADEMIC_CLAIM_PLAN_METRIC_ASSERTION_FAILED')
}
try { await run() } catch(e) {
  const msg=typeof e.message==='string' && /^[A-Z0-9_]{1,90}$/.test(e.message)?e.message:'BOOTSTRAP_OR_SQL_OR_HTTP_FAILURE'
  record('SEMANTIC_ACCEPTANCE',false,msg)
}
if(process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY,'## Isolated real Groq semantic acceptance\n\n'+results.map(r=>'- '+r.id+': '+(r.pass?'PASS':'FAIL')+' '+r.detail).join('\n')+'\n\nExact model openai/gpt-oss-20b; disposable local stack; fixed public-scope questions; no production data or deployment. Transport proof requires real adapter metric and successful local quota reservation; no mock accuracy claim.\n')
if(results.some(r=>!r.pass)) process.exitCode=1
