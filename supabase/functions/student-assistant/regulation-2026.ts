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
  if (/\b(?:hoc phi|dong tien)\b/.test(text) && /\b(?:dang ky|mo khoa|khoa dang ky)\b/.test(text)) {
    return group("K2026_PLUS", "tuition-lock", "tuition-unlock");
  }
  if (/\b(?:nam nhat|nam thu nhat|nam hoc dau tien|tan sinh vien)\b/.test(text) && /\b(?:dang ky|xep lop)\b/.test(text)) {
    return group("K2026_PLUS", "first-year", "adjust-assigned");
  }
  if (/\btin chi\b/.test(text) && /\b(?:toi da|toi thieu|nhieu nhat|it nhat|gioi han|bao nhieu|may tin chi)\b/.test(text)
    && !/\b(?:tiet|gio tu hoc|gia|muc thu|bao nhieu tien|tot nghiep|toan khoa|chuong trinh dao tao)\b/.test(text)) {
    if (/\b(?:hoc ky phu|ky phu|hoc ky he|ky he)\b/.test(text)) return group("K2026_PLUS", "summer-credit");
    if (/\b(?:canh bao hoc tap|canh bao hoc vu)\b/.test(text)) return group("K2026_PLUS", "max-credit-warning", "mhk");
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
  if (/\b(?:hoc cai thien|cai thien diem)\b/.test(text)) return group("K2026_PLUS", "improve");
  if (/\b(?:hoc lai|rot mon)\b/.test(text)) return group("K2026_PLUS", "retake", "grade-fail");
  if (/\b(?:diem f|diem khong dat|diem rot|khong dat hoc phan)\b/.test(text)) return group("K2026_PLUS", "grade-fail");
  if (/\b(?:hoc phan dieu kien|diem p)\b/.test(text) && /\b(?:diem|dat)\b/.test(text)) return group("K2026_PLUS", "grade-pass-condition", "grade-fail");
  if (/\b(?:canh bao hoc tap|canh bao hoc vu)\b/.test(text)) {
    if (/\b(?:buoc thoi hoc|duoi hoc)\b/.test(text)) return group("K2026_PLUS", "dismissal", "warning-reset");
    if (/\b(?:xoa|lien tiep|may lan|muc nao)\b/.test(text)) return group("K2026_PLUS", "warning-reset");
    return group("K2026_PLUS", "warning-criteria-ab", "warning-gpa-cum", "warning-unregistered");
  }
  if (/\b(?:bao luu|nghi hoc tam thoi)\b/.test(text) && /\b(?:ly do ca nhan|ca nhan|toi da|bao lau|may hoc ky)\b/.test(text)) {
    return group("K2026_PLUS", "leave-personal-condition", "leave-personal-duration", "leave-count");
  }
  if (/\bthoi gian dao tao toi da\b/.test(text)) return group("K2026_PLUS", "duration-max");
  if (/\b(?:xet tot nghiep|cong nhan tot nghiep|quyet dinh tot nghiep)\b/.test(text)) {
    if (/\b(?:khi nao|bao lau|bao nhieu ngay|may ngay)\b/.test(text)) return group("K2026_PLUS", "graduation-decision");
    if (/\b(?:dieu kien|yeu cau|can gi)\b/.test(text)) return group("K2026_PLUS", "graduation-eligibility-ab", "graduation-eligibility-cd");
  }
  return null;
}

export function isRegulation2026Citation(citation: { id: string; url: string }): boolean {
  return citation.id.startsWith(PREFIX) && citation.url === REGULATION_2026_SOURCE;
}

// The Android wire contract allows at most 360 characters for aiSummary;
// citations retain the complete reviewed excerpts. These short summaries
// describe the corresponding source groups; no model invents extra rules.
const POLICY_SUMMARIES: Record<string, string> = {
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
  "leave-personal-condition": "Bảo lưu vì lý do cá nhân: đã học tối thiểu 01 kỳ và không đang bị xem xét thôi học/kỷ luật; mỗi lần tối đa 02 học kỳ chính liên tiếp; nghỉ tính vào thời gian đào tạo tối đa.",
  "graduation-eligibility-ab": "Cần tích lũy đủ tín chỉ, học lực tích lũy từ trung bình trở lên, không đang bị đình chỉ; hoàn thành học phần điều kiện, chuẩn đầu ra và các yêu cầu của CTĐT; hoàn thành nghĩa vụ học phí và nghĩa vụ khác.",
};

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
    : POLICY_SUMMARIES[first.id.slice(PREFIX.length)];
  if (summary && (prefix + summary).length <= 360) return prefix + summary;
  return locale === "vi" ? "Mình đã tìm được các điều khoản liên quan. Bạn xem đầy đủ các trích dẫn bên dưới."
    : "I found the relevant clauses; see the complete verified citations below.";
}
