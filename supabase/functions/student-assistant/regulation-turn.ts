import { canonicalizeAcademicConcepts, foldAcademicQuestion } from "./academic-intent.ts";

// Applicability qualifiers, not answers. Only current wording or an explicit
// dependent refinement of the signed previous question may set them.
type QualifierKind="WARNING"|"GOOD_STANDING"|"SUMMER"|"FIRST_YEAR"|"MANDATORY"|"ELECTIVE"|"CONDITION_COURSE"|"CORE_COURSE"|"ONLINE"|"THESIS"|"PERSONAL_LEAVE";
const QUALIFIERS:ReadonlyArray<{kind:QualifierKind;pattern:RegExp}>= [
  {kind:"WARNING",pattern:/\bcanh bao hoc tap\b/},
  {kind:"GOOD_STANDING",pattern:/\b(?:(?:hoc luc|xep loai|loai|tich luy)\s+(?:kha|gioi|xuat sac)|(?:kha|gioi|xuat sac)\s+tro len)\b/},
  {kind:"SUMMER",pattern:/\b(?:hoc ky he|ky he|hoc ky phu|ky phu)\b/},
  {kind:"FIRST_YEAR",pattern:/\b(?:nam nhat|nam dau(?: tien)?|nam hoc dau tien|nam thu nhat|tan sinh vien|hoc ky (?:chinh )?dau(?: tien)?)\b/},
  {kind:"MANDATORY",pattern:/\b(?:hoc phan|mon) bat buoc\b/},
  {kind:"ELECTIVE",pattern:/\b(?:hoc phan|mon) tu chon\b/},
  {kind:"CONDITION_COURSE",pattern:/\b(?:hoc phan|mon) dieu kien\b/},
  {kind:"CORE_COURSE",pattern:/\b(?:hoc phan|mon) cot loi\b/},
  {kind:"ONLINE",pattern:/\b(?:truc tuyen|online)\b/},
  {kind:"THESIS",pattern:/\b(?:do an|khoa luan)\b/},
  {kind:"PERSONAL_LEAVE",pattern:/\b(?:ly do|nhu cau) ca nhan\b/},
];
const CREDIT_LOAD=/\btin chi\b/;
const CREDIT_CAP=/\b(?:toi da|nhieu nhat|bao nhieu|gioi han|toi thieu|it nhat)\b/;
const REGISTER=/\bdang ky\b/;
const LEVEL=/\b(?:muc|lan)\s+(?:thu\s+)?(1|2|3|mot|hai|ba|nhat)\b/;
const WARNING_LEVEL=/\bcanh bao(?: hoc tap| hoc vu)?\s*(?:muc|lan)\s+(?:thu\s+)?(1|2|3|mot|hai|ba|nhat)\b/;
const DEPENDENT=/^(?:con|neu|the|vay|truong hop)\b|\b(?:thi sao|the nao|sao vay)\b$/;
const INDEPENDENT_ASK=/\b(?:khi nao|luc nao|bao lau|o dau|vi sao|tai sao|dieu kien|tieu chi|bao nhieu|nhu the nao|la gi|co duoc|phai lam gi)\b/;

function canonical(raw:string):string {
  return canonicalizeAcademicConcepts(foldAcademicQuestion(raw));
}
export function isCreditLoadQuestion(raw:string):boolean {
  const q=canonical(raw);
  return CREDIT_LOAD.test(q)&&CREDIT_CAP.test(q)&&(REGISTER.test(q)||/\b(?:hoc ky|ky chinh|ky phu)\b/.test(q));
}

function normalizedQualifierText(q:string):string {
  return q.replace(WARNING_LEVEL,(_,level)=>`canh bao hoc tap muc ${level}`);
}

/** A qualifier-only follow-up is not a fresh question about general warning
 * criteria. Replace the previous qualifier in a known requested relation,
 * never turn a new complete question into a stale compound query. */
export function refineRegulationTurn(anchor:string,current:string):{question:string;ambiguous:boolean}|null {
  const prior=normalizedQualifierText(canonical(anchor));
  let next=normalizedQualifierText(canonical(current));
  if(!isCreditLoadQuestion(prior)||isCreditLoadQuestion(next)||(!DEPENDENT.test(next)&&!LEVEL.test(next)))return null;
  if(INDEPENDENT_ASK.test(next))return null;
  next=next.replace(/\bcanh bao(?! hoc tap)\b/g,"canh bao hoc tap");
  const warning=QUALIFIERS[0].pattern.test(next);
  const good=QUALIFIERS[1].pattern.test(next);
  const summer=QUALIFIERS[2].pattern.test(next);
  const firstYear=QUALIFIERS[3].pattern.test(next);
  const priorWarning=QUALIFIERS[0].pattern.test(prior);
  const levelOnly=priorWarning&&LEVEL.test(next);
  if(!(warning||good||summer||firstYear||levelOnly))return null;
  // Contradictory/negative states are not safely resolved by appending.
  if(/\b(?:khong bi|khong phai|khong thuoc|khong canh bao|khong con)\b/.test(next)||warning&&good)return {question:next,ambiguous:true};
  // A standing change replaces existing standing; a term change replaces
  // existing semester instead of combining mutually exclusive scopes.
  let base=prior.replace(/\b(?:k\s*(?:20)?\d{2}|khoa\s+(?:tuyen sinh\s+)?(?:nam\s+)?(?:20)?\d{2})\b/g," ")
    .replace(/\b(?:con|thi sao|sao vay)\b/g," ");
  if(warning||good||levelOnly){
    base=base.replace(/\b(?:bi |dang |thuoc )?canh bao hoc tap(?:\s+(?:muc|lan)(?:\s+thu)?\s+(?:1|2|3|mot|hai|ba|nhat))?\b/g," ")
      .replace(/\b(?:(?:hoc luc|xep loai|loai|tich luy)\s+(?:kha|gioi|xuat sac)|(?:kha|gioi|xuat sac)\s+tro len)\b/g," ");
  }
  if(summer)base=base.replace(/\b(?:hoc ky chinh|ky chinh|hoc ky he|ky he|hoc ky phu|ky phu)\b/g," ");
  if(firstYear)base=base.replace(/\b(?:nam nhat|nam dau(?: tien)?|nam hoc dau tien|nam thu nhat|tan sinh vien|hoc ky (?:chinh )?dau(?: tien)?)\b/g," ");
  const refined=levelOnly&&!warning?`canh bao hoc tap ${next.match(LEVEL)?.[0]??""}`:next.replace(/^(?:con|neu|the|vay|truong hop)\s+/,"").replace(/\s+(?:thi sao|sao vay)$/,"");
  const combined=(base+" "+refined).replace(/\s+/g," ").trim();
  // Never persist or query a truncated effective question.
  return combined.length<=160?{question:combined,ambiguous:false}:{question:next,ambiguous:true};
}

/** Match restrictions in the current effective question against actual
 * excerpt wording. Every selected restricted answer must present a matching
 * clause before a general/default clause. Metadata/rank alone is not proof. */
export function normalizeRegulationQualifierQuestion(raw:string):string {
  const q=normalizedQualifierText(canonical(raw));
  return isCreditLoadQuestion(q)?q.replace(/\bcanh bao(?! hoc tap)\b/g,"canh bao hoc tap"):q;
}
export function requestedQualifierKinds(question:string):QualifierKind[] {
  const q=normalizeRegulationQualifierQuestion(question);
  const load=isCreditLoadQuestion(q);
  const registration=REGISTER.test(q);
  const assessment=/\b(?:diem|danh gia|thi|phuc khao|hoc lai|hoc cai thien|rot mon|do an|khoa luan)\b/.test(q);
  const leave=/\b(?:bao luu|nghi hoc tam thoi|nhap hoc lai|tro lai hoc)\b/.test(q);
  // A subject isn't a qualifier: when warning applies is a different
  // question from the registration cap for an already-warned student.
  const applies=(kind:QualifierKind):boolean=>{
    switch(kind){
      case "WARNING":case "GOOD_STANDING":return load;
      case "SUMMER":case "FIRST_YEAR":return load||registration;
      case "MANDATORY":case "ELECTIVE":case "CONDITION_COURSE":case "CORE_COURSE":return assessment||registration;
      case "ONLINE":case "THESIS":return assessment;
      case "PERSONAL_LEAVE":return leave&&/\b(?:dieu kien|bao lau|thoi gian|toi da|toi thieu|it nhat|may (?:ky|hoc ky|nam)|bao nhieu (?:ky|hoc ky|nam)|co duoc|duoc khong)\b/.test(q);
    }
  };
  return QUALIFIERS.filter(({kind,pattern})=>applies(kind)&&pattern.test(q)).map(q=>q.kind);
}
export function qualifierCoverage(question:string,excerpt:string):number {
  const requested=requestedQualifierKinds(question);
  const text=normalizedQualifierText(canonical(excerpt));
  return QUALIFIERS.filter(({kind,pattern})=>requested.includes(kind)&&pattern.test(text)).length;
}
export function requiredQualifierCoverage(question:string,excerpts:readonly string[]):boolean {
  const requested=requestedQualifierKinds(question);
  if(!requested.length)return true;
  const text=normalizedQualifierText(canonical(excerpts.join(" ")));
  return QUALIFIERS.filter(({kind})=>requested.includes(kind)).every(({pattern})=>pattern.test(text));
}


// A dependent facet must be evidenced independently of the previously
// resolved subject. These checks are intentionally conservative: a
// general policy excerpt mentioning the subject is not proof of where,
// who, documents, price or time for the newly requested action.
type ContextFacet="LOCATION"|"TIME"|"ACTOR"|"DOCUMENTS"|"AMOUNT";
const DEPENDENT_FACETS: ReadonlyArray<[ContextFacet,RegExp,RegExp]>=[
  ["LOCATION",/\b(?:o dau|noi nao|cong nao|trang nao|where)\b/,/\b(?:portal|cong sinh vien|cong thong tin|trang thong tin|phong dao tao|dang ky tai|nop tai|gui qua|thong qua)\b/],
  ["TIME",/\b(?:bao lau|khi nao|thoi han|han nop|han chot|may ngay|may tuan|when|how long)\b/,/\b(?:\d+\s+(?:ngay|tuan|thang|nam|hoc ky|gio)|truoc khi|sau khi|ke tu|cham nhat|thoi han)\b/],
  ["ACTOR",/\b(?:hoi ai|ai cham|ai duyet|ai cap|ai xu ly|lien he ai|who)\b/,/\b(?:giang vien|khoa vien|bo mon|hieu truong|phong dao tao|phong thanh tra|don vi)\b/],
  ["DOCUMENTS",/\b(?:giay to gi|ho so gi|can giay to|can ho so)\b/,/\b(?:giay to|ho so|don xin|don theo mau|bang ket qua|ban sao)\b/],
  ["AMOUNT",/\b(?:bao nhieu tien|muc phi|le phi|mat phi|how much)\b/,/\b(?:\d+(?:\s+\d+)*\s*(?:dong|vnd|nghin|ngan|trieu)|mien phi)\b/],
];
export function dependentFacetCovered(question:string,excerpts:readonly string[]):boolean {
  const q=canonical(question);
  const actual=canonical(excerpts.join(" "));
  return DEPENDENT_FACETS.filter(([,needle])=>needle.test(q)).every(([, ,evidence])=>evidence.test(actual));
}
