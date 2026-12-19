import {
  LOST_FOUND_CATEGORIES,
  LOST_FOUND_KINDS,
  type LostFoundCategory,
  type LostFoundKind,
} from "@/types/lostFound";

export const LOST_FOUND_MAX_IMAGE_BYTES = 5 * 1024 * 1024;
export const LOST_FOUND_IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"] as const;

export type LostFoundDraft = {
  title: string;
  description: string;
  kind: LostFoundKind;
  category: LostFoundCategory;
  location: string;
  date: string;
  contact_name: string;
  contact_phone: string;
};

export function validateLostFoundDraft(value: LostFoundDraft): string | null {
  if (!value.title.trim() || value.title.trim().length > 200) return "Tiêu đề phải có từ 1 đến 200 ký tự.";
  if (value.description.length > 4000) return "Mô tả không được vượt quá 4.000 ký tự.";
  if (!LOST_FOUND_KINDS.includes(value.kind) || !LOST_FOUND_CATEGORIES.includes(value.category)) return "Loại tin không hợp lệ.";
  if (!value.location.trim() || value.location.trim().length > 250) return "Địa điểm phải có từ 1 đến 250 ký tự.";
  if (!isValidDate(value.date)) return "Ngày xảy ra không hợp lệ.";
  if (value.contact_phone.trim().length < 9 || value.contact_phone.trim().length > 20) return "Số điện thoại cần từ 9 đến 20 ký tự.";
  return null;
}

export function isLostFoundImage(file: Pick<File, "type" | "size">): boolean {
  return LOST_FOUND_IMAGE_TYPES.includes(file.type as (typeof LOST_FOUND_IMAGE_TYPES)[number])
    && file.size > 0 && file.size <= LOST_FOUND_MAX_IMAGE_BYTES;
}

export function sanitizeLostFoundSearch(value: string): string {
  return value.replace(/[(),]/g, " ").replace(/[\u0000-\u001f\u007f]/g, " ").trim().slice(0, 100);
}

export function lostFoundStoragePath(imageUrl: string | null | undefined, projectUrl: string): string | null {
  if (!imageUrl) return null;
  try {
    const base = new URL(projectUrl);
    const candidate = new URL(imageUrl);
    if (base.protocol !== "https:" || candidate.protocol !== "https:" || candidate.origin !== base.origin) return null;
    const rawPath = /^https:\/\/[^/?#]+([^?#]*)/i.exec(imageUrl)?.[1];
    if (!rawPath || rawPath !== candidate.pathname || candidate.search || candidate.hash) return null;
    const prefix = "/storage/v1/object/public/lost-found/";
    if (!candidate.pathname.startsWith(prefix)) return null;
    const path = candidate.pathname.slice(prefix.length);
    if (!/^items\/[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\/[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\.(?:jpg|jpeg|png|webp)$/i.test(path)) return null;
    return path;
  } catch {
    return null;
  }
}

export function isValidLostFoundImageUrl(imageUrl: string | null | undefined, projectUrl: string): boolean {
  return lostFoundStoragePath(imageUrl, projectUrl) !== null;
}

function isValidDate(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const date = new Date(`${value}T00:00:00.000Z`);
  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value;
}
