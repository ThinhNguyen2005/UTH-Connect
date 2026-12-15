const ZALO_HOST = "zalo.me";
const PHONE_LIKE_TEXT = /^\+?[\d\s().-]+$/;
const SAFE_ZALO_HANDLE_PATH = /^[A-Za-z0-9][A-Za-z0-9_.-]*(?:\/[A-Za-z0-9][A-Za-z0-9_.-]*)?$/;
const MIN_PHONE_DIGITS = 8;
const MAX_PHONE_DIGITS = 15;

function normalizePhoneDigits(raw: string): string | null {
  const trimmed = raw.trim();
  if (!PHONE_LIKE_TEXT.test(trimmed) || !/\d/.test(trimmed)) return null;
  let digits = trimmed.replace(/\D/g, "");
  if (trimmed.startsWith("+") && digits.startsWith("0")) return null;
  // Chuẩn hóa số Việt Nam có số 0 thừa sau mã vùng 84 (vd: +84 0346 211 213 -> 84346211213)
  if (digits.startsWith("840") && digits.length >= 11 && digits.length <= 12) {
    digits = `84${digits.slice(3)}`;
  }
  if (digits.length < MIN_PHONE_DIGITS || digits.length > MAX_PHONE_DIGITS) {
    return null;
  }
  return digits;
}

function hasUnsafeRawPath(raw: string): boolean {
  if (/[\u0000-\u001F\u007F\\?#]/.test(raw)) return true;
  if (/(?:^|\/)\.\.?(?:\/|$)/i.test(raw)) return true;
  if (/%2e/i.test(raw) || /%2f/i.test(raw) || /%5c/i.test(raw)) return true;
  return false;
}

/**
 * Chuẩn hóa URL Zalo về dạng an toàn https://zalo.me/...
 * - Loại bỏ '+', khoảng trắng, ký tự phân cách (và số 0 thừa sau 84) cho SĐT.
 * - Từ chối scheme khác https, domain khác zalo.me, query/hash, credentials,
 *   port, path traversal ('..', '.', '%2e', '%2f', '\\') hoặc handle không hợp lệ.
 */
export function normalizeZaloUrl(raw: string | null | undefined): string | null {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim();
  if (!trimmed || !/^https:\/\//i.test(trimmed)) return null;

  const afterScheme = trimmed.slice("https://".length);
  const slashIdx = afterScheme.indexOf("/");
  if (slashIdx === -1) return null;
  const rawRest = afterScheme.slice(slashIdx);
  if (hasUnsafeRawPath(rawRest)) return null;

  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }

  if (parsed.protocol !== "https:" || parsed.hostname.toLowerCase() !== ZALO_HOST) {
    return null;
  }
  if (parsed.username || parsed.password || parsed.port || parsed.search || parsed.hash) {
    return null;
  }

  let decodedPath: string;
  try {
    decodedPath = decodeURIComponent(parsed.pathname).replace(/^\/+|\/+$/g, "");
  } catch {
    return null;
  }
  if (!decodedPath || hasUnsafeRawPath(`/${decodedPath}`)) {
    return null;
  }

  const digits = normalizePhoneDigits(decodedPath);
  if (digits) {
    return `https://${ZALO_HOST}/${digits}`;
  }

  if (!SAFE_ZALO_HANDLE_PATH.test(decodedPath)) {
    return null;
  }

  return `https://${ZALO_HOST}/${decodedPath}`;
}

/**
 * Chuẩn hóa dữ liệu nhập Zalo từ form (hỗ trợ SĐT thuần, zalo.me/... hoặc https://zalo.me/...).
 * - Trả về "" nếu bỏ trống.
 * - Trả về URL chuẩn hóa nếu hợp lệ.
 * - Trả về null nếu người dùng nhập giá trị không hợp lệ.
 */
export function buildZaloUrlFromInput(raw: string | null | undefined): string | null {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  if (!trimmed) return "";

  if (/^https:\/\//i.test(trimmed)) {
    return normalizeZaloUrl(trimmed);
  }
  if (/^http:\/\//i.test(trimmed)) {
    return null;
  }
  if (/^zalo\.me\//i.test(trimmed)) {
    return normalizeZaloUrl(`https://${trimmed}`);
  }

  const digits = normalizePhoneDigits(trimmed);
  if (digits) {
    return `https://${ZALO_HOST}/${digits}`;
  }

  return null;
}

/**
 * Xác định URL Zalo an toàn để hiển thị cho bài đăng Ghép trọ.
 * - Nếu tác giả đã tắt Zalo (contact_zalo_enabled === false): trả về null.
 * - Nếu có contact_zalo_url: chỉ dùng kết quả normalizeZaloUrl (không fallback khi URL độc hại/lỗi).
 * - Nếu contact_zalo_url bỏ trống: fallback chuẩn hóa từ contact_phone (khớp hành vi Android).
 */
export function resolveHousingZaloUrl(
  contactZaloEnabled: boolean | null | undefined,
  contactZaloUrl: string | null | undefined,
  contactPhone?: string | null | undefined
): string | null {
  if (contactZaloEnabled === false) return null;
  const rawUrl = typeof contactZaloUrl === "string" ? contactZaloUrl.trim() : "";
  if (rawUrl) {
    return normalizeZaloUrl(rawUrl);
  }
  const phoneUrl = buildZaloUrlFromInput(contactPhone);
  return phoneUrl || null;
}

/**
 * Trích xuất số điện thoại hợp lệ cho liên kết tel: (chỉ khi chuỗi là SĐT thuần).
 * Giữ tiền tố '+' cho mã quốc tế (+84...) để trình quay số di động gọi đúng.
 */
export function extractPhoneForTel(raw: string | null | undefined): string | null {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;
  const digits = normalizePhoneDigits(trimmed);
  if (!digits) return null;
  if (trimmed.startsWith("+") || (digits.startsWith("84") && digits.length >= 11)) {
    return `+${digits}`;
  }
  return digits;
}

/**
 * Xác định URL Zalo an toàn từ trường liên hệ của Chợ sách (hỗ trợ cả SĐT lẫn link zalo.me).
 */
export function resolveBookZaloUrl(contact: string | null | undefined): string | null {
  const result = buildZaloUrlFromInput(contact);
  return result || null;
}

/**
 * Lọc danh sách URL ảnh HTTPS hợp lệ (có hostname, không credentials/whitespace).
 */
export function getSafeHttpsImages(images: unknown): string[] {
  if (!Array.isArray(images)) return [];
  const safe: string[] = [];
  for (const item of images) {
    if (typeof item !== "string") continue;
    const trimmed = item.trim();
    if (!trimmed || /\s/.test(trimmed)) continue;
    try {
      const parsed = new URL(trimmed);
      if (parsed.protocol === "https:" && parsed.hostname && !parsed.username && !parsed.password) {
        safe.push(trimmed);
      }
    } catch {
      // Bỏ qua URL không hợp lệ
    }
  }
  return safe;
}
