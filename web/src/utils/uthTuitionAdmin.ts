import { isSafeKnowledgeText, isValidOfficialDaotaoUrl } from "./uthKnowledgeAdmin";

export type TuitionProgram = "STANDARD" | "ADVANCED" | "ENGLISH";
export type TuitionModuleLanguage = "NOT_APPLICABLE" | "VI" | "EN";
export type TuitionReviewStatus = "DRAFT" | "APPROVED" | "WITHDRAWN";

export interface TuitionSource {
  id: string;
  title: string;
  source_url: string;
  revision: string;
  source_date: string;
  source_sha256: string;
}

export interface TuitionRate {
  id: string;
  academic_year_start: number;
  cohort_min: number | null;
  cohort_max: number | null;
  program: TuitionProgram;
  module_language: TuitionModuleLanguage;
  level: "UNDERGRADUATE";
  amount_vnd: number;
  source_page: number;
  section: string;
}

export interface TuitionDraft {
  source: TuitionSource;
  rates: TuitionRate[];
}

export type TuitionRateRow = Omit<TuitionRate, "id"> & Omit<TuitionSource, "id"> & {
  rate_id: string;
  source_id: string;
  review_status: TuitionReviewStatus;
  imported_at: string;
  reviewed_at: string | null;
  source_rate_count: number;
};

export interface TuitionSourceGroup {
  source: TuitionSource;
  reviewStatus: TuitionReviewStatus;
  importedAt: string;
  reviewedAt: string | null;
  rates: TuitionRate[];
  expectedRateCount: number;
}

export interface TuitionMutationResult {
  source_id: string;
  review_status: TuitionReviewStatus;
  rate_count: number;
}

export const TUITION_PROGRAM_LABELS: Record<TuitionProgram, string> = {
  STANDARD: "Chuẩn / đại trà",
  ADVANCED: "Tiên tiến / chất lượng cao",
  ENGLISH: "Đào tạo hoàn toàn bằng tiếng Anh",
};
export const TUITION_LANGUAGE_LABELS: Record<TuitionModuleLanguage, string> = {
  NOT_APPLICABLE: "Không phân biệt",
  VI: "Tiếng Việt",
  EN: "Tiếng Anh",
};
export const TUITION_STATUS_LABELS: Record<TuitionReviewStatus, string> = {
  DRAFT: "Bản nháp",
  APPROVED: "Đã duyệt",
  WITHDRAWN: "Đã thu hồi",
};
export const MAX_TUITION_JSON_LENGTH = 128 * 1024;

const SOURCE_KEYS = ["id", "title", "source_url", "revision", "source_date", "source_sha256"];
const RATE_KEYS = [
  "id", "academic_year_start", "cohort_min", "cohort_max", "program",
  "module_language", "level", "amount_vnd", "source_page", "section",
];

function isExactObject(value: unknown, keys: string[]): value is Record<string, unknown> {
  if (value === null || typeof value !== "object" || Array.isArray(value)) return false;
  const actual = Object.keys(value);
  return actual.length === keys.length && keys.every((key) => Object.hasOwn(value, key));
}

function isIntegerIn(value: unknown, min: number, max: number): value is number {
  return typeof value === "number" && Number.isInteger(value) && value >= min && value <= max;
}

function isId(value: unknown): value is string {
  return typeof value === "string" && /^[a-z0-9][a-z0-9-]{0,79}$/.test(value);
}

function isSafeText(value: unknown, limit: number): value is string {
  return typeof value === "string" && value === value.trim() && isSafeKnowledgeText(value, limit);
}

function isDate(value: unknown, today: string): value is string {
  if (typeof value !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(value) || value > today) {
    return false;
  }
  const parsed = new Date(value + "T00:00:00Z");
  return Number.isFinite(parsed.valueOf()) && parsed.toISOString().slice(0, 10) === value;
}

function validateSource(value: unknown, today: string): TuitionSource {
  if (!isExactObject(value, SOURCE_KEYS)) throw new Error("Nguồn phải có đúng 6 trường theo mẫu JSON.");
  if (!isId(value.id)) throw new Error("Mã nguồn không hợp lệ (1–80 ký tự chữ thường, số hoặc dấu gạch nối).");
  if (!isSafeText(value.title, 160) || !isSafeText(value.revision, 40)) {
    throw new Error("Tiêu đề hoặc số hiệu văn bản không hợp lệ.");
  }
  if (typeof value.source_url !== "string" || value.source_url.length > 512 || value.source_url !== value.source_url.trim() || !isValidOfficialDaotaoUrl(value.source_url)) {
    throw new Error("URL phải thuộc https://daotao.ut.edu.vn/ và không chứa query/fragment.");
  }
  if (typeof value.source_sha256 !== "string" || !/^[a-f0-9]{64}$/.test(value.source_sha256)) {
    throw new Error("SHA-256 của tệp văn bản gốc phải gồm 64 ký tự hex viết thường.");
  }
  if (!isDate(value.source_date, today)) throw new Error("Ngày văn bản phải hợp lệ (YYYY-MM-DD), không ở tương lai.");
  return value as unknown as TuitionSource;
}

function validateRate(value: unknown, index: number): TuitionRate {
  const fail = (message: string): never => { throw new Error(`Dòng ${index + 1}: ${message}`); };
  if (!isExactObject(value, RATE_KEYS)) return fail("Thiếu trường hoặc có trường không thuộc mẫu.");
  if (!isId(value.id)) return fail("Mã dòng không hợp lệ.");
  if (!isIntegerIn(value.academic_year_start, 2000, 2099)) return fail("Năm bắt đầu năm học không hợp lệ.");
  const year = value.academic_year_start;
  const min = value.cohort_min;
  const max = value.cohort_max;
  if (
    (min !== null && !isIntegerIn(min, 2000, year)) ||
    (max !== null && !isIntegerIn(max, 2000, year)) ||
    (min === null && max === null) ||
    (typeof min === "number" && typeof max === "number" && min > max)
  ) return fail("Khoảng khóa tuyển sinh không hợp lệ.");
  if (
    value.level !== "UNDERGRADUATE" ||
    !(
      ((value.program === "STANDARD" || value.program === "ADVANCED") && value.module_language === "NOT_APPLICABLE") ||
      (value.program === "ENGLISH" && (value.module_language === "VI" || value.module_language === "EN"))
    )
  ) return fail("Hệ đào tạo, chương trình hoặc ngôn ngữ học phần không hợp lệ.");
  if (!isIntegerIn(value.amount_vnd, 1, 100000000)) return fail("Đơn giá phải là số nguyên từ 1 đến 100.000.000 VND/tín chỉ.");
  if (!isIntegerIn(value.source_page, 1, 10000) || !isSafeText(value.section, 64)) {
    return fail("Trang hoặc mục đối chiếu văn bản không hợp lệ.");
  }
  return value as unknown as TuitionRate;
}

function overlap(a: TuitionRate, b: TuitionRate): boolean {
  return a.academic_year_start === b.academic_year_start && a.program === b.program &&
    a.module_language === b.module_language && a.level === b.level &&
    Math.max(a.cohort_min ?? 2000, b.cohort_min ?? 2000) <=
      Math.min(a.cohort_max ?? a.academic_year_start, b.cohort_max ?? b.academic_year_start);
}

export function parseTuitionDraft(raw: string, today = new Date().toISOString().slice(0, 10)): TuitionDraft {
  if (raw.length > MAX_TUITION_JSON_LENGTH) throw new Error("JSON vượt quá 131.072 ký tự.");
  let value: unknown;
  try {
    value = JSON.parse(raw);
  } catch {
    throw new Error("Không đọc được JSON. Vui lòng kiểm tra cú pháp tệp.");
  }
  if (!isExactObject(value, ["source", "rates"])) throw new Error("JSON phải gồm source và rates.");
  const source = validateSource(value.source, today);
  if (!Array.isArray(value.rates) || value.rates.length < 1 || value.rates.length > 100) {
    throw new Error("Một nguồn cần từ 1 đến 100 dòng đơn giá.");
  }
  const rates = value.rates.map(validateRate);
  const ids = new Set<string>();
  for (const [index, rate] of rates.entries()) {
    if (ids.has(rate.id)) throw new Error(`Mã dòng bị trùng: ${rate.id}.`);
    ids.add(rate.id);
    const conflict = rates.slice(0, index).find((other) => overlap(rate, other));
    if (conflict) throw new Error(`Phạm vi khóa chồng lấn: ${conflict.id} và ${rate.id}.`);
  }
  return { source, rates };
}

export function toTuitionImportRpcArgs(draft: TuitionDraft) {
  return { p_source: draft.source, p_rates: draft.rates };
}

export function toTuitionReviewRpcArgs(sourceId: string, reviewStatus: "APPROVED" | "WITHDRAWN") {
  return { p_source_id: sourceId, p_review_status: reviewStatus };
}

export function groupTuitionRates(rows: TuitionRateRow[]): TuitionSourceGroup[] {
  const groups = new Map<string, TuitionSourceGroup>();
  const seen = new Set<string>();
  const inconsistentList = () => new Error("Danh sách nguồn không đầy đủ hoặc đã thay đổi. Hãy làm mới trước khi duyệt.");
  for (const row of rows) {
    if (!isIntegerIn(row.source_rate_count, 1, 100) || seen.has(row.rate_id)) throw inconsistentList();
    seen.add(row.rate_id);
    const group = groups.get(row.source_id) ?? {
      source: {
        id: row.source_id,
        title: row.title,
        source_url: row.source_url,
        revision: row.revision,
        source_date: row.source_date,
        source_sha256: row.source_sha256,
      },
      reviewStatus: row.review_status,
      importedAt: row.imported_at,
      reviewedAt: row.reviewed_at,
      rates: [],
      expectedRateCount: row.source_rate_count,
    };
    if (group.expectedRateCount !== row.source_rate_count || group.reviewStatus !== row.review_status ||
        group.reviewedAt !== row.reviewed_at || group.importedAt !== row.imported_at ||
        group.source.source_sha256 !== row.source_sha256 || group.source.source_url !== row.source_url ||
        group.source.revision !== row.revision || group.source.title !== row.title ||
        group.source.source_date !== row.source_date) {
      throw inconsistentList();
    }
    group.rates.push({
      id: row.rate_id,
      academic_year_start: row.academic_year_start,
      cohort_min: row.cohort_min,
      cohort_max: row.cohort_max,
      program: row.program,
      module_language: row.module_language,
      level: row.level,
      amount_vnd: row.amount_vnd,
      source_page: row.source_page,
      section: row.section,
    });
    groups.set(row.source_id, group);
  }
  const allGroups = Array.from(groups.values());
  if (allGroups.some((group) => group.rates.length !== group.expectedRateCount)) throw inconsistentList();
  return allGroups.sort((a, b) => b.importedAt.localeCompare(a.importedAt));
}

export function formatTuitionCohort(rate: Pick<TuitionRate, "cohort_min" | "cohort_max" | "academic_year_start">): string {
  if (rate.cohort_min === null) return `≤ K${rate.cohort_max}`;
  if (rate.cohort_max === null) return `K${rate.cohort_min}–K${rate.academic_year_start}`;
  if (rate.cohort_min === rate.cohort_max) return `K${rate.cohort_min}`;
  return `K${rate.cohort_min}–K${rate.cohort_max}`;
}

export function getTuitionAdminError(error: unknown, fallback: string): string {
  if (!error || typeof error !== "object" || !("message" in error) || typeof error.message !== "string") return fallback;
  const messages: Record<string, string> = {
    FORBIDDEN: "Tài khoản hiện tại không có quyền quản trị biểu học phí.",
    INVALID_TUITION_PAYLOAD: "Cấu trúc JSON không hợp lệ.",
    INVALID_TUITION_SOURCE: "Thông tin nguồn không hợp lệ hoặc chưa đủ điều kiện.",
    INVALID_TUITION_SOURCE_DATE: "Ngày ban hành văn bản không hợp lệ.",
    INVALID_TUITION_RATE: "Một hoặc nhiều dòng đơn giá không hợp lệ.",
    DUPLICATE_TUITION_RATE_ID: "Mã dòng đơn giá bị trùng.",
    TUITION_SOURCE_IMMUTABLE: "Mã nguồn đã tồn tại với nội dung khác. Hãy dùng mã nguồn và mã dòng mới cho bản chỉnh sửa.",
    OVERLAPPING_TUITION_RATES: "Các dòng đơn giá trong nguồn đang có phạm vi chồng lấn.",
    OVERLAPPING_PUBLISHED_TUITION_RATES: "Nguồn này chồng lấn phạm vi với một biểu giá đã duyệt. Hãy đối chiếu và thu hồi nguồn cũ nếu cần.",
    TUITION_SOURCE_NOT_FOUND: "Nguồn không còn tồn tại. Hãy làm mới danh sách.",
    TUITION_SOURCE_WITHDRAWN: "Nguồn đã thu hồi không thể duyệt lại; cần nhập nguồn mới.",
    INVALID_TUITION_REVIEW_STATUS: "Trạng thái duyệt không hợp lệ.",
  };
  if (Object.hasOwn(messages, error.message)) return messages[error.message];
  if ("code" in error && error.code === "23505") return "Mã nguồn, phiên bản hoặc mã dòng đang được sử dụng. Hãy kiểm tra các nguồn hiện có.";
  if ("code" in error && error.code === "23514") return "Dữ liệu không đáp ứng ràng buộc biểu học phí. Hãy kiểm tra lại từng trường.";
  return fallback;
}
