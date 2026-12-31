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
  const text = foldAcademicQuestion(question);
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

// Clarifications are suggestions, never an inferred relation. Only use a
// topic-specific pair if the user's wording independently identifies one domain.
export function academicClarificationPrompts(question: string, locale: "vi"|"en"): string[] {
  const q=foldAcademicQuestion(question);
  const options: ReadonlyArray<[RegExp,readonly string[],readonly string[]]> = [
    [/\b(?:tot nghiep|bang cap|degree|graduation)\b/,["Điều kiện xét tốt nghiệp là gì?","Khi nào có quyết định công nhận tốt nghiệp?"],["What are the graduation eligibility requirements?","When is the graduation decision issued?"]],
    [/\b(?:diem thi|diem hoc|bang diem|diem tich luy|thi lai|diem so|grade|transcript|exam)\b/,["Cách tính điểm học phần như thế nào?","Điểm học phần bao nhiêu thì được xếp loại đạt?"],["How are course grades calculated?","What grade is required to pass a course?"]],
    [/\b(?:bao luu|nghi hoc|leave|suspension of study)\b/,["Điều kiện bảo lưu kết quả học tập là gì?","Thời gian bảo lưu kết quả học tập bao lâu?"],["What are the conditions for academic leave?","How long can academic leave last?"]],
    [/\b(?:hoc phi|tien hoc|tuition|nop hp|dong hp|no hp)\b/,["Học phí một tín chỉ là bao nhiêu?","Chưa đóng học phí có đăng ký học phần được không?"],["How much is tuition per credit?","Does unpaid tuition affect course registration?"]],
    [/\b(?:dang k[yi]|dkhp|chon mon|mon moi|hoc phan|course registration)\b/,["Đăng ký học phần ở đâu?","Điều kiện đăng ký học phần là gì?"],["Where can courses be registered?","What are the course registration requirements?"]],
  ];
  const matched=options.filter(([pattern])=>pattern.test(q));
  return matched.length===1 ? [...matched[0][locale==="vi"?1:2]] : [];
}

// Canonical ontology for academic wording, not independent endpoint routes.
// Operates only on normalized user questions, never on source excerpts.
export function canonicalizeAcademicConcepts(normalized: string): string {
  let text = normalized;
  const alias: ReadonlyArray<[RegExp,string]> = [
    [/\bdang ki\b/g,"dang ky"],
    [/\b(?:dang ky mon(?: hoc| moi)?|chon mon(?: hoc| moi)?|ghi danh mon(?: hoc)?|lay mon(?: hoc| moi)?)\b/g,"dang ky hoc phan"],
    [/\b(?:chuyen mon dang ky|doi mon dang ky)\b/g,"dieu chinh dang ky hoc phan"],
    [/\b(?:huy mon dang ky|bo mon da dang ky)\b/g,"huy dang ky hoc phan"],
    [/\b(?:thi ck|thi cuoi ky|thi ket thuc mon(?: hoc)?|thi final)\b/g,"thi ket thuc hoc phan"],
    [/\b(?:diem cuoi ky|diem thi ck|diem final)\b/g,"diem thi ket thuc hoc phan"],
    [/\b(?:hoc lai mon(?: hoc)?|hoc lai mon rot)\b/g,"hoc lai"],
    [/\b(?:hoc nang diem|hoc de nang diem|hoc cai tien diem)\b/g,"hoc cai thien diem"],
    [/\btruot mon(?: hoc)?\b/g,"rot mon"],
    [/\b(?:diem dat mon|diem qua mon|diem dau mon)\b/g,"diem hoc phan xep loai dat"],
    [/\b(?:canh bao hoc vu|canh bao ket qua hoc)\b/g,"canh bao hoc tap"],
    [/\b(?:xin tam dung hoc|tam dung viec hoc|xin tam ngung hoc)\b/g,"nghi hoc tam thoi"],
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
