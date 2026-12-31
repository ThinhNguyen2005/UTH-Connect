// A shared, typed relation rather than independent keyword hits. A tuition
// amount, an event registration or membership fee is not this relation.
export function foldAcademicQuestion(value: string): string {
  return value.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/gi, "d")
    .toLowerCase().replace(/[^a-z0-9]+/g, " ").replace(/\s+/g, " ").trim();
}
export type AcademicRelation = "TUITION_REGISTRATION";

export function academicRelation(question: string): AcademicRelation | null {
  const text = foldAcademicQuestion(question)
    .replace(/\b(?:dkhp|dk hp)\b/g, "dang ky hoc phan")
    .replace(/\b(?:dang ki|dk)\b/g, "dang ky")
    .replace(/\b(?:hp|tien hoc phi|tien hoc|tuition)\b/g, "hoc phi")
    .replace(/\bcourse registration\b/g, "dang ky hoc phan");
  if (/\b(?:su kien|clb|hoi thao|workshop|event|phong tro|tuyen sinh|nhap hoc|mien giam|mien hoc phi|hoc bong|giam hoc phi|bao nhieu tien|muc thu|don gia|gia bao nhieu|price|how much)\b/.test(text)) return null;
  const payment = /\b(?:hoc phi|dong tien)\b/.test(text) &&
    /\b(?:dong|nop|tra|no|chua hoan thanh|hoan thanh|unpaid|paid|pay|debt|arrears)\b/.test(text);
  const registration = /\b(?:dang ky\s+(?:hoc phan|hoc tap|mon|tin chi|lop)|mo khoa(?:\s+\w+){0,3}\s+dang ky|khoa dang ky|register(?: for)? courses?)\b/.test(text);
  const relationship = /\b(?:chua|khong|no|hoan thanh|sau khi|mo khoa|khoa dang ky|unpaid|paid|arrears|debt|can|duoc|dc|ko)\b/.test(text);
  return payment && registration && relationship ? "TUITION_REGISTRATION" : null;
}

export function canonicalTuitionRegistrationQuery(cohort: "K2021_K2025" | "K2026_PLUS"): string {
  return `chua hoan thanh dong hoc phi tam ngung dang ky hoc phan hoc ky ke tiep ${cohort === "K2021_K2025" ? "K2023" : "K2026"}`;
}

// Planning gate only: this does not establish an academic relation or permit
// claims without independently reviewed evidence.
export function hasAcademicAnchor(question: string): boolean {
  const text = canonicalizeAcademicConcepts(foldAcademicQuestion(question));
  return /\b(?:sinh vien|hoc phan|mon hoc|mon moi|tin chi|hoc phi|tien hoc|hoc bong|dkhp|dang k[yi] mon|dang k[yi] hoc|bao luu|tot nghiep|bang diem|diem thi|diem hoc|diem tich luy|hoc ky|ky hoc|nhap hoc|tuyen sinh|chuong trinh dao tao|tuition|credits?|course registration|transcript|grade|degree|semester|student status)\b/.test(text)
    || /\b(?:no|dong|nop|chua dong|chua nop)\s+hp\b/.test(text);
}

// A signed tuition-registration context may interpret these *short* answers
// as payment-state changes. Independent questions must be classified normally.
export function tuitionPaymentFollowUp(question: string): "DEBT" | "PAID" | null {
  const text = foldAcademicQuestion(question)
    .replace(/^(?:(?:the|vay|con|neu|minh|em|toi)\s+)*/, "")
    .replace(/\s+(?:thi sao|sao|the nao|nhe|nha|a|vay|roi a)$/, "");
  if (/^(?:con no|no|chua (?:dong|nop|tra|hoan thanh)|khong (?:dong|nop))(?:\s+(?:hoc phi|hp|tien hoc))?$/.test(text)) return "DEBT";
  if (/^(?:da )?(?:dong|nop|tra|hoan thanh)(?:\s+(?:du|hoc phi|hp|tien hoc)){0,2}\s+roi$/.test(text) ||
    /^(?:da (?:dong|nop|tra)|dong du|nop du)(?:\s+(?:hoc phi|hp|tien hoc))?$/.test(text)) return "PAID";
  return null;
}

// Topic names and question facets are UX metadata, not policy answers. A
// clarification may refer to an independently recognized subject only; avoid
// suggesting a different policy or inventing the student's cohort.
type AcademicSubject = "leave"|"certificate"|"graduation"|"assessment"|"credits"|"tuition"|"registration";
const SUBJECTS: ReadonlyArray<[AcademicSubject,RegExp,readonly [string,string]]> = [
  ["leave",/\b(?:bao luu|nghi hoc tam thoi|tro lai hoc|nhap hoc lai|quay lai hoc|thoi hoc|academic leave)\b/,["việc nghỉ học tạm thời hoặc trở lại học","academic leave or returning to study"]],
  ["certificate",/\b(?:giay xac nhan sinh vien|giay xac nhan sv|giay to sinh vien|gxnsv|proof of enrollment|student status certificate)\b/,["giấy xác nhận sinh viên","student certificates"]],
  ["graduation",/\b(?:tot nghiep|bang cap|degree|graduation)\b/,["tốt nghiệp","graduation"]],
  ["assessment",/\b(?:diem thi|diem hoc|bang diem|diem tich luy|thi lai|diem so|diem thanh phan|phuc khao|grade|transcript|exam)\b/,["điểm hoặc đánh giá học phần","course grades or assessment"]],
  ["credits",/\b(?:tin chi|tiet ly thuyet|tiet thuc hanh|credits?)\b/,["tín chỉ và khối lượng học tập","credits and study load"]],
  ["tuition",/\b(?:hoc phi|tien hoc|tuition|nop hp|dong hp|no hp)\b/,["học phí","tuition"]],
  ["registration",/\b(?:dang k[yi] hoc phan|dkhp|chon mon|dang k[yi] mon|mon moi|course registration)\b/,["đăng ký học phần","course registration"]],
];
function academicSubject(text:string):AcademicSubject|null {
  const q=canonicalizeAcademicConcepts(foldAcademicQuestion(text));
  const found=SUBJECTS.filter(([,pattern])=>pattern.test(q));
  // A subject expressed as a broader term of another recognized domain
  // must not generate chips from the broader unrelated domain.
  if(found.length===1)return found[0][0];
  if(found.some(([id])=>id==="leave")&&found.every(([id])=>["leave","registration","credits"].includes(id)))return "leave";
  if(found.some(([id])=>id==="assessment")&&found.every(([id])=>["assessment","credits"].includes(id)))return "assessment";
  return null;
}
const PROMPTS:Readonly<Record<AcademicSubject,readonly [readonly string[],readonly string[]]>> = {
  leave:[["Điều kiện nghỉ học tạm thời là gì?","Thủ tục trở lại học sau khi nghỉ tạm thời?"],
    ["What are the conditions for academic leave?","How do I return to study after academic leave?"]],
  certificate:[["Xin giấy xác nhận sinh viên ở đâu?","Có những loại giấy xác nhận sinh viên nào?"],
    ["Where can I request a student certificate?","Which student certificates are available?"]],
  graduation:[["Điều kiện xét tốt nghiệp là gì?","Khi nào có quyết định công nhận tốt nghiệp?"],
    ["What are the graduation eligibility requirements?","When is the graduation decision issued?"]],
  assessment:[["Cách tính điểm học phần như thế nào?","Điều kiện phúc khảo điểm thi là gì?"],
    ["How are course grades calculated?","What are the conditions for an exam appeal?"]],
  credits:[["Một tín chỉ lý thuyết bao nhiêu tiết?","Một tín chỉ thực hành bao nhiêu tiết?"],
    ["How many theory lectures are in one credit?","How many practical lectures are in one credit?"]],
  tuition:[["Học phí một tín chỉ là bao nhiêu?","Chưa đóng học phí có đăng ký học phần được không?"],
    ["How much is tuition per credit?","Does unpaid tuition affect course registration?"]],
  registration:[["Đăng ký học phần ở đâu?","Điều kiện đăng ký học phần là gì?"],
    ["Where can courses be registered?","What are the course registration requirements?"]],
};
export function academicClarificationPrompts(question:string,locale:"vi"|"en"):string[]{
  const subject=academicSubject(question);
  return subject?[...PROMPTS[subject][locale==="vi"?0:1]]:[];
}
export function academicClarificationText(
  question:string,locale:"vi"|"en",status:"NEEDS_CLARIFICATION"|"INSUFFICIENT_EVIDENCE"|"SOURCE_UNAVAILABLE",
  missingCohort=false,degraded=false,
):string {
  const subject=academicSubject(question);
  const label=SUBJECTS.find(([id])=>id===subject)?.[2][locale==="vi"?0:1];
  if(degraded)return locale==="vi"?"Mình chưa truy cập được nguồn quy định UTH lúc này. Bạn thử lại sau nhé.":"I could not reach the verified UTH sources. Please try again later.";
  if(missingCohort)return locale==="vi"
    ? `Bạn học khóa nào? Mình cần biết khóa tuyển sinh để đối chiếu đúng quy định${label?" về "+label:""}.`
    : `Which entrance cohort are you in? I need that to check the applicable rule${label?" about "+label:""}.`;
  if(status==="NEEDS_CLARIFICATION")return locale==="vi"
    ? `Bạn muốn biết điều kiện, thủ tục hay thời hạn${label?" về "+label:" của nội dung học vụ nào"}? Mình sẽ đối chiếu nguồn UTH.`
    : `Which condition, procedure, or deadline do you mean${label?" about "+label:""}? I can check verified UTH sources.`;
  return locale==="vi"
    ? `Mình chưa tìm đủ nguồn UTH đã xác minh cho nội dung bạn hỏi${label?" về "+label:""}. Bạn có thể nói rõ điều kiện hoặc trường hợp cụ thể không?`
    : `I haven't found sufficient verified UTH evidence for your question${label?" about "+label:""}. Could you specify the condition or situation?`;
}

export function academicEvidenceFollowUps(
  question:string, citations:readonly {excerpt:string;section:string}[],locale:"vi"|"en",
):string[] {
  const subject=academicSubject(question);
  if(!subject||!citations.some(c=>academicSubject(c.section+" "+c.excerpt)===subject))return [];
  // Only same-domain refinements. They are optional and do not claim the
  // corresponding answer exists. Exclude already identical user prompts.
  return [...PROMPTS[subject][locale==="vi"?0:1]].filter(p=>foldAcademicQuestion(p)!==foldAcademicQuestion(question));
}

// Canonical ontology for academic wording, not independent endpoint routes.
// Operates only on normalized user questions, never on source excerpts.
export function canonicalizeAcademicConcepts(normalized: string): string {
  let text = normalized;
  // In an explicitly academic context, a quantified "tín" denotes credit
  // units, not news/messages. The same normalization applies to every credit
  // policy and assessment facet rather than separate question templates.
  if (/\b(?:dang ky|hoc ky|hoc phan|k(?:20)?2[1-9]|khoa (?:20)?2[1-9])\b/.test(text)) {
    text=text.replace(/\b(bao nhieu|may|it nhat|toi da|toi thieu|\d+) tin(?! chi| nhan| tuc)\b/g,"$1 tin chi");
    // Enrollment results and assessment action are concepts even when the
    // student omits the repeated noun "học phần" or reverses phrase order.
    text=text.replace(/\bket qua dang ky(?! hoc phan| su kien| phong tro)\b/g,"ket qua dang ky hoc phan");
  }
  const alias: ReadonlyArray<[RegExp,string]> = [
    [/\bdang ki\b/g,"dang ky"],
    [/\b(?:dang ky mon(?: hoc| moi)?|chon mon(?: hoc| moi)?|ghi danh mon(?: hoc)?|lay mon(?: hoc| moi)?)\b/g,"dang ky hoc phan"],
    [/\b(?:chuyen mon dang ky|doi mon dang ky)\b/g,"dieu chinh dang ky hoc phan"],
    [/\b(?:huy mon dang ky|bo mon da dang ky)\b/g,"huy dang ky hoc phan"],
    [/\b(?:thi ck|thi cuoi ky|thi cuoi mon(?: hoc)?|thi ket thuc mon(?: hoc)?|thi final)\b/g,"thi ket thuc hoc phan"],
    [/\bmon (dieu kien|tich luy)\b/g,"hoc phan $1"],
    [/\b(do an|khoa luan) bao ve\b/g,"bao ve $1"],
    [/\b(?:diem cuoi ky|diem thi ck|diem final)\b/g,"diem thi ket thuc hoc phan"],
    [/\b(?:hoc lai mon(?: hoc)?|hoc lai mon rot)\b/g,"hoc lai"],
    [/\b(?:hoc nang diem|hoc de nang diem|hoc cai tien diem)\b/g,"hoc cai thien diem"],
    [/\btruot mon(?: hoc)?\b/g,"rot mon"],
    [/\b(?:diem dat mon|diem qua mon|diem dau mon)\b/g,"diem hoc phan xep loai dat"],
    [/\b(?:canh bao hoc vu|canh bao ket qua hoc)\b/g,"canh bao hoc tap"],
    // Academic interruption / resumption is not a failed-course retake.
    // Normalize the action independently of duration or user cohort.
    [/\b(?:tam nghi hoc|tam dung (?:viec )?hoc|tam ngung (?:viec )?hoc|ngung hoc tam thoi|dung hoc tam thoi|xin nghi hoc tam thoi)\b/g,"nghi hoc tam thoi"],
    [/\b(?:xin )?nghi (mot|1|hai|2|may) (hoc ky|ky|nam hoc)\b/g,"nghi hoc tam thoi $1 $2"],
    [/\b(?:quay lai truong|tro lai truong|tiep tuc viec hoc|hoc tiep sau khi nghi|di hoc lai sau khi nghi)\b/g,"tro lai hoc"],
    [/\b(?:hoc lai|di hoc lai|hoc tiep)(?= (?:sau khi|sau|het) (?:bao luu|nghi hoc|nghi hoc tam thoi))\b/g,"tro lai hoc"],
    [/\b(?:xin giu ket qua hoc|giu lai ket qua hoc tap)\b/g,"bao luu ket qua hoc tap"],
    [/\b(?:dieu kien ra truong|yeu cau ra truong)\b/g,"dieu kien xet tot nghiep"],
    [/\b(?:duoc cong nhan ra truong|cong nhan ra truong)\b/g,"cong nhan tot nghiep"],
    [/\b(?:quyet dinh ra truong|quyet dinh cap bang tot nghiep)\b/g,"quyet dinh tot nghiep"],
  ];
  for (const [pattern,replacement] of alias) text=text.replace(pattern,replacement);
  if (/\bdang ky hoc phan\b/.test(text)) {
    text=text.replace(/\b(?:vao dau|vao trang nao|vao cong nao|o trang nao|o he thong nao|tren he thong nao)\b/g,"o dau")
      .replace(/\b(?:bao gio co ket qua|luc nao co ket qua)\b/g,"khi nao cong bo ket qua");
  }
  return text;
}
