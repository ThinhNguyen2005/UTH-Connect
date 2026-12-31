// Version-bound evidence units for approved public policy excerpts. Discovery
// finds candidates, but only matching immutable reviewed text may establish a
// curated fact. The unit is a source contract, not an answer from model text.
import { foldAcademicQuestion, canonicalizeAcademicConcepts } from "./academic-intent.ts";
import type { ReviewedDocumentPassage } from "./documents.ts";
import { LEGACY_SOURCE_REVISIONS, LEGACY_PASSAGE_BINDINGS, LEGACY_POLICY_UNITS } from "./reviewed-source-catalog.ts";

import { procedureFamily, isLeaveReasonUnsupported, parseProcedureIntent, expandReviewedProcedureEvidence } from "./reviewed-procedure-evidence.ts";

export function isAcademicLeaveQuery(query:string):boolean {return procedureFamily(query)==="LEAVE";}
export function isUnverifiedLeaveReason(query:string):boolean {return isLeaveReasonUnsupported(query);}
async function digest(text:string):Promise<string> {
  const bytes=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(text));
  return [...new Uint8Array(bytes)].map(b=>b.toString(16).padStart(2,"0")).join("");
}
type EvidenceLookup=(ids:readonly string[])=>Promise<readonly ReviewedDocumentPassage[]>;
export async function selectLegacyLeaveEvidence(
  query:string,candidates:readonly ReviewedDocumentPassage[],lookup?:EvidenceLookup,
):Promise<ReviewedDocumentPassage[]|null>{
  const intent=parseProcedureIntent(query,"LEAVE");
  return intent&&intent.family==="LEAVE"?expandReviewedProcedureEvidence(intent,"K2021_K2025",candidates,lookup):null;
}

function legacyPolicyAspect(query:string):keyof typeof LEGACY_POLICY_UNITS|null {
  // A reviewed rule must answer the whole requested aspect, not a second
  // independent tuition/financial question or an actual timetable query.
  if(/\b(?:lich thi|phong thi|lich dang ky|ngay gio nao|ngay nao bat dau|hoc phi|hoc bong)\b/.test(query)) return null;
  if (/\bdang ky (?:hoc phan|hoc tap)\b/.test(query)&&/\b(?:nam dau|nam nhat|nam thu nhat|tan sinh vien|hoc ky dau|hoc ky chinh dau tien)\b/.test(query)&&
    !/\b(?:ngoai ngu|tieng anh|tien quyet|song hanh)\b/.test(query))return "firstSemesterRegistration";
  const creditLimit=/\btin chi\b/.test(query)&&/\b(?:toi da|nhieu nhat|bao nhieu|gioi han)\b/.test(query)&&/\bdang ky\b/.test(query);
  const minCredit=/\btin chi\b/.test(query)&&/\b(?:toi thieu|it nhat)\b/.test(query)&&/\bdang ky\b/.test(query);
  const summer=/\b(?:hoc ky he|ky he|hoc ky phu|ky phu)\b/.test(query);
  if(minCredit&&!summer&&!/\b(?:toi da|nhieu nhat)\b/.test(query))return "minimumCredits";
  if(creditLimit&&!summer&&!minCredit&&!/\b(?:no tin chi|thieu tin chi|khong dat tin chi)\b/.test(query))return "warningCreditCap";
  const registration=/\bdang ky (?:hoc phan|hoc tap)\b/.test(query);
  const prereq=/\b(?:tien quyet|hoc truoc|song hanh)\b/.test(query);
  const where=/\b(?:o dau|cong nao|trang nao|truc tuyen)\b/.test(query);
  const eligibility=/\b(?:dieu kien|yeu cau)\b/.test(query);
  if(registration&&where&&eligibility&&!/\b(?:ngoai ngu|tieng anh|anh van)\b/.test(query))return "registrationOverview";
  if(registration&&/\b(?:ngoai ngu|tieng anh|anh van)\b/.test(query))return "registrationEnglish";
  if(prereq&&!registration)return "prerequisiteDefinitions";
  if(registration&&/\b(?:dieu kien|yeu cau)\b/.test(query))return "registrationRequirements";
  if(registration&&/\b(?:o dau|cong nao|trang nao|truc tuyen)\b/.test(query)&&!prereq)return "registrationPortal";
  const appeal=/\bphuc khao\b/.test(query);
  if(appeal&&/\b(?:ai cham|nguoi cham|giang vien cham|cham lai)\b/.test(query)&&!/\b(?:bao lau|may ngay|han nop|le phi|mat phi)\b/.test(query))return "appealReview";
  const online=/\b(?:online|truc tuyen)\b/.test(query);
  if(/\b(?:do an|khoa luan)\b/.test(query)&&online&&/\b(?:trong so|phan tram|ty trong)\b/.test(query))return "thesisOnlineAssessment";
  const assessment=/\b(?:diem qua trinh|diem ket thuc hoc phan|thi ket thuc hoc phan|diem thanh phan|danh gia)\b/.test(query);
  const absence=/\b(?:vang thi|vang mat|vang buoi danh gia|bo thi|khong du thi)\b/.test(query);
  const zero=/\b(?:diem 0|0 diem|bi 0|bang 0|la 0)\b/.test(query);
  if(absence&&assessment)return zero?"assessmentAbsentZero":"assessmentAbsence";
  if(assessment&&zero&&!/\b(?:phuc khao|thi lai|hoan thi|sua diem|khieu nai)\b/.test(query))return "assessmentZero";
  if(assessment&&/\b(?:danh gia lai|thi lai)\b/.test(query)&&!appeal)return "reassessment";
  if(/\b(?:thi nghiem|thuc hanh)\b/.test(query)&&/\b(?:diem|danh gia|tham du)\b/.test(query)&&!/\btin chi\b/.test(query))return "labAssessment";
  if(/\b(?:(?:bao nhieu|may|so|toi thieu|it nhat) diem thanh phan|diem thanh phan (?:co )?(?:bao nhieu|may)\b)/.test(query)&&!zero&&!/\b(?:qua mon|dat diem|diem dat)\b/.test(query))return "assessmentComponents";
  if(assessment&&!online&&/\b(?:trong so|phan tram|ty trong)\b/.test(query))return "assessmentWeights";
  const retake=/\b(?:hoc lai|rot mon|khong dat hoc phan)\b/.test(query);
  const improve=/\bhoc cai thien\b/.test(query);
  if(retake&&improve)return null;
  if(retake){
    if(/\b(?:tu chon|hoc phan tu chon)\b/.test(query))return "retakeElective";
    if(/\b(?:bat buoc|hoc phan bat buoc)\b/.test(query))return "retakeRequired";
    if(!/\b(?:cot loi|tin chi no|hoc phi)\b/.test(query))return "retakeGeneral";
  }
  if(improve&&!/\b(?:bat buoc|duoi 2|tich luy du|du tin chi|thanh phan)\b/.test(query))return "retakeImprove";
  if(/\b(?:diem hoc phan|diem tong ket|diem chu|thang diem|lam tron|diem dat|qua mon|diem f|diem d)\b/.test(query)&&
    !/\b(?:hoc lai|hoc cai thien|thi lai|phuc khao|truc tuyen|thuc hanh|tin chi|diem ca nhan)\b/.test(query))return "gradeScale";
  return null;
}

// General evidence-first selection for queries outside the typed safety
// aspects. Ranking does not establish a fact: a unique complete unit must
// have independent overlap with actual source text/locator, never search
// keywords or the document title. Typed facets remain guardrails for
// high-impact distinctions, not question/answer templates.
const DISCOVERY_META=new Set(["quy","dinh","che","sinh","vien","truong","khoa","nam","cho","em","minh","toi","ban","hoi","can","biet","bao","nhieu","may","nao","gi","la","co","khong","duoc","thi","o","dau","nhu","the","va","cua","trong","ve","tu","theo","mot","hai","sao","vay","nhe","nha","roi"]);
function relevantTerms(text:string):Set<string>{
  const normalized=canonicalizeAcademicConcepts(foldAcademicQuestion(text));
  return new Set(normalized.split(" ").filter(t=>t.length>=2&&!DISCOVERY_META.has(t)&&!/^k[0-9]{2,4}$|^20[0-9]{2}$/.test(t)));
}

function discoverLegacyUnit(query:string,candidates:readonly ReviewedDocumentPassage[]):string|null {
  if(/\b(?:hoc phi|hoc bong|lich thi|phong thi|lich dang ky|ngay gio nao|ngay nao bat dau)\b/.test(query))return null;
  const terms=relevantTerms(query);
  if(terms.size<3)return null;
  const ranked=Object.entries(LEGACY_POLICY_UNITS).flatMap(([id,unit])=>{
    // Generic unit discovery cannot displace an independently relevant
    // non-catalogue primary result simply because a lower-ranked unit exists.
    if(!candidates[0]||!unit.ids.includes(candidates[0].id))return [];
    const anchors=candidates.filter(row=>unit.ids.includes(row.id));
    if(!anchors.length)return [];
    const matched=new Set<string>();
    let anchorHits=0;
    for(const row of anchors){
      const actual=relevantTerms(row.section+" "+row.excerpt);
      const overlap=[...terms].filter(t=>actual.has(t));
      anchorHits=Math.max(anchorHits,overlap.length);
      for(const t of overlap)matched.add(t);
    }
    if(anchorHits<3||matched.size/terms.size<0.8)return [];
    return [{id,unit,coverage:matched.size,rank:Math.min(...anchors.map(row=>candidates.indexOf(row)))}];
  }).sort((a,b)=>b.coverage-a.coverage||a.rank-b.rank||a.unit.ids.length-b.unit.ids.length);
  if(!ranked.length)return null;
  const top=ranked[0];
  // A tied competing unit is ambiguity, not permission to guess. Prefer
  // minimal complete unit only if it is a subset of the other tied unit.
  if(ranked.some(other=>other.id!==top.id&&other.coverage===top.coverage&&other.rank===top.rank&&
    !top.unit.ids.every(id=>other.unit.ids.includes(id))))return null;
  return top.id;
}

/** Null means not a supported curated unit, while an empty array means a
 * relevant reviewed unit was discovered but failed integrity/completeness. */
export async function selectLegacyAcademicEvidence(
  query:string,candidates:readonly ReviewedDocumentPassage[],lookup?:EvidenceLookup,
):Promise<{ rows:ReviewedDocumentPassage[] }|null> {
  const aspect=legacyPolicyAspect(query);
  const typed=aspect?LEGACY_POLICY_UNITS[aspect]:undefined;
  // A typed facet still requires a ranked source anchor. Generic wording
  // may discover a complete reviewed unit from the actual source candidates,
  // rather than requiring a hard-coded phrase.
  const queryTerms=relevantTerms(query);
  const typedAnchors=typed?candidates.filter(row=>typed.ids.includes(row.id)):[];
  // Facet classification constrains permissible units, but is not authority
  // to jump directly to a fixed answer. Require a retrieved actual source
  // anchor whose excerpt/locator independently corroborates the subject;
  // a lower-ranked anchor must still cover the relevant query terms.
  const corroborated=typedAnchors.some(row=>{
    const actual=relevantTerms(row.section+" "+row.excerpt);
    const overlap=[...queryTerms].filter(term=>actual.has(term)).length;
    const threshold=row===candidates[0]?2:Math.max(2,Math.ceil(queryTerms.size*0.45));
    return overlap>=threshold;
  });
  const discovered=typed&&corroborated?aspect:!typed?discoverLegacyUnit(query,candidates):null;
  if(!discovered)return null;
  const unit=LEGACY_POLICY_UNITS[discovered];
  const rows:ReviewedDocumentPassage[]=[];
  const loaded=lookup?await lookup(unit.ids):candidates;
  for(const id of unit.ids){
    const row=loaded.find(r=>r.id===id);
    const binding=LEGACY_PASSAGE_BINDINGS[id];
    const source=binding?LEGACY_SOURCE_REVISIONS[binding.revision]:undefined;
    if(!row||!binding||!source||row.sourceSha256!==source.sha||row.url!==source.url||row.version!==source.version||
      row.cohortScope!=="K2021_K2025"||row.section!==binding.section||await digest(row.excerpt)!==binding.sha) return {rows:[]};
    rows.push(row);
  }
  return {rows};
}
