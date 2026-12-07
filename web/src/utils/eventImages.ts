import { supabaseBrowserClient } from "./supabase-client";

export const EVENT_IMAGE_BUCKET = "media_uploads";
export const EVENT_IMAGE_MAX_BYTES = 150 * 1024;

const MAX_SOURCE_BYTES = 10 * 1024 * 1024;
const MAX_EDGE = 1600;
const QUALITIES = [0.85, 0.7, 0.6, 0.5, 0.4, 0.3];
const ALLOWED_TYPES = ["image/jpeg", "image/png", "image/webp"];

export function buildEventBannerPath(userId: string, imageId: string): string {
  return `${userId}/${imageId}.webp`;
}

export function isEventImagePublishable(url: string | null | undefined): boolean {
  if (typeof url !== "string") return false;
  return /^https:\/\/\S+$/.test(url.trim());
}

/**
 * Nén ảnh về WebP ≤150KB (bucket media_uploads chỉ nhận WebP giới hạn này).
 */
export async function prepareEventBanner(file: File): Promise<Blob> {
  if (!ALLOWED_TYPES.includes(file.type)) {
    throw new Error("Chỉ hỗ trợ định dạng ảnh JPEG, PNG hoặc WebP.");
  }
  if (file.size > MAX_SOURCE_BYTES) {
    throw new Error("Ảnh gốc không được vượt quá 10MB.");
  }

  const bitmap = await createImageBitmap(file);
  try {
    const scale = Math.min(1, MAX_EDGE / Math.max(bitmap.width, bitmap.height));
    let width = Math.max(1, Math.round(bitmap.width * scale));
    let height = Math.max(1, Math.round(bitmap.height * scale));

    const canvas = document.createElement("canvas");
    const ctx = canvas.getContext("2d");
    if (!ctx) throw new Error("Trình duyệt không hỗ trợ xử lý ảnh.");

    for (let attempt = 0; attempt < 6; attempt++) {
      canvas.width = width;
      canvas.height = height;
      ctx.clearRect(0, 0, width, height);
      ctx.drawImage(bitmap, 0, 0, width, height);

      for (const quality of QUALITIES) {
        const blob = await new Promise<Blob | null>((resolve) => {
          canvas.toBlob(resolve, "image/webp", quality);
        });
        if (blob && blob.size <= EVENT_IMAGE_MAX_BYTES) return blob;
      }

      width = Math.max(1, Math.round(width * 0.8));
      height = Math.max(1, Math.round(height * 0.8));
    }
  } finally {
    bitmap.close();
  }

  throw new Error("Không nén được ảnh xuống dưới 150KB. Vui lòng chọn ảnh khác.");
}

export async function uploadEventBanner(
  file: File,
  userId: string
): Promise<string> {
  const blob = await prepareEventBanner(file);
  const path = buildEventBannerPath(userId, crypto.randomUUID());

  const { error } = await supabaseBrowserClient.storage
    .from(EVENT_IMAGE_BUCKET)
    .upload(path, blob, {
      cacheControl: "3600",
      upsert: false,
      contentType: "image/webp",
    });

  if (error) {
    throw new Error(error.message || "Không thể tải ảnh bìa lên máy chủ.");
  }

  const { data } = supabaseBrowserClient.storage
    .from(EVENT_IMAGE_BUCKET)
    .getPublicUrl(path);

  if (!data?.publicUrl) {
    throw new Error("Không lấy được đường dẫn ảnh bìa.");
  }
  return data.publicUrl;
}
