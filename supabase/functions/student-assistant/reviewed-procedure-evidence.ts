import { canonicalizeAcademicConcepts, foldAcademicQuestion } from "./academic-intent.ts";
import type { CohortScope, DocumentProcedureOrTopic, ReviewedDocumentPassage } from "./documents.ts";
import { LEGACY_SOURCE_REVISIONS } from "./reviewed-source-catalog.ts";

type Family = "LEAVE" | "CERTIFICATE";
type Stage = "LEAVE_APPLICATION" | "LEAVE_RETURN" | "LEAVE_CANCEL" | "WITHDRAW_RETURN" | "CERT_REQUEST" | "CERT_SUPPORT";
type Facet = "ELIGIBILITY" | "TIME_LIMIT" | "TIME_COUNT" | "DOCUMENTS" | "LOCATION" | "METHOD" | "CONSEQUENCE" | "TYPES" | "FEE" | "PROCESSING_TIME" | "COPIES";
interface Requirement { stage: Stage; facet: Facet }
export interface ProcedureIntent {
  family: Family;
  requirements: readonly Requirement[];
  unsupported: boolean;
}
interface SourceBinding { url: string; version: string; sha: string }
interface EvidenceUnit {
  id: string;
  family: Family;
  stage: Stage;
  scope: CohortScope;
  procedure: DocumentProcedureOrTopic;
  facets: readonly Facet[];
  locator: string;
  companionLocator: string;
  source: SourceBinding;
  excerptSha: string;
  companions?: readonly string[];
}

const certificateSource:SourceBinding={
  url:"https://daotao.ut.edu.vn/huong-dan-dang-ky-nhan-cac-giay-to-sinh-vien/",
  version:"UTH • bài 5464",
  sha:"094cb840cba4acde9b47148a3666a599b15a07148a26f62354389ffdf78e6359",
};
const currentSource:SourceBinding={
  url:"https://daotao.ut.edu.vn/wp-content/uploads/2026/12/2026.09.18-Quy-che-dao-tao-trinh-do-dai-hoc-UTH.pdf",
  version:"260918-06/QĐ-UTH-ĐT (2026)",
  sha:"102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2",
};
const currentLeaveCompanions=["uth-reg26-leave-personal-condition","uth-reg26-leave-personal-duration","uth-reg26-leave-count"];
function leaveUnit(
  id:string,stage:Stage,facets:readonly Facet[],locator:string,excerptSha:string,
  scope:CohortScope="K2021_K2025",companions?:readonly string[],
):EvidenceUnit{
  return {id,family:"LEAVE",stage,scope,procedure:"ACADEMIC_REGULATION_PHASE2",facets,locator,
    companionLocator:stage,source:scope==="K2026_PLUS"?currentSource:LEGACY_SOURCE_REVISIONS.legacy,excerptSha,companions};
}
function certUnit(id:string,stage:Stage,facets:readonly Facet[],locator:string,excerptSha:string):EvidenceUnit{
  return {id,family:"CERTIFICATE",stage,scope:"ALL_ACTIVE",procedure:"STUDENT_CERTIFICATE_REGISTRATION",facets,
    locator,companionLocator:"article-5464",source:certificateSource,excerptSha};
}

// Reviewed metadata only: no answer text or fabricated policy claim. A
// clause may satisfy multiple facets; companion closure retains linked
// conditions. 2026 has no approved application/return/cancellation procedure.
const UNITS:readonly EvidenceUnit[]=[
  leaveUnit("uth-draft-20261229-leave-personal","LEAVE_APPLICATION",["ELIGIBILITY"],"Điều 31, khoản 1, tr.26","a90b5de80c53c0722e35a34a40f3ba238b99d631666eead41b51c52e50e04346"),
  leaveUnit("uth-draft-20261229-leave-duration","LEAVE_APPLICATION",["TIME_LIMIT","TIME_COUNT"],"Điều 31, khoản 1, tr.26","96d69efe40051280b2f88c70b3c2efabb2f41aa2beab937be989b18a970423a0"),
  leaveUnit("uth-draft-20261229-leave-docs","LEAVE_APPLICATION",["DOCUMENTS","LOCATION","METHOD"],"Điều 31, khoản 2, tr.26","64a7450eede507b423582c7ae9afa83c19eafd87dce59560ce6427aae1d6190c"),
  leaveUnit("uth-draft-20261229-leave-cancel-courses","LEAVE_CANCEL",["METHOD","LOCATION","ELIGIBILITY","CONSEQUENCE"],"Điều 31, sau khoản 2, tr.26","02abf610d95e4d743e434460dc0ec76a26c9daa290162cb16cb763fce8244054"),
  leaveUnit("uth-draft-20261229-return","LEAVE_RETURN",["METHOD","DOCUMENTS","LOCATION","TIME_LIMIT"],"Điều 31, khoản 4, tr.26","f786227fa662597ff4aee2952c60acd62339965ea66235563a8c727a3a03a6fd"),
  leaveUnit("uth-draft-20261229-return-overdue","LEAVE_RETURN",["CONSEQUENCE"],"Điều 31, khoản 5, tr.27","113db3ac8f9a9b9859910777c75643f70a00e124eea43cbd7cd47cbc5525dcf8"),
  leaveUnit("uth-draft-20261229-withdraw-return","WITHDRAW_RETURN",["METHOD","ELIGIBILITY"],"Điều 32, khoản 2, tr.27","c5c0ba1b4412db993a3e3e0d8c54a59eabf19b0e2bdfff8cf596967dc7abf3d0"),
  leaveUnit("uth-reg26-leave-personal-condition","LEAVE_APPLICATION",["ELIGIBILITY"],"Điều 18 khoản 2 điểm a, PDF tr.29 • K2026+ (trừ Điều 27)","ad329372cc6dad4141e8394ae36e881055f34462cf33d3e1c31e79536aaa1b2a","K2026_PLUS",currentLeaveCompanions),
  leaveUnit("uth-reg26-leave-personal-duration","LEAVE_APPLICATION",["TIME_LIMIT"],"Điều 18 khoản 2 điểm b, PDF tr.29 • K2026+ (trừ Điều 27)","d6742a854580c2e45a4520e3ce6f4d0c1a2c5cf18fd215cababb18597e48f9f0","K2026_PLUS",currentLeaveCompanions),
  leaveUnit("uth-reg26-leave-count","LEAVE_APPLICATION",["TIME_COUNT"],"Điều 18 khoản 2 điểm c, PDF tr.29 • K2026+ (trừ Điều 27)","89b40719de69ec70a7fc5ce673abbe35daed4a30e7974a98c32ca486eb12d254","K2026_PLUS"),
  certUnit("uth-doc-001","CERT_REQUEST",["LOCATION","METHOD"],"Mục 1 - Cổng đăng ký trực tuyến","cf1ef5b2ac7dcd65c2cb4b880ebf80e52ad4839dad432acf3b34ad4ba98f2537"),
  certUnit("uth-doc-002","CERT_REQUEST",["TYPES"],"Mục 2 - Danh mục giấy chứng nhận sinh viên","fe57b5cc571c2768315081cb9756a93ba6f1445ddc7fd0ab5094c34155e783e1"),
  certUnit("uth-doc-003","CERT_SUPPORT",["LOCATION","METHOD"],"Mục 3 - Hỗ trợ trực tiếp tại Phòng Đào tạo","a00a142b58a4ca9aeb182f9fa95b4d45ed98a9d29b151e4145939672c363e610"),
];
const byId=new Map(UNITS.map(u=>[u.id,u]));

function canonical(text:string):string{return canonicalizeAcademicConcepts(foldAcademicQuestion(text));}
const LEAVE_SUBJECT=/\b(?:bao luu|nghi hoc tam thoi|nhap hoc lai|tro lai hoc|quay lai hoc|xin thoi hoc)\b/;
const CERT_SUBJECT=/\b(?:giay (?:xac|chung) nhan (?:sinh vien|sv)(?!\s*5\s*tot)|gxnsv|giay to sinh vien|student status certificate|proof of enrollment)\b/;
const RETURN=/\b(?:nhap hoc lai|tro lai hoc|quay lai hoc|hoc tiep|tro lai truong|quay lai truong)\b/;
const OVERDUE=/\b(?:qua han|het han|qua thoi gian|het thoi gian|khong (?:nop don|lam don|tro lai|nhap hoc lai)|khong co ly do chinh dang)\b/;
const WITHDRAW=/\b(?:xin thoi hoc|da thoi hoc)\b/;
const CANCEL=/\b(?:huy (?:mon|hoc phan|dang ky hoc phan)|(?:mon|hoc phan) da dang ky)\b/;
const SUPPORT=/\b(?:chua (?:co|hien|duoc cap nhat)|khong thay|ho tro|lien he|lien lac|hoi ai|support|contact)\b/;
const PURPOSE=/\b(?:vay von|tam hoan|nghia vu quan su|bang diem|military|loan|transcript|student loan)\b/;
const OTHER_LEAVE_REASON=/\b(?:benh|om|thai san|nghia vu quan su|tai nan|suc khoe|kho khan tai chinh)\b/;
const PERSONAL=/\b(?:ly do|nhu cau) ca nhan\b/;
const OTHER_DOMAINS=/\b(?:hoc phi|hoc bong|tot nghiep|phuc khao|thi lai|tien quyet|hoc cai thien|phong tro|su kien|chua dong tien|lich thi)\b/;
const CERT_APPLICATION=/\b(?:xin|cap|dang ky|nhan|lam|where|how|request|apply|obtain|register)\b/;
const FACET_PATTERNS:ReadonlyArray<[Facet,RegExp]>=[
  ["ELIGIBILITY",/\b(?:dieu kien|duoc phep|co duoc|duoc khong|can dam bao|yeu cau|eligible|eligibility)\b/],
  ["TIME_COUNT",/\btinh vao thoi gian (?:dao tao|hoc tap)\b/],
  ["TIME_LIMIT",/\b(?:bao lau|thoi gian|toi da|toi thieu|it nhat|may (?:ky|hoc ky|nam|tuan|ngay)|bao nhieu (?:ky|hoc ky|nam|tuan|ngay)|han nop|thoi han|truoc bao lau|nop truoc|nop khi nao|khi nao|giua (?:hai|cac) lan|how long|deadline|when)\b/],
  ["DOCUMENTS",/\b(?:ho so|giay to can|can giay to|can nhung giay to|don xin|mang theo|chuan bi gi|giay to gi|ho so gi|documents|paperwork)\b/],
  ["LOCATION",/\b(?:o dau|noi nao|gui ai|nop cho ai|nop o dau|cong nao|trang nao|portal|hoi ai|lien he|lien lac|where|contact)\b/],
  ["METHOD",/\b(?:thu tuc|cach|lam sao|lam gi|nhu the nao|the nao|huong dan|can lam|phai lam|quy trinh|how|procedure)\b/],
  ["TYPES",/\b(?:loai nao|nhung loai|cac loai|loai giay|danh muc|types?|which certificates?)\b/],
  ["FEE",/\b(?:bao nhieu tien|mat phi|le phi|chi phi|mien phi|phi giao|gia bao nhieu|how much|fee|cost|free)\b/],
  ["PROCESSING_TIME",/\b(?:bao lau co|khi nao co|may ngay co|thoi gian giai quyet|cam ket cap|trong ngay|lay ngay|processing time|how soon)\b/],
  ["COPIES",/\b(?:may ban|bao nhieu ban|so luong ban|how many copies)\b/],
];

export function procedureFamily(question:string):Family|null {
  const q=canonical(question);
  const leave=LEAVE_SUBJECT.test(q)&&!/\b(?:diem|tin chi)\s+(?:cua|hoc phan)\b/.test(q);
  const cert=CERT_SUBJECT.test(q)||/\bgiay chua (?:co|duoc cap nhat)(?: tren cong)?\b/.test(q);
  return leave===cert?null:leave?"LEAVE":"CERTIFICATE";
}
export function isLeaveReasonUnsupported(question:string):boolean {
  const q=canonical(question);
  return procedureFamily(q)==="LEAVE"&&OTHER_LEAVE_REASON.test(q)&&
    FACET_PATTERNS.some(([f,p])=>(f==="TIME_LIMIT"||f==="ELIGIBILITY")&&p.test(q));
}
function extractFacets(q:string):Set<Facet>{
  const count=FACET_PATTERNS.find(([f])=>f==="TIME_COUNT")![1].test(q);
  return new Set(FACET_PATTERNS.filter(([facet,pattern])=>pattern.test(
    facet==="TIME_LIMIT"&&count?q.replace(/\btinh vao thoi gian (?:dao tao|hoc tap)(?: toi da)?\b/g," "):q,
  )).map(([facet])=>facet));
}
export function parseProcedureIntent(question:string,expectedFamily?:Family):ProcedureIntent|null {
  const q=canonical(question);
  const family=procedureFamily(q)??expectedFamily;
  if(!family)return null;
  const facets=extractFacets(q);
  const requirements:Requirement[]=[];
  const add=(stage:Stage,facet:Facet)=>{if(!requirements.some(r=>r.stage===stage&&r.facet===facet))requirements.push({stage,facet});};
  let unsupported=facets.has("FEE")||facets.has("PROCESSING_TIME")||facets.has("COPIES")||
    LEAVE_SUBJECT.test(q)&&CERT_SUBJECT.test(q);
  if(family==="LEAVE"){
    unsupported ||= isLeaveReasonUnsupported(q)||OTHER_DOMAINS.test(q);
    const returning=RETURN.test(q)||OVERDUE.test(q);
    const stage:Stage=returning?(WITHDRAW.test(q)?"WITHDRAW_RETURN":"LEAVE_RETURN"):CANCEL.test(q)?"LEAVE_CANCEL":"LEAVE_APPLICATION";
    // Independent facets are composed rather than short-circuiting another
    // requested condition. Consequence and return deadline can coexist.
    if(stage==="LEAVE_RETURN"&&OVERDUE.test(q))add(stage,"CONSEQUENCE");
    if(facets.has("TIME_COUNT"))add("LEAVE_APPLICATION","TIME_COUNT");
    for(const facet of ["DOCUMENTS","LOCATION","METHOD","TIME_LIMIT","ELIGIBILITY"] as const){
      if(!facets.has(facet))continue;
      if(stage==="LEAVE_RETURN"&&OVERDUE.test(q)&&facet==="TIME_LIMIT"&&
        !/\b(?:han nop|nop truoc|nop khi nao|truoc bao lau|bao nhieu tuan|may tuan)\b/.test(q))continue;
      if(stage==="LEAVE_RETURN"&&facet==="ELIGIBILITY"){
        // The return procedure establishes how to resume, not an
        // independent eligibility exception.
        if(!OVERDUE.test(q))add(stage,"METHOD");
      }else if(stage==="LEAVE_CANCEL"&&facet==="ELIGIBILITY")add(stage,"METHOD");
      else add(stage,facet);
    }
    if(CANCEL.test(q))add("LEAVE_CANCEL","METHOD");
    if(!requirements.length&&returning)add(stage,"METHOD");
    if(!requirements.length&&PERSONAL.test(q))add(stage,"ELIGIBILITY");
    // Unknown medical/service/hardship conditions are not a personal-leave exception.
    if(OTHER_LEAVE_REASON.test(q)&&requirements.some(r=>r.facet==="TIME_LIMIT"||r.facet==="ELIGIBILITY"))unsupported=true;
  }else{
    const support=SUPPORT.test(q);
    const types=facets.has("TYPES")||PURPOSE.test(q);
    if(types)add("CERT_REQUEST","TYPES");
    if(support){
      add("CERT_SUPPORT","LOCATION");
      if(facets.has("METHOD"))add("CERT_SUPPORT","METHOD");
      // A separate portal request is a second facet, not an alternative
      // response to a missing-listing support request.
      if(facets.has("LOCATION")&&/\b(?:dang ky|xin)\b.*\b(?:o dau|cong nao|trang nao)\b/.test(q)&&/\b(?:va|neu|con)\b/.test(q))add("CERT_REQUEST","LOCATION");
    }else{
      if(facets.has("LOCATION"))add("CERT_REQUEST","LOCATION");
      if(facets.has("METHOD")||(!types&&!facets.has("LOCATION")&&CERT_APPLICATION.test(q)))add("CERT_REQUEST","METHOD");
    }
    if(facets.has("TIME_LIMIT")||facets.has("DOCUMENTS")||OTHER_DOMAINS.test(q))unsupported=true;
    // A listed certificate purpose is not a ruling on personal eligibility.
    if(facets.has("ELIGIBILITY")&&!types)unsupported=true;
  }
  return {family,requirements,unsupported};
}

export function procedureUnitIds(intent:ProcedureIntent,scope:CohortScope):readonly string[]|null {
  if(intent.unsupported||!intent.requirements.length)return null;
  const eligible=UNITS.filter(u=>u.family===intent.family&&u.scope===scope);
  const remaining=[...intent.requirements];
  const ids:string[]=[];
  // Minimal clause coverage; mandatory connected conditions are expanded,
  // not replaced by an incomplete snippet. Maximum wire evidence is three.
  while(remaining.length){
    const ranked=eligible.map(unit=>({unit,hits:remaining.filter(r=>r.stage===unit.stage&&unit.facets.includes(r.facet))}))
      .filter(row=>row.hits.length>0).sort((a,b)=>b.hits.length-a.hits.length);
    if(!ranked.length)return null;
    const {unit,hits}=ranked[0];
    for(const id of unit.companions??[unit.id])if(!ids.includes(id))ids.push(id);
    for(const hit of hits)remaining.splice(remaining.indexOf(hit),1);
    if(ids.length>3)return null;
  }
  // Companion arrays already encode the reviewed ordering of the linked unit.
  return ids.sort((a,b)=>UNITS.findIndex(u=>u.id===a)-UNITS.findIndex(u=>u.id===b));
}

async function fingerprint(text:string):Promise<string>{
  const bytes=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(text));
  return [...new Uint8Array(bytes)].map(b=>b.toString(16).padStart(2,"0")).join("");
}
async function matchesBinding(row:ReviewedDocumentPassage,unit:EvidenceUnit):Promise<boolean>{
  return row.procedure===unit.procedure&&row.cohortScope===unit.scope&&
    row.url===unit.source.url&&row.version===unit.source.version&&row.sourceSha256===unit.source.sha&&
    row.section===unit.locator&&await fingerprint(row.excerpt)===unit.excerptSha;
}
export async function verifyProcedureBindings(ids:readonly string[],rows:readonly ReviewedDocumentPassage[]):Promise<boolean>{
  if(!ids.length||rows.length!==ids.length)return false;
  return (await Promise.all(ids.map(async id=>{
    const unit=byId.get(id);
    const row=rows.find(r=>r.id===id);
    return Boolean(unit&&row&&await matchesBinding(row,unit));
  }))).every(Boolean);
}
type EvidenceLookup=(ids:readonly string[])=>Promise<readonly ReviewedDocumentPassage[]>;
const DISCOVERY_STOP=new Set(["sinh","vien","hoc","khoa","nam","quy","dinh","dieu","khoan","cho","em","minh","toi","bao","nhieu","nao","gi","sao","la","co","duoc","khong","thi","o","dau","khi","trong","cua","va","the","a","can","biet","mot"]);
function informativeTerms(text:string):Set<string>{
  return new Set(canonical(text).split(" ").filter(t=>t.length>=2&&!DISCOVERY_STOP.has(t)&&!/^k(?:20)?\d{2}$|^20\d{2}$/.test(t)));
}
/** A lexically discovered procedure requires actual relevant verified text
 * and a unique family. Database rank/keywords do not establish intent. */
export function discoverProcedureIntent(question:string,candidates:readonly ReviewedDocumentPassage[]):ProcedureIntent|null{
  const terms=informativeTerms(question);
  if(terms.size<3)return null;
  const families=new Set(candidates.flatMap(row=>{
    const unit=byId.get(row.id);
    if(!unit)return [];
    const actual=informativeTerms(row.section+" "+row.excerpt);
    const overlap=[...terms].filter(t=>actual.has(t)).length;
    return overlap>=Math.max(3,Math.ceil(terms.size*0.65))?[unit.family]:[];
  }));
  if(families.size!==1)return null;
  const family=[...families][0];
  return parseProcedureIntent(question,family);
}

export function hasReviewedProcedureCandidate(family:Family,candidates:readonly ReviewedDocumentPassage[]):boolean {
  return candidates.some(c=>byId.get(c.id)?.family===family);
}
export async function expandReviewedProcedureEvidence(
  intent:ProcedureIntent,scope:CohortScope,candidates:readonly ReviewedDocumentPassage[],lookup?:EvidenceLookup,
):Promise<ReviewedDocumentPassage[]|null>{
  const ids=procedureUnitIds(intent,scope);
  if(!ids)return null;
  const selected=ids.map(id=>byId.get(id)!);
  const anchors=await Promise.all(candidates.map(async row=>{
    const unit=byId.get(row.id);
    return unit&&unit.family===intent.family&&unit.scope===scope&&await matchesBinding(row,unit)?unit:null;
  }));
  // Each selected clause needs an exact ranked anchor in its reviewed
  // procedure/companion locator. A different leave stage is not an anchor.
  if(!selected.every(unit=>anchors.some(a=>a&&a.companionLocator===unit.companionLocator&&a.source.sha===unit.source.sha)))return null;
  const loaded=lookup?await lookup(ids):candidates;
  const rows:ReviewedDocumentPassage[]=[];
  for(const unit of selected){
    const row=loaded.find(r=>r.id===unit.id);
    if(!row||!await matchesBinding(row,unit))return null;
    rows.push(row);
  }
  return rows;
}

/** A dependent facet edit reuses the signed procedure subject and stage.
 * A purpose-only slot edit keeps the prior requested operation; a new
 * explicit facet replaces it. Neither can inherit another domain. */
export function refineProcedureTurn(anchor:string,current:string):string|null {
  const prior=parseProcedureIntent(anchor);
  if(!prior||prior.unsupported)return null;
  const q=canonical(current);
  if(!q||procedureFamily(q)||OTHER_DOMAINS.test(q)||/\b(?:khong phai|dung hoi|bo qua)\b/.test(q))return null;
  const facets=extractFacets(q);
  if(!facets.size&&!RETURN.test(q)&&!OVERDUE.test(q)&&!CANCEL.test(q)&&!SUPPORT.test(q)&&!PURPOSE.test(q))return null;
  // Do not reinterpret a campus/date/amount-only search as academic policy.
  // The handler only calls this for a session-bound regulation token.
  const priorStages=new Set(prior.requirements.map(r=>r.stage));
  if(priorStages.size>1&&!RETURN.test(q)&&!OVERDUE.test(q)&&!CANCEL.test(q)&&!SUPPORT.test(q)&&!PURPOSE.test(q)&&!facets.has("TYPES"))return null;
  // Require a bare facet edit or explicit procedural continuation, not a
  // standalone unrelated question merely containing "where" or "when".
  const remainder=FACET_PATTERNS.reduce((text,[,pattern])=>text.replace(pattern," "),q)
    .replace(/\b(?:con|neu|minh|em|toi|vay|the|thi|sao|la|a|nhe|nha|can|phai|duoc|khong|nop|gui|hoi|cap|xin|lam|nhan|gi|do|nay|kia|nay|bao|nhieu|giay|to|han|truoc|sau|co|chua|tren|cong)\b/g," ").trim();
  if(remainder.split(/\s+/).filter(Boolean).length>2&&!RETURN.test(q)&&!OVERDUE.test(q)&&!CANCEL.test(q)&&!SUPPORT.test(q)&&!PURPOSE.test(q))return null;
  let subject:string;
  if(prior.family==="CERTIFICATE"){
    subject="giay xac nhan sinh vien";
    // Purpose identifies which certificate, not which operation to perform.
    // A short purpose-only refinement of a portal/method request must still
    // resolve that request AND prove the requested type. Explicit new facets
    // take precedence, and a support-only anchor is not a portal request.
    if(PURPOSE.test(q)&&facets.size===0&&!SUPPORT.test(q)){
      const requested=prior.requirements.filter(r=>r.stage==="CERT_REQUEST");
      if(requested.some(r=>r.facet==="LOCATION"))subject+=" o dau";
      if(requested.some(r=>r.facet==="METHOD"))subject+=" thu tuc";
    }
    if(!SUPPORT.test(q)&&!facets.has("TYPES")&&!PURPOSE.test(q)&&!CERT_APPLICATION.test(q)&&prior.requirements.some(r=>r.stage==="CERT_SUPPORT"))subject+=" chua co tren cong";
  }else{
    subject="nghi hoc tam thoi";
    if(WITHDRAW.test(q)||prior.requirements.some(r=>r.stage==="WITHDRAW_RETURN"))subject="xin thoi hoc";
    if(RETURN.test(q)||OVERDUE.test(q)||prior.requirements.some(r=>r.stage==="LEAVE_RETURN"||r.stage==="WITHDRAW_RETURN"))subject+=" nhap hoc lai";
    if(!CANCEL.test(q)&&prior.requirements.some(r=>r.stage==="LEAVE_CANCEL"))subject+=" huy hoc phan da dang ky";
    const priorNorm=canonical(anchor);
    if(PERSONAL.test(priorNorm)&&(priorStages.has("WITHDRAW_RETURN")||
      !RETURN.test(q)&&!OVERDUE.test(q)&&!priorStages.has("LEAVE_RETURN")&&
        (facets.has("ELIGIBILITY")||facets.has("TIME_LIMIT")||facets.has("TIME_COUNT"))))subject+=" ly do ca nhan";
    if(OTHER_LEAVE_REASON.test(priorNorm))return null;
  }
  const query=(subject+" "+q).trim();
  return query.length<=160?query:null;
}
