import { academicRelation } from "./academic-intent.ts";

// The 2026 UTH regulation has cohort exceptions and linked conditions. Resolve
// high-stakes questions as complete source groups, not isolated ranked excerpts.
export const REGULATION_2026_SOURCE = "https://daotao.ut.edu.vn/wp-content/uploads/2026/12/2026.09.18-Quy-che-dao-tao-trinh-do-dai-hoc-UTH.pdf";
export const REGULATION_2026_SHA256 = "102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2";
const PREFIX = "uth-reg26-";
type Scope = "K2026_PLUS" | "ALL_ACTIVE";
export interface Regulation2026Selection {
  readonly ids: readonly string[];
  readonly scope: Scope;
}

function group(scope: Scope, ...ids: string[]): Regulation2026Selection {
  return { scope, ids: ids.map((id) => PREFIX + id) };
}

/** The input is normalized Vietnamese (same normalization as documents.ts). */
export function selectRegulation2026(text: string): Regulation2026Selection | null {
  if (/\b(?:dieu 27|chuyen tiep|quy che cu|quy dinh cu|quy che moi|quy dinh moi|260918)\b/.test(text)) {
    if (/\b(?:co loi|hoc ky 2|hk 2)\b/.test(text)) return group("ALL_ACTIVE", "transition-favorable");
    if (/\b(?:ngoai le|truong hop|truoc ngay|truoc 07|tu xa|lien ket|mien tru)\b/.test(text)) {
      return group("ALL_ACTIVE", "transition-old", "transition-exceptions", "transition-joint-recognized");
    }
    if (/\b(?:ap dung|khoa nao|doi tuong|hieu luc|chuyen tiep|thay the|dieu 27)\b/.test(text)) {
      return group("ALL_ACTIVE", "transition-scope", "transition-old", "transition-favorable");
    }
  }
  // An intake subject to an explicit transition exception cannot use ordinary
  // K2026 rules just because the year appears in a question.
  if (/\b(?:tuyen sinh truoc|thong bao tuyen sinh truoc|truoc ngay 0?7 thang 0?7|truoc 0?7 0?7 2026|dao tao tu xa|lien ket dao tao)\b/.test(text)) {
    return group("ALL_ACTIVE", "transition-old", "transition-exceptions", "transition-joint-recognized");
  }
  if (academicRelation(text) === "TUITION_REGISTRATION") {
    return group("K2026_PLUS", "tuition-lock", "tuition-unlock");
  }
  if (/\b(?:nam nhat|nam thu nhat|nam hoc dau tien|tan sinh vien)\b/.test(text) && /\b(?:dang ky|xep lop)\b/.test(text)) {
    return group("K2026_PLUS", "first-year", "adjust-assigned");
  }
  if (/\btin chi\b/.test(text) && /\b(?:toi da|toi thieu|nhieu nhat|it nhat|gioi han|bao nhieu|may tin chi)\b/.test(text)
    && !/\b(?:tiet|gio tu hoc|gia|muc thu|bao nhieu tien|tot nghiep|toan khoa|chuong trinh dao tao)\b/.test(text)
    && /\b(?:dang ky|toi da|toi thieu|nhieu nhat|it nhat|gioi han)\b/.test(text)) {
    if (/\b(?:hoc ky phu|ky phu|hoc ky he|ky he)\b/.test(text)) return group("K2026_PLUS", "summer-credit");
    if (/\b(?:canh bao hoc tap|canh bao hoc vu)\b/.test(text)) {
      if (/\b(?:muc 1|lan 1|lan thu nhat)\b/.test(text)) {
        return group("K2026_PLUS", "max-credits", "max-credit-good", "max-credit-warning");
      }
      return group("K2026_PLUS", "max-credit-warning", "mhk");
    }
    if (/\b(?:toi thieu|it nhat)\b/.test(text)) return group("K2026_PLUS", "min-credits", "min-exceptions", "mhk");
    if (/\b(?:kha|gioi|xuat sac)\b/.test(text)) return group("K2026_PLUS", "max-credit-good", "max-credits", "mhk");
    if (/\b(?:toi da|nhieu nhat|gioi han)\b/.test(text)) return group("K2026_PLUS", "max-credits", "max-credit-good", "max-credit-warning");
  }
  if (/\bmhk\b/.test(text)) return group("K2026_PLUS", "mhk");
  if (/\b(?:dang ky hoc phan|dang ky hoc tap|dang ky mon)\b/.test(text)) {
    if (/\b(?:o dau|cong nao|trang nao|truc tuyen|online)\b/.test(text)) return group("K2026_PLUS", "registration");
    if (/\b(?:may dot|bao nhieu dot|dieu chinh|bo sung|huy dang ky)\b/.test(text)) return group("K2026_PLUS", "registration-rounds");
    if (/\bket qua\b/.test(text) && /\b(?:khi nao|bao lau|cong bo)\b/.test(text)) return group("K2026_PLUS", "registration-result");
    if (/\b(?:dieu kien|tien quyet|hoc truoc|song hanh|ngoai ngu|tieng anh)\b/.test(text)) return group("K2026_PLUS", "registration-eligibility");
  }
  if (/\b(?:tien quyet|hoc truoc|song hanh)\b/.test(text)) {
    return group("K2026_PLUS", "required-prior", "prior-course", "parallel-course");
  }
  const leave=/\b(?:bao luu|nghi hoc tam thoi)\b/.test(text);
  if(leave){
    const count=/\btinh vao thoi gian (?:dao tao|hoc tap)\b/.test(text);
    const aspectText=text.replace(/\bthoi gian (?:dao tao|hoc tap) toi da\b/g,"thoi gian dao tao");
    const other=/\b(?:toi da|bao lau|may hoc ky|giua hai lan|giua cac lan|dieu kien|it nhat|phai hoc)\b/.test(aspectText);
    if(count&&!other)return group("K2026_PLUS","leave-count");
    if(other||/\b(?:ly do ca nhan|ca nhan)\b/.test(text))return group("K2026_PLUS","leave-personal-condition","leave-personal-duration","leave-count");
    // Do not route interruption/resumption phrasing into the unrelated
    // failed-course retake rule when no reviewed leave aspect was resolved.
    return null;
  }
  if (/\b(?:hoc cai thien|cai thien diem)\b/.test(text)) return group("K2026_PLUS", "improve");
  if (/\b(?:hoc lai|rot mon)\b/.test(text)) return group("K2026_PLUS", "retake", "grade-fail");
  if (/\b(?:hoc phan dieu kien|diem p)\b/.test(text) && /\b(?:diem|dat)\b/.test(text)) return group("K2026_PLUS", "grade-pass-condition", "grade-fail");
  if (/\b(?:diem f|diem khong dat|diem rot|khong dat hoc phan)\b/.test(text)) return group("K2026_PLUS", "grade-fail");
  if (/\b(?:canh bao hoc tap|canh bao hoc vu)\b/.test(text)) {
    if (/\b(?:buoc thoi hoc|duoi hoc)\b/.test(text)) return group("K2026_PLUS", "dismissal", "warning-reset");
    if (/\b(?:xoa|lien tiep|may lan|muc nao)\b/.test(text)) return group("K2026_PLUS", "warning-reset");
    return group("K2026_PLUS", "warning-criteria-ab", "warning-gpa-cum", "warning-unregistered");
  }
  if (/\bthoi gian dao tao toi da\b/.test(text)) return group("K2026_PLUS", "duration-max");
  if (/\b(?:xet tot nghiep|cong nhan tot nghiep|quyet dinh tot nghiep)\b/.test(text)) {
    if (/\b(?:khi nao|bao lau|bao nhieu ngay|may ngay)\b/.test(text)) return group("K2026_PLUS", "graduation-decision");
    if (/\b(?:dieu kien|yeu cau|can gi)\b/.test(text)) return group("K2026_PLUS", "graduation-eligibility-ab", "graduation-eligibility-cd");
  }
  return null;
}

/** Avoid silently treating two different policy requests as one exact answer. */
export function hasConflictingRegulation2026Questions(text: string): boolean {
  if (/\btin chi\b/.test(text) && /\b(?:toi da|nhieu nhat)\b/.test(text)
    && /\b(?:toi thieu|it nhat)\b/.test(text)) return true;
  const plans = text.split(/\s+(?:va|roi|dong thoi)\s+/)
    .map(selectRegulation2026).filter((plan): plan is Regulation2026Selection => plan !== null);
  const leaveFamily=plans.length>0&&plans.every(plan=>plan.ids.every(id=>id.startsWith("uth-reg26-leave-")));
  const leaveCountContinuation=/\b(?:bao luu|nghi hoc tam thoi)\b/.test(text)&&/\btinh vao thoi gian (?:dao tao|hoc tap)\b/.test(text)&&
    plans.every(plan=>plan.ids.every(id=>id.startsWith("uth-reg26-leave-")||id==="uth-reg26-duration-max"));
  if(leaveFamily||leaveCountContinuation)return false;
  return new Set(plans.map((plan) => plan.ids.join(","))).size > 1;
}

export function isRegulation2026Citation(citation: { id: string; url: string }): boolean {
  return citation.id.startsWith(PREFIX) && citation.url === REGULATION_2026_SOURCE;
}

// The Android wire contract allows at most 360 characters for aiSummary;
// citations retain the complete reviewed excerpts. These short summaries
// describe the corresponding source groups; no model invents extra rules.
const POLICY_SUMMARIES: Record<string, string> = {
  "grade-pass-condition": "Học phần điều kiện đạt P từ 5,00; dưới 5,00 ghi F. Học phần tích lũy dưới 4,00 là F, quy đổi 0.",
  "max-credit-warning": "Cảnh báo học tập từ mức 2 trở lên: tối đa Mhk (tín chỉ trung bình một kỳ chính theo kế hoạch chuẩn, làm tròn số nguyên) và phải ưu tiên học phần chưa đạt. Sinh viên năm đầu học theo kế hoạch chuẩn.",
  "max-credits": "Học kỳ chính: tối đa 3/2 Mhk làm tròn xuống; học lực tích lũy khá trở lên có thể vượt nhưng không quá 30 tín chỉ; cảnh báo từ mức 2 tối đa Mhk; năm đầu theo kế hoạch chuẩn.",
  "min-credits": "Tối thiểu học kỳ chính: 2/3 Mhk làm tròn lên. Có ngoại lệ cho kỳ cuối, số tín chỉ còn thiếu ít hơn mức tối thiểu và trường hợp khác được Phòng Đào tạo chấp thuận. Xem trích dẫn đầy đủ.",
  "max-credit-good": "Nếu điểm trung bình chung tích lũy xếp loại khá trở lên, được đăng ký vượt mức thông thường 3/2 Mhk (làm tròn xuống), nhưng không quá 30 tín chỉ một học kỳ.",
  "transition-scope": "Quy chế mới áp dụng từ khóa tuyển sinh 2026, trừ diện chuyển tiếp. Các khóa đang học thuộc diện Điều 27 tiếp tục theo QĐ 750/QĐ-ĐHGTVT và 382; từ HK2 2026–2027 có thể được xem xét áp dụng quy định mới có lợi hơn, không tự động.",
  "transition-old": "Các đối tượng chuyển tiếp theo Điều 27 tiếp tục theo QĐ 750 và 382, gồm khóa có thông báo tuyển sinh trước 07 tháng 7 năm 2026 và chưa nhập học hoặc chưa tổ chức đào tạo. Xem các trường hợp đầy đủ ở trích dẫn.",
  "first-year": "Các học phần năm đầu do Phòng Đào tạo phối hợp xếp lớp, sinh viên không phải đăng ký; có thể điều chỉnh lớp trong đợt điều chỉnh nếu có lý do chính đáng.",
  "tuition-lock": "Nếu chưa hoàn thành nghĩa vụ học phí, chức năng đăng ký học tập kỳ kế tiếp bị tạm khóa. Sau khi hoàn thành nghĩa vụ, Phòng Kế hoạch – Tài vụ và Phòng Đào tạo mở lại trong 01 ngày làm việc.",
  "retake": "Học phần không đạt phải học lại ở các kỳ tiếp theo. Điểm học lại thay thế điểm không đạt khi tính điểm trung bình chung tích lũy. Điểm F dưới 4,00 với học phần tích lũy; học phần điều kiện dưới 5,00.",
  "required-prior": "Tiên quyết: phải học và đạt trước. Học trước: phải học trước (đạt hoặc chưa đạt). Song hành: được đăng ký học đồng thời trong cùng học kỳ.",
  "warning-criteria-ab": "Cảnh báo học tập nếu tín chỉ không đạt vượt 50% kỳ hoặc nợ trên 24 tín chỉ; GPA kỳ dưới 0,80 kỳ đầu hoặc dưới 1,00 kỳ sau; GPA tích lũy dưới 1,20/1,40/1,60/1,80 theo trình độ năm; hoặc không đăng ký học không có lý do/hết nghỉ không trở lại.",
  "dismissal": "Bị buộc thôi học nếu đã cảnh báo mức 3 và tiếp tục bị cảnh báo ở kỳ chính kế tiếp. Chuỗi cảnh báo liên tiếp được xóa khi một kỳ chính không thuộc diện cảnh báo.",
  "graduation-eligibility-ab": "Cần tích lũy đủ tín chỉ, học lực tích lũy từ trung bình trở lên, không đang bị đình chỉ; hoàn thành học phần điều kiện, chuẩn đầu ra và các yêu cầu của CTĐT; hoàn thành nghĩa vụ học phí và nghĩa vụ khác.",
};

const SUMMARY_GROUPS: Readonly<Record<string, readonly string[]>> = {
  "max-credit-warning": ["max-credit-warning", "mhk"],
  "max-credits": ["max-credits", "max-credit-good", "max-credit-warning"],
  "min-credits": ["min-credits", "min-exceptions", "mhk"],
  "max-credit-good": ["max-credit-good", "max-credits", "mhk"],
  "transition-scope": ["transition-scope", "transition-old", "transition-favorable"],
  "transition-old": ["transition-old", "transition-exceptions", "transition-joint-recognized"],
  "first-year": ["first-year", "adjust-assigned"],
  "tuition-lock": ["tuition-lock", "tuition-unlock"],
  "retake": ["retake", "grade-fail"],
  "required-prior": ["required-prior", "prior-course", "parallel-course"],
  "warning-criteria-ab": ["warning-criteria-ab", "warning-gpa-cum", "warning-unregistered"],
  "dismissal": ["dismissal", "warning-reset"],
  "leave-personal-condition": ["leave-personal-condition", "leave-personal-duration", "leave-count"],
  "graduation-eligibility-ab": ["graduation-eligibility-ab", "graduation-eligibility-cd"],
  "grade-pass-condition": ["grade-pass-condition", "grade-fail"],
};
// Reviewed evidence units are complete policy clauses, not an intent trie.
// Retrieval can discover one of these units from either spelling or wording;
// the claim gate below only accepts an independently relevant complete unit.
const SINGLE_POLICY_UNITS = [
  "mhk", "duration-max", "registration", "registration-rounds",
  "registration-result", "registration-eligibility", "summer-credit",
  "grade-fail", "improve", "warning-reset", "graduation-decision",
] as const;
const DISCOVERY_STOP = new Set([
  "sinh","vien","hoc","khoa","nam","quy","che","dinh","dieu","khoan",
  "cho","em","minh","toi","hoi","vay","nhe","nha","bao","nhieu",
  "nao","gi","sao","la","co","duoc","khong","thi","o","dau","khi",
  "trong","cua","va","the","a","can","biet","thu","theo","mot",
]);
function evidenceTerms(text:string): Set<string> {
  const norm=text.normalize("NFD").replace(/[\u0300-\u036f]/g,"").replace(/đ/gi,"d").toLowerCase().replace(/[^a-z0-9]+/g," ");
  return new Set(norm.split(/\s+/).filter(t=>t.length>=2 && !DISCOVERY_STOP.has(t) && !/^k[0-9]{2,4}$|^20[0-9]{2}$/.test(t)));
}
export function selectReviewedRegulation2026Group(
  query:string, candidates:readonly {id:string;excerpt:string;rankScore?:number}[],
): Regulation2026Selection|null {
  // No broad discovery of unreviewed comparisons, numeric hypotheticals or
  // negative exceptional claims. The typed direct policy path handles these
  // only where its specific evidence group has been independently reviewed.
  if (/\b(?:neu|ngoai le|truoc|sau|hon|kem|khac|mien|giam|so sanh|vi pham)\b/.test(query)) return null;
  const terms=evidenceTerms(query);
  if (terms.size<3) return null;
  const units=[...Object.values(SUMMARY_GROUPS), ...SINGLE_POLICY_UNITS.map(id=>[id])];
  const byId=new Map(candidates.map(row=>[row.id,row]));
  const eligible=units.flatMap(ids=>{
    if (ids.some(id=>id.startsWith("transition"))) return [];
    const matched=ids.map(id=>byId.get(PREFIX+id)).filter(row=>row!==undefined);
    if (!matched.length) return [];

    // All meaningful query terms must be attested in the reviewed excerpts.
    // Retrieval keywords and score are deliberately not evidence.
    if (!matched.some(row=>{const actual=evidenceTerms(row.excerpt);return [...terms].every(term=>actual.has(term));})) return [];
    return [ids];
  });
  // Ambiguous or competing policy units cannot be answered by rank alone.
  return eligible.length===1 ? group("K2026_PLUS",...eligible[0]) : null;
}

function summarizeCompleteGroup(citations: readonly { id: string }[]): string | undefined {
  const key = citations[0].id.slice(PREFIX.length);
  const group = SUMMARY_GROUPS[key];
  if (!group || group.length !== citations.length || group.some((id, i) => citations[i].id !== PREFIX + id)) return undefined;
  return POLICY_SUMMARIES[key];
}

export function summarizeRegulation2026(
  citations: readonly { id: string; url: string; section: string; excerpt: string }[],
  locale: "vi" | "en",
): string {
  const first = citations[0];
  if (!first || !citations.every(isRegulation2026Citation)) return "";
  const prefix = first.section.includes("K2026+")
    ? (locale === "vi" ? "K2026+ (trừ diện chuyển tiếp Điều 27): " : "K2026+ (subject to Article 27): ")
    : "";
  // Preserve exact single-clause content. Multi-clause summaries are bounded
  // and the full approved source group remains attached to the response.
  const summary = citations.length === 1
    ? first.excerpt
    : summarizeCompleteGroup(citations);
  if (summary && (prefix + summary).length <= 360) return prefix + summary;
  return locale === "vi" ? "Mình đã tìm được các điều khoản liên quan. Bạn xem đầy đủ các trích dẫn bên dưới."
    : "I found the relevant clauses; see the complete verified citations below.";
}


// Fingerprints bind the reviewed text to this versioned policy selector and
// summaries. A later admin edit under the same document SHA cannot silently
// change the evidence on which these deterministic conclusions depend.
const EXCERPT_FINGERPRINTS: Readonly<Record<string, string>> = {
  "uth-reg26-transition-scope": "d3890a28d3c74e92575cb69dd0387f562d49a793120eb89aa820ac40c9b7befd",
  "uth-reg26-transition-old": "526025d477f65703ec48bcf0629c5ceb7d7c963f2d1eb94d05810dcaeeb7bf84",
  "uth-reg26-transition-exceptions": "75a1d68d215f50e1826cea6e1ca978502d20845cdf3560e3238cb2e35c48c87f",
  "uth-reg26-transition-joint": "c9f6c843fc4e0f53106a047280fa5f5beaf93f286b63f60e4bbefec5b7f1818f",
  "uth-reg26-transition-recognized": "ab5f99f6709f8764ab6e732e88f08fb3037d2bfe0aa8c8e2ab2c865024629f9e",
  "uth-reg26-transition-favorable": "6252fc439c3ec3bbfbbe20d74c0ee2da1a64d3fe2181d7dcce469d9b591c0c24",
  "uth-reg26-mhk": "eba614bba11953ce9ae35fa262072b08e8004bf02d5d56a98adeadcc46084052",
  "uth-reg26-required-prior": "f0589b14995e2f6fde508688fde341b4e9b8ed11ebdeee0dafe2616451481e8c",
  "uth-reg26-prior-course": "c5cdfb486c7d5d1da02ff3a02731f254b1dfc804d65965c35f49cfdd24066b58",
  "uth-reg26-parallel-course": "ee59f3ad615d40c287821a95be9dc69c226cf4361d741f74a47974185ec753d5",
  "uth-reg26-duration-max": "32fb03a4b4fc68175d4fcfbd574e64aacffa9caa96379c888d7e6af7021856c9",
  "uth-reg26-registration": "7b6af1032bbf20e524bd1df5e95b5d7713e33d575d03874bbe2d53a67478e4cf",
  "uth-reg26-registration-rounds": "7c837e3345d41aa2b49f8c58c9bf27473280ef011db8d02a66ae9bc9dc5e468c",
  "uth-reg26-registration-result": "a08eb7773e5e430519c2f494e56070d6aea32d319b3700d0f5b0109de036cc2f",
  "uth-reg26-registration-eligibility": "31493670e164af249cf40c0bee933f3611f9e00a93a0a7fbfa737bbadf004581",
  "uth-reg26-max-credits": "275e1c9e4aa7a5f730856826ca9f568059c816840a40889733d03e5ddf21b367",
  "uth-reg26-max-credit-good": "4bb4cf971cb5cf135c5204923b619d2560ff306b3a101b4ad9e8946fb75dba95",
  "uth-reg26-max-credit-warning": "b37ae3cda14369769f0ccf1aa06545213c64f647c0d96a713bc2e0820e6b3967",
  "uth-reg26-summer-credit": "b886577f0c68cf0357fcc617ae61fb2b4c87a70befda918b78ed0282dcd13c4c",
  "uth-reg26-tuition-lock": "b6fb00d0340649771624e8c1a1900653c615ce0b810b746af5bbef7d49b7ad5f",
  "uth-reg26-tuition-unlock": "c9339f9bef2bb2f9a208f488471a2b0edc68240d71a6d7ab3d9be65c98d0753a",
  "uth-reg26-grade-pass-condition": "04f8a87e643a276f65acacce23c8dcc9ca450668d40afdced8121ef188fbebd0",
  "uth-reg26-grade-fail": "da0468f6c3ba34f056d6636860c91549301a876952a8c39a67b4da9675c45b52",
  "uth-reg26-retake": "d543a99309ca2dfa1693fdc3fdff1d463de451da94526e195e9d341aab6021dd",
  "uth-reg26-improve": "e19e680ca458e557deae05ba5742acb2cf5e42cbee8079f0323023ceffc1995c",
  "uth-reg26-warning-credits": "0ed700e9dbe75faf224970d073899ad0635d1f6d73021108b07e72afdb1bd1cc",
  "uth-reg26-warning-gpa-term": "4a6cbbb4af3f241315c2cf68fbd1e85794a56e0fbf0cb7ba2707aba3aa861fa5",
  "uth-reg26-warning-gpa-cum": "3dff13c5d86ebea34b08a2a212ce86ab304481463a2399190b77af3245e6d371",
  "uth-reg26-dismissal": "f208c06ff3ac3f3a0a88484923d5658171974acfa3a42af15c1c8e448baad138",
  "uth-reg26-warning-reset": "39c4f41808555b7d355d6d28121e37573c9e7a61d4bcf0698cc98a78e0ef6379",
  "uth-reg26-graduation-decision": "1fdc026a0908f07c3b1a21a2b8921227412a2d52fe2b21e0155c1797df7f1778",
  "uth-reg26-leave-personal-condition": "ad329372cc6dad4141e8394ae36e881055f34462cf33d3e1c31e79536aaa1b2a",
  "uth-reg26-leave-personal-duration": "d6742a854580c2e45a4520e3ce6f4d0c1a2c5cf18fd215cababb18597e48f9f0",
  "uth-reg26-leave-count": "89b40719de69ec70a7fc5ce673abbe35daed4a30e7974a98c32ca486eb12d254",
  "uth-reg26-first-year": "4cfe4fb2bb761b79184a21646f15fb631dfafd06c58cc19435d1effdafeab926",
  "uth-reg26-adjust-assigned": "b094f5a4e8206c9893f38f6d5279bb18ce1eabab1913b6293e2d0a30255bffcf",
  "uth-reg26-min-credits": "810238fd911880d280454d4255f0e3ac011ab928ab0988d9f6a7eaccd5ad0bda",
  "uth-reg26-min-exceptions": "6c5a74fabb12708d1f6b81642d806c8269ab825df2ae337f9b61d1d6fadecb1a",
  "uth-reg26-warning-criteria-ab": "8698d5694218f99d675847c7f5265bdd306137965d73907fb6b54d6d3e32f053",
  "uth-reg26-warning-unregistered": "155cc6c2be00875d5139d0766b76b845e1b7bb40fbf04888927a9676f17c1062",
  "uth-reg26-graduation-eligibility-ab": "6ca880334e88660bdc4acaf4d81e7432b61ccf5c5e30845536d633ae6519d45d",
  "uth-reg26-graduation-eligibility-cd": "41fa48f953a4728bb2c9c851c245efaaa3825e2feb81ecb7bee4b6d8a30d0a49",
  "uth-reg26-transition-joint-recognized": "479c3f7191047633211ab27c940bfb54f9f16777cefe3e228d48855d80fc5a5f",
};
export async function matchesRegulation2026Excerpt(row: { id: string; excerpt: string }): Promise<boolean> {
  const expected = EXCERPT_FINGERPRINTS[row.id];
  if (!expected) return false;
  const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(row.excerpt));
  return [...new Uint8Array(hash)].map((byte) => byte.toString(16).padStart(2, "0")).join("") === expected;
}
