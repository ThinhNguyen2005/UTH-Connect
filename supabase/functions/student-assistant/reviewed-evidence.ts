// Version-bound evidence units for approved public policy excerpts. Discovery
// finds candidates, but only matching immutable reviewed text may establish a
// curated fact. The unit is a source contract, not an answer from model text.
import { foldAcademicQuestion, canonicalizeAcademicConcepts } from "./academic-intent.ts";
import type { ReviewedDocumentPassage } from "./documents.ts";
import { LEGACY_SOURCE_REVISIONS, LEGACY_PASSAGE_BINDINGS, LEGACY_POLICY_UNITS } from "./reviewed-source-catalog.ts";

const OLD_SOURCE = "https://daotao.ut.edu.vn/userfiles/files/Quy%20che/Quy%20dinh%20cua%20Truong/2021-Quyet%20dinh%20ban%20hanh%20Quy%20che%20dao%20tao%20tin%20chi%20theo%20thong%20thu%2008.pdf";
const OLD_SHA = "7a94dbd015bdba1298493f480194d42f7dca37b18b0781b3a0f3480026efac05";
const PREFIX = "uth-draft-20261229-leave-";
type LeaveAspect = "personal" | "duration" | "docs" | "cancel-courses" | "return" | "return-overdue" | "withdraw-return";
const LEAVE_UNITS: Readonly<Record<LeaveAspect, { id?:string; section:string; sha:string }>> = {
  personal: {
    section:"Điều 31, khoản 1, tr.26",
    sha:"a90b5de80c53c0722e35a34a40f3ba238b99d631666eead41b51c52e50e04346",
  },
  duration: {
    section:"Điều 31, khoản 1, tr.26",
    sha:"96d69efe40051280b2f88c70b3c2efabb2f41aa2beab937be989b18a970423a0",
  },
  docs: {
    section:"Điều 31, khoản 2, tr.26",
    sha:"64a7450eede507b423582c7ae9afa83c19eafd87dce59560ce6427aae1d6190c",
  },
  "cancel-courses": {
    section:"Điều 31, sau khoản 2, tr.26",
    sha:"02abf610d95e4d743e434460dc0ec76a26c9daa290162cb16cb763fce8244054",
  },
  "return":{id:"uth-draft-20261229-return",section:"Điều 31, khoản 4, tr.26",sha:"f786227fa662597ff4aee2952c60acd62339965ea66235563a8c727a3a03a6fd"},
  "return-overdue":{id:"uth-draft-20261229-return-overdue",section:"Điều 31, khoản 5, tr.27",sha:"113db3ac8f9a9b9859910777c75643f70a00e124eea43cbd7cd47cbc5525dcf8"},
  "withdraw-return":{id:"uth-draft-20261229-withdraw-return",section:"Điều 32, khoản 2, tr.27",sha:"c5c0ba1b4412db993a3e3e0d8c54a59eabf19b0e2bdfff8cf596967dc7abf3d0"},
};

export function isAcademicLeaveQuery(query:string):boolean {
  return /\b(?:bao luu|nghi hoc tam thoi|nhap hoc lai|tro lai hoc|quay lai hoc|xin thoi hoc)\b/.test(query) &&
    !/\b(?:diem|tin chi)\s+(?:cua|hoc phan)\b/.test(query);
}

export function isUnverifiedLeaveReason(query:string):boolean {
  return isAcademicLeaveQuery(query) &&
    /\b(?:benh|om|thai san|nghia vu quan su|tai nan|suc khoe|kho khan tai chinh)\b/.test(query) &&
    /\b(?:bao lau|thoi gian|toi da|may (?:ky|hoc ky|nam)|bao nhieu (?:ky|hoc ky|nam)|dieu kien|duoc phep|co duoc|duoc khong)\b/.test(query);
}

function leaveAspects(query:string):LeaveAspect[] {
  if (!isAcademicLeaveQuery(query) || isUnverifiedLeaveReason(query) || /\b(?:hoc phi|hoc bong|tot nghiep|phuc khao|thi lai)\b/.test(query)) return [];
  // This approved source subset only establishes personal leave eligibility
  // and duration. It does not establish health, service, or hardship rules.
  const specificOtherReason=/\b(?:benh|om|thai san|nghia vu quan su|tai nan|suc khoe|kho khan tai chinh)\b/.test(query);
  const reentry=/\b(?:nhap hoc lai|tro lai hoc|quay lai hoc|hoc tiep|tro lai truong|quay lai truong)\b/.test(query);
  const overdue=/\b(?:qua han|het han|qua thoi gian|het thoi gian|khong (?:nop don|lam don|tro lai|nhap hoc lai)|khong co ly do chinh dang)\b/.test(query);
  const withdraw=/\b(?:xin thoi hoc|da thoi hoc)\b/.test(query);
  if(withdraw&&reentry)return ["withdraw-return"];
  // Return procedure/deadline and overdue consequence can be asked
  // together; preserve both independently evidenced aspects.
  if(overdue){
    const deadline=/\b(?:may tuan|bao nhieu tuan|truoc bao lau|thoi han nop|nop khi nao|nop truoc|can nop|phai nop|thu tuc|ho so)\b/.test(query);
    return reentry&&deadline ? ["return","return-overdue"] : ["return-overdue"];
  }
  if(reentry)return ["return"];
  const duration=/\b(?:bao lau|thoi gian|toi da|may (?:ky|hoc ky|nam)|bao nhieu (?:ky|hoc ky|nam))\b/.test(query);
  const eligibility=/\b(?:dieu kien|duoc phep|co duoc|duoc khong)\b/.test(query);
  if(specificOtherReason && (duration || eligibility))return [];
  const aspects:LeaveAspect[]=[];
  if (duration) aspects.push("duration");
  if (/\b(?:ho so|giay to|don xin|nop (?:don|o dau)|thu tuc|cach xin)\b/.test(query)) aspects.push("docs");
  if (/\b(?:huy (?:mon|hoc phan)|mon da dang ky|hoc phan da dang ky)\b/.test(query)) aspects.push("cancel-courses");
  if (!specificOtherReason && !aspects.includes("cancel-courses") &&
    (/\bdieu kien\b/.test(query) || !duration && (eligibility || /\b(?:ly do ca nhan|nhu cau ca nhan)\b/.test(query)))) aspects.push("personal");
  return aspects;
}

async function digest(text:string):Promise<string> {
  const bytes=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(text));
  return [...new Uint8Array(bytes)].map(b=>b.toString(16).padStart(2,"0")).join("");
}

type EvidenceLookup=(ids:readonly string[])=>Promise<readonly ReviewedDocumentPassage[]>;
function leaveId(aspect:LeaveAspect):string {return LEAVE_UNITS[aspect].id??PREFIX+aspect;}
export async function selectLegacyLeaveEvidence(
  query:string, candidates:readonly ReviewedDocumentPassage[], lookup?:EvidenceLookup,
): Promise<ReviewedDocumentPassage[]|null> {
  const aspects=leaveAspects(query);
  if (!aspects.length || aspects.length>3) return null;
  const selected:ReviewedDocumentPassage[]=[];
  const ids=aspects.map(leaveId);
  // A leave-domain hit alone cannot justify a re-entry/duration/application
  // rule. Require ranked evidence of the selected aspect, not a different
  // Article 31 passage, before expanding reviewed companion clauses.
  const selectedSections=new Set(aspects.map(a=>LEAVE_UNITS[a].section));
  if(!candidates.some(row=>ids.includes(row.id)||
    Object.keys(LEAVE_UNITS).some(a=>leaveId(a as LeaveAspect)===row.id&&
      row.url===OLD_SOURCE&&row.sourceSha256===OLD_SHA&&selectedSections.has(row.section))))return null;
  const loaded=lookup?await lookup(ids):candidates;
  for (const aspect of aspects) {
    const unit=LEAVE_UNITS[aspect];
    const row=loaded.find(r=>r.id===leaveId(aspect));
    if (!row || row.url!==OLD_SOURCE || row.sourceSha256!==OLD_SHA ||
      row.version!=="750/QĐ-ĐHGTVT (2021)" || row.section!==unit.section ||
      row.cohortScope!=="K2021_K2025" || await digest(row.excerpt)!==unit.sha) return null;
    selected.push(row);
  }
  return selected;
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
