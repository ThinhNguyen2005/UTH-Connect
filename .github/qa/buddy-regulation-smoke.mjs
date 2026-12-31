import { readFileSync, appendFileSync } from 'node:fs'
import { randomUUID, randomBytes } from 'node:crypto'
import { execFileSync } from 'node:child_process'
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
async function ask(id,user,question,predicate,context){
  const r=await request('/functions/v1/student-assistant?documentCitations=1&aiAnswer=1&smartClarify=1',{method:'POST',token:user.token,key:status.PUBLISHABLE_KEY||anon,body:{question,locale:'vi',requestId:randomUUID(),groqConsent:false,...(context?{context}:{})}})
  const pass=r.status===200 && r.json?.usedGroq===false && predicate(r.json)
  record(id,pass,'HTTP '+r.status+'; '+r.category+'; '+r.ms+'ms')
  return {pass,p:r.json}
}
const exact=(ids,pattern)=>p=>p.status==='EXACT_MATCH'&&Array.isArray(p.citations)&&p.citations.map(c=>c.id).join(',')===ids.map(id=>'uth-reg26-'+id).join(',')&&p.citations.every(c=>c.url===SOURCE)&&typeof p.aiSummary==='string'&&p.aiSummary.length<=360&&pattern.test(p.aiSummary)
const noClaim=p=>['INSUFFICIENT_EVIDENCE','SOURCE_UNAVAILABLE','NEEDS_CLARIFICATION'].includes(p?.status)&&!p.aiSummary&&(!p.citations||p.citations.length===0)
async function run(){
  check(sql("select count(*) from vault.decrypted_secrets where name in ('SUPABASE_FUNCTIONS_URL','WEBHOOK_SHARED_SECRET')")==='0','LOCAL_VAULT_NOT_EMPTY')
  check(sql("select count(*) from public.uth_document_passages where document_id='src-uth-qd260918-06'")==='43','NEW_SOURCE_ROWS')
  check(sql("select count(*) from public.uth_document_passages where id in ('uth-aca-005-d','uth-aca-005-e') and review_status='DRAFT'")==='2','OLD_DRAFTS_PRESERVED')
  record('MIGRATION_AND_CORPUS',true,'43 verified excerpts; historical drafts preserved')
  const a=await newUser(), b=await newUser()
  check(a.id!==b.id,'DISTINCT_LOCAL_ACCOUNTS')
  record('LOCAL_AUTH_ES256',true,'two distinct local accounts; unchanged rate limiter')
  // Issue a genuine short-lived token from the isolated Edge. Keep it only
  // in memory; other checks run while its actual server lifetime elapses.
  const expiryUser=await newUser()
  const issued=await ask('CONTEXT_EXPIRY_ISSUED',expiryUser,'K2023 bị cảnh báo học tập được đăng ký tối đa bao nhiêu tín chỉ?',p=>
    p.status==='EXACT_MATCH'&&p.citations?.some(c=>c.id==='uth-aca-006-b')&&typeof p.context==='string')
  check(issued.pass,'EXPIRY_CONTROL_ISSUANCE_FAILED')
  const issuedExpiry=Number(issued.p.context.split('.')[1])
  check(Number.isSafeInteger(issuedExpiry)&&issuedExpiry>Date.now()&&issuedExpiry-Date.now()<=305000,'EXPIRY_CONTROL_INVALID_LIFETIME')
  const validFollowup=await ask('CONTEXT_EXPIRY_VALID_BEFORE',expiryUser,'Còn K26?',p=>
    p.status==='EXACT_MATCH'&&p.citations?.some(c=>c.id==='uth-reg26-max-credit-warning')&&p.citations.every(c=>c.id.startsWith('uth-reg26-')),issued.p.context)
  check(validFollowup.pass,'EXPIRY_CONTROL_VALID_FOLLOWUP_FAILED')
  const payload={p_ids:['uth-reg26-mhk']}
  const anonRead=await request('/rest/v1/rpc/lookup_uth_regulation_2026_passages',{method:'POST',body:payload})
  record('ANONYMOUS_RPC_DENIED',[401,403,404].includes(anonRead.status))
  const rpc=await request('/rest/v1/rpc/lookup_uth_regulation_2026_passages',{method:'POST',body:payload,token:a.token})
  record('AUTHENTICATED_RPC',rpc.status===200 && rpc.json?.length===1 && rpc.json[0].id==='uth-reg26-mhk'&&rpc.json[0].source_sha256==='102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2')
  await ask('K26_WARNING_LIMIT',a,'K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?',exact(['max-credit-warning','mhk'],/từ mức 2 trở lên/))
  await ask('K26_MAX',a,'K26 đăng ký được nhiều nhất bao nhiêu tín chỉ học kỳ chính?',exact(['max-credits','max-credit-good','max-credit-warning'],/3\/2/))
  await ask('K26_MIN',a,'K2026 tối thiểu được đăng ký bao nhiêu tín chỉ?',exact(['min-credits','min-exceptions','mhk'],/2\/3/))
  await ask('K26_PORTAL',a,'K2026 đăng ký học phần ở đâu?',exact(['registration'],/Cổng thông tin sinh viên/))
  await ask('K26_FIRST_YEAR',a,'K2026 sinh viên năm nhất có tự đăng ký học phần không?',exact(['first-year','adjust-assigned'],/không phải đăng ký/))
  await ask('K26_IMPROVE',a,'K2026 học cải thiện điểm thấp hơn thì lấy điểm nào?',exact(['improve'],/giữ điểm cao nhất/))
  await ask('K26_TUITION_LOCK',a,'K2026 đóng học phí rồi bao lâu mở khóa đăng ký học phần?',exact(['tuition-lock','tuition-unlock'],/01 ngày làm việc/))
  await ask('TRANSITION_OLD',a,'K2023 quy chế mới có áp dụng không?',exact(['transition-scope','transition-old','transition-favorable'],/được xem xét áp dụng/))
  await ask('TRANSITION_EXCEPTION',a,'K2026 đã thông báo tuyển sinh trước 07 tháng 7 năm 2026 có thuộc quy chế cũ không?',exact(['transition-old','transition-exceptions','transition-joint-recognized'],/07 tháng 7 năm 2026/))
  await ask('K23_OLD_LIMIT',a,'K2023 bị cảnh báo học tập được đăng ký tối đa bao nhiêu tín chỉ?',p=>p.status==='EXACT_MATCH'&&p.citations?.some(c=>c.id==='uth-aca-006-b'&&c.excerpt.includes('14 tín chỉ'))&&p.citations.every(c=>!c.id.startsWith('uth-reg26-')))
  const limited=await request('/functions/v1/student-assistant?documentCitations=1&aiAnswer=1',{method:'POST',token:a.token,key:status.PUBLISHABLE_KEY||anon,body:{question:'K2026 đăng ký học phần ở đâu?',locale:'vi',requestId:randomUUID(),groqConsent:false}})
  record('RATE_LIMIT_UNCHANGED',limited.status===429 && limited.category==='RATE_LIMITED','11th request for account A')
  await ask('WARNING_THRESHOLD_NOT_CAP',b,'K2026 nợ bao nhiêu tín chỉ thì bị cảnh báo học tập?',exact(['warning-criteria-ab','warning-gpa-cum','warning-unregistered'],/24 tín chỉ/))
  await ask('WARNING_LEVEL_ONE',b,'K2026 cảnh báo học tập mức 1 được đăng ký tối đa bao nhiêu tín chỉ?',exact(['max-credits','max-credit-good','max-credit-warning'],/3\/2/))
  await ask('COMPOUND_MIN_MAX',b,'K2026 đăng ký tối đa và tối thiểu bao nhiêu tín chỉ?',noClaim)
  await ask('COMPOUND_PORTAL_MAX',b,'K2026 đăng ký học phần ở đâu và tối đa bao nhiêu tín chỉ?',noClaim)
  const c=await newUser()
  const oldAnswer=await ask('COMBINED_CONTEXT_K23',c,'K2023 bị cảnh báo học tập được đăng ký tối đa bao nhiêu tín chỉ?',p=>p.status==='EXACT_MATCH'&&p.citations?.some(x=>x.id==='uth-aca-006-b')&&typeof p.context==='string')
  const newAnswer=oldAnswer.pass?await ask('COMBINED_CONTEXT_K26',c,'Còn K26?',p=>exact(['max-credit-warning','mhk'],/Mhk/)(p)&&typeof p.context==='string',oldAnswer.p.context):null
  if(!oldAnswer.pass) record('COMBINED_CONTEXT_K26',false,'prior failed')
  if(newAnswer?.pass) await ask('COMBINED_CONTEXT_BACK_K23',c,'Còn K23?',p=>p.status==='EXACT_MATCH'&&p.citations?.some(x=>x.id==='uth-aca-006-b')&&p.citations.every(x=>!x.id.startsWith('uth-reg26-')),newAnswer.p.context)
  else record('COMBINED_CONTEXT_BACK_K23',false,'prior failed')
  sql("insert into public.uth_approved_documents(id,title,source_url,version,source_sha256,review_status,audience,cohort_scope,verified_at) values('qa-conflict-2026','Quy chế đào tạo sửa đổi thử nghiệm','https://daotao.ut.edu.vn/synthetic-revision-fixture.pdf','fixture-only',repeat('a',64),'APPROVED','PUBLIC_STUDENTS','K2026_PLUS',now()); insert into public.uth_document_passages(id,document_id,procedure_or_topic,section,excerpt,sort_order,cohort_scope,review_status) values('qa-conflict-2026-row','qa-conflict-2026','ACADEMIC_REGULATION_PHASE2','Điều 9 khoản 6 điểm b, PDF tr.14','Sinh viên đang bị cảnh báo học tập từ mức 2 trở lên chỉ được đăng ký tối đa bằng 99 tín chỉ và phải ưu tiên đăng ký các học phần chưa đạt;',1,'K2026_PLUS','APPROVED')")
  await ask('COMBINED_REVISION_GUARD',c,'K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?',noClaim)
  sql("delete from public.uth_approved_documents where id='qa-conflict-2026'")
  await ask('UNKNOWN_COHORT',b,'Cảnh báo học tập được đăng ký tối đa bao nhiêu tín chỉ?',noClaim)
  await ask('K26_UNSUPPORTED',b,'K2026 một tín chỉ lý thuyết bao nhiêu tiết?',noClaim)
  const academic=await newUser()
  const common=await ask('ACADEMIC_USER_REPORT',academic,'Không đóng tiền học có đăng kí môn mới được không',p=>p.status==='EXACT_MATCH'&&p.citations?.map(x=>x.id).join(',')==='uth-aca-011,uth-aca-011-b,uth-reg26-tuition-lock'&&/tạm ngừng đăng ký học tập kỳ kế tiếp/.test(p.aiSummary)&&!/01 ngày|1 ngày/.test(p.aiSummary)&&typeof p.context==='string')
  await ask('ACADEMIC_NO_ACCENTS',academic,'chua nop hp co dk mon moi dc ko',p=>p.status==='EXACT_MATCH'&&p.citations?.map(x=>x.id).join(',')==='uth-aca-011,uth-aca-011-b,uth-reg26-tuition-lock')
  if(common.pass){
    const old=await ask('ACADEMIC_K23_CONTEXT',academic,'K23',p=>p.status==='EXACT_MATCH'&&p.citations?.every(x=>x.id.startsWith('uth-aca-011'))&&typeof p.context==='string',common.p.context)
    await ask('ACADEMIC_K26_CONTEXT',academic,'Khóa 2026',exact(['tuition-lock','tuition-unlock'],/01 ngày làm việc/),common.p.context)
    await ask('ACADEMIC_REMAINING_DEBT',academic,'còn nợ',p=>p.status==='EXACT_MATCH'&&p.citations?.map(x=>x.id).join(',')==='uth-aca-011,uth-aca-011-b,uth-reg26-tuition-lock',common.p.context)
    const unknownPaid=await ask('ACADEMIC_PAID_WITHOUT_SCOPE',academic,'đóng rồi thì sao',p=>noClaim(p)&&typeof p.context==='string',common.p.context)
    if(old.pass) await ask('ACADEMIC_OLD_PAID',academic,'đóng rồi thì sao',p=>p.status==='EXACT_MATCH'&&/hủy bỏ/.test(p.aiSummary)&&/không nêu thời gian/.test(p.aiSummary),old.p.context)
    else record('ACADEMIC_OLD_PAID',false,'prior failed')
    if(unknownPaid.pass) await ask('ACADEMIC_PAID_K26',academic,'Khóa 2026',exact(['tuition-lock','tuition-unlock'],/01 ngày làm việc/),unknownPaid.p.context)
    else record('ACADEMIC_PAID_K26',false,'prior failed')
  }else{record('ACADEMIC_K23_CONTEXT',false,'prior failed');record('ACADEMIC_K26_CONTEXT',false,'prior failed')}
  await ask('ACADEMIC_REOPEN_SCOPE',academic,'Nộp học phí rồi bao lâu mở khóa đăng ký học phần?',noClaim)
  const noVectors=await request('/rest/v1/rpc/uth_regulation_embedding_readiness',{method:'POST',token:academic.token,body:{p_model:'VAI-Embedding-1B'}})
  record('EMBEDDING_ZERO_COVERAGE',noVectors.status===200&&noVectors.json===0)
  sql("update public.uth_document_passages set review_status='WITHDRAWN' where id='uth-reg26-mhk'")
  await ask('PARTIAL_GROUP_REVOKED',b,'K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?',noClaim)
  sql("update public.uth_document_passages set review_status='APPROVED' where id='uth-reg26-mhk'")
  const oldExcerpt=sql("select excerpt from public.uth_document_passages where id='uth-reg26-mhk'")
  sql("update public.uth_document_passages set excerpt='Mhk là 99 tín chỉ.' where id='uth-reg26-mhk'")
  await ask('EDITED_EXCERPT_FAILS_CLOSED',b,'K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?',noClaim)
  sql("update public.uth_document_passages set excerpt="+lit(oldExcerpt)+" where id='uth-reg26-mhk'")
  const priorSourceStatus=sql("select review_status from public.uth_approved_documents where id='src-uth-qd260918-06'")
  check(priorSourceStatus==='APPROVED','SOURCE_INITIAL_APPROVAL_REQUIRED')
  try {
    sql("update public.uth_approved_documents set review_status='WITHDRAWN' where id='src-uth-qd260918-06'")
    await ask('SOURCE_WITHDRAWN',b,'K2026 đăng ký học phần ở đâu?',noClaim)
  } finally {
    // The Android route uses the same isolated DB. Never leave a negative
    // control's withdrawn source in its fixture.
    sql("update public.uth_approved_documents set review_status="+lit(priorSourceStatus)+" where id='src-uth-qd260918-06'")
  }
  check(sql("select review_status from public.uth_approved_documents where id='src-uth-qd260918-06'")==='APPROVED','SOURCE_RESTORATION_REQUIRED')
  const afterWithdrawal=await newUser()
  const restored=await ask('SOURCE_RESTORED_FOR_ANDROID',afterWithdrawal,'Không đóng tiền học có đăng kí môn mới được không',p=>
    p.status==='EXACT_MATCH'&&p.citations?.some(x=>x.id==='uth-aca-011')&&
    p.citations?.some(x=>x.id==='uth-reg26-tuition-lock')&&typeof p.context==='string')
  check(restored.pass,'ANDROID_CORPUS_PREFLIGHT_FAILED')
  // Actual Supabase Auth/PostgREST and source-scoped companion lookup.
  const evidencePath='/rest/v1/rpc/lookup_uth_regulation_evidence_unit'
  const evidenceIds=['uth-aca-005','uth-aca-005-b']
  const evidence=await request(evidencePath,{method:'POST',token:afterWithdrawal.token,body:{p_ids:evidenceIds}})
  record('EVIDENCE_UNIT_AUTHENTICATED',evidence.status===200&&evidence.json?.map(x=>x.id).join(',')===evidenceIds.join(','))
  const deniedEvidence=await request(evidencePath,{method:'POST',body:{p_ids:evidenceIds}})
  record('EVIDENCE_UNIT_ANON_DENIED',[401,403,404].includes(deniedEvidence.status))
  const duplicateEvidence=await request(evidencePath,{method:'POST',token:afterWithdrawal.token,body:{p_ids:[evidenceIds[0],evidenceIds[0]]}})
  record('EVIDENCE_UNIT_DUPLICATE_DENIED',duplicateEvidence.status===200&&duplicateEvidence.json?.length===0)
  // Actual client capabilities, response and signed follow-up in the isolated stack.
  const routeUser=await newUser()
  async function askAcademicCapability(id,question,predicate,context,expanded=true){
    const flags='/functions/v1/student-assistant?documentCitations=1&smartClarify=1&aiAnswer=1&regulationHints=1&tuitionClarification=1&academicClarification=1'+(expanded?'&academicAnswer=1':'')
    const response=await request(flags,{method:'POST',token:routeUser.token,key:status.PUBLISHABLE_KEY||anon,body:{question,locale:'vi',requestId:randomUUID(),providerConsentVersion:1,groqConsent:false,viettelConsent:false,...(context?{context}:{})}})
    const pass=response.status===200&&response.json?.usedGroq===false&&predicate(response.json)
    record(id,pass,'HTTP '+response.status+'; '+response.category+'; '+response.ms+'ms')
    check(pass,id+'_FAILED')
    return response.json
  }
  const pending=await askAcademicCapability('ACADEMIC_SCOPE_PENDING','Đăng ký học phần tối đa bao nhiêu tín chỉ học kỳ chính?',p=>noClaim(p)&&/khóa/.test(p.clarificationText)&&typeof p.context==='string')
  await askAcademicCapability('ACADEMIC_SCOPE_CONTINUED','K2026',p=>p.status==='EXACT_MATCH'&&p.citations?.some(c=>c.id==='uth-reg26-max-credits')&&p.citations.every(c=>c.id.startsWith('uth-reg26-')),pending.context)
  const baselineCap=await askAcademicCapability('ACADEMIC_CREDIT_CAP','K2023 đăng ký tối đa bao nhiêu tín chỉ mỗi học kỳ chính?',p=>p.status==='EXACT_MATCH'&&typeof p.context==='string')
  await askAcademicCapability('ACADEMIC_WARNING_RESTRICTED','Còn bị cảnh báo học tập thì sao?',p=>{
    const summary=p.aiSummary??''
    return p.status==='EXACT_MATCH'&&p.citations?.some(c=>c.id==='uth-aca-006-b')&&/cảnh báo học tập.*14 tín chỉ/i.test(summary)&&(!summary.includes('20 tín chỉ')||summary.indexOf('14 tín chỉ')<summary.indexOf('20 tín chỉ'))
  },baselineCap.context)
  // Same real Auth/Edge/Postgres stack, official public tuition seed approved
  // only inside this disposable runner; never use a production account.
  const seed=JSON.parse(readFileSync('supabase/seeds/uth_tuition_2026_2027_draft.json','utf8'))
  const src=seed.source
  const rows=seed.rates.map(r=>'('+[r.id,src.id,r.academic_year_start,r.cohort_min,r.cohort_max,r.program,r.module_language,r.level,r.amount_vnd,r.source_page,r.section].map(lit).join(',')+')').join(',')
  sql("begin; insert into public.uth_tuition_sources(id,title,source_url,revision,source_date,source_sha256,review_status,reviewed_at) values ("+[src.id,src.title,src.source_url,src.revision,src.source_date,src.source_sha256,'APPROVED'].map(lit).join(',')+",now()); insert into public.uth_tuition_rates(id,source_id,academic_year_start,cohort_min,cohort_max,program,module_language,level,amount_vnd,source_page,section) values "+rows+"; commit;")
  check(sql("select count(*) from public.uth_tuition_rates where source_id="+lit(src.id))==='10','SEED_TEN_REQUIRED')
  const d=await newUser()
  async function askTuition(id,question,predicate,context) {
    const r=await request('/functions/v1/student-assistant?documentCitations=1&aiAnswer=1&tuitionClarification=1',{method:'POST',token:d.token,key:status.PUBLISHABLE_KEY||anon,body:{question,locale:'vi',requestId:randomUUID(),providerConsentVersion:1,groqConsent:false,viettelConsent:false,...(context?{context}:{})}})
    const pass=r.status===200&&r.json?.usedGroq===false&&predicate(r.json)
    record(id,pass,'HTTP '+r.status+'; '+r.category+'; '+r.ms+'ms')
    check(pass,id+'_FAILED')
    return r.json
  }
  const first=await askTuition('SCREENSHOT_START','1 tín chỉ chuẩn giá bao nhiêu',p=>noClaim(p)&&typeof p.context==='string'&&/khóa nào/.test(p.clarificationText)&&!/chương trình chuẩn/.test(p.clarificationText))
  const second=await askTuition('SCREENSHOT_FOLLOWUP','Khoá 2023, ctrinh chuẩn, năm 2026',p=>noClaim(p)&&typeof p.context==='string'&&/2025–2026 hay 2026–2027/.test(p.clarificationText)&&!/khóa nào|chương trình chuẩn|số tín chỉ/.test(p.clarificationText),first.context)
  const year=await askTuition('SCREENSHOT_YEAR','2026-2027',p=>p.status==='EXACT_MATCH'&&/400[.,]000/.test(p.aiSummary)&&p.citations?.some(c=>c.url===src.source_url)&&typeof p.context==='string',second.context)
  await askTuition('SCREENSHOT_CREDITS','4 tín thôi',p=>p.status==='EXACT_MATCH'&&/1[.,]600[.,]000/.test(p.aiSummary),year.context)
  // Real expiry: no re-signing, no fake clock, no server TTL override.
  // Wait only the remaining lifetime after all preceding real checks.
  const expiryWait=Math.max(0,issuedExpiry-Date.now()+2000)
  check(expiryWait<=307000,'EXPIRY_CONTROL_WAIT_BOUND')
  await new Promise(resolve=>setTimeout(resolve,expiryWait))
  const expired=await ask('CONTEXT_EXPIRY_SERVER_REJECTED',expiryUser,'Còn K26?',p=>
    p.status==='NEEDS_CLARIFICATION'&&p.messageCode==='CONTEXT_EXPIRED'&&!p.aiSummary&&
    (!p.citations||p.citations.length===0)&&!p.context&&p.items?.length===0,issued.p.context)
  check(expired.pass,'EXPIRY_CONTROL_STALE_CONTEXT_ACCEPTED')
  const restarted=await ask('CONTEXT_EXPIRY_FRESH_QUESTION',expiryUser,'K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?',exact(['max-credit-warning','mhk'],/từ mức 2 trở lên/))
  check(restarted.pass,'EXPIRY_CONTROL_FRESH_QUESTION_FAILED')
  const quota=sql("select coalesce(sum(reserved_count),0) from public.student_assistant_ai_global_daily_usage")
  record('PROVIDER_QUOTA_ZERO',quota==='0')
}
try { await run() } catch(e) {
  const msg=typeof e.message==='string' && /^[A-Z0-9_]{1,90}$/.test(e.message)?e.message:'BOOTSTRAP_OR_SQL_OR_HTTP_FAILURE'
  record('BOOTSTRAP',false,msg)
}
if(process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY,'## Isolated regulation acceptance\n\n'+results.map(r=>'- '+r.id+': '+(r.pass?'PASS':'FAIL')+' '+r.detail).join('\n')+'\n\nReal local Auth, REST, Edge and PostgreSQL. No production keys or model calls. Synthetic local account; exact official policy excerpts. No UI/device tests.\n')
if(results.some(r=>!r.pass)) process.exitCode=1
