import { supabaseBrowserClient } from "./supabase-client";

export const BOOK_STORAGE_BUCKET = "book_listings";

/**
 * Lấy URL công khai của ảnh sách từ Supabase Storage bucket `book_listings`
 */
export function getBookImageUrl(imagePath?: string | null): string | null {
  if (!imagePath || typeof imagePath !== "string") return null;

  // Nếu đã là URL đầy đủ (http/https)
  if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) {
    return imagePath;
  }

  const { data } = supabaseBrowserClient.storage
    .from(BOOK_STORAGE_BUCKET)
    .getPublicUrl(imagePath);

  return data?.publicUrl || null;
}

/**
 * Upload ảnh bìa sách lên bucket `book_listings` theo cấu trúc: `<userId>/<listingId>/<random>.ext`
 */
export async function uploadBookImage(
  file: File,
  userId: string,
  listingId: string
): Promise<string> {
  const allowedTypes = ["image/jpeg", "image/png", "image/webp"];
  if (!allowedTypes.includes(file.type)) {
    throw new Error("Chỉ hỗ trợ định dạng ảnh JPEG, PNG hoặc WebP.");
  }

  // Giới hạn 5MB theo cấu hình bucket
  if (file.size > 5 * 1024 * 1024) {
    throw new Error("Dung lượng ảnh không được vượt quá 5MB.");
  }

  const ext = file.name.split(".").pop()?.toLowerCase() || "jpg";
  const randomName = `${Date.now()}-${Math.random().toString(36).substring(2, 9)}.${ext}`;
  const objectPath = `${userId}/${listingId}/${randomName}`;

  const { error } = await supabaseBrowserClient.storage
    .from(BOOK_STORAGE_BUCKET)
    .upload(objectPath, file, {
      cacheControl: "3600",
      upsert: false,
    });

  if (error) {
    throw new Error(error.message || "Không thể tải ảnh lên máy chủ.");
  }

  return objectPath;
}

/**
 * Xóa ảnh sách khỏi bucket nếu người dùng xóa tin
 */
export async function deleteBookImage(imagePath?: string | null): Promise<boolean> {
  if (!imagePath || typeof imagePath !== "string") return true;
  if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) return true;

  try {
    const { error } = await supabaseBrowserClient.storage
      .from(BOOK_STORAGE_BUCKET)
      .remove([imagePath]);
    return !error;
  } catch {
    return false;
  }
}

/** Keep an object while any remaining listing still references it. */
export async function deleteUnreferencedBookImage(imagePath?: string | null): Promise<boolean> {
  if (!imagePath || imagePath.startsWith("http://") || imagePath.startsWith("https://")) return true;
  const { count, error } = await supabaseBrowserClient
    .from("book_listings")
    .select("id", { count: "exact", head: true })
    .eq("image_path", imagePath);
  if (error) return false;
  if (count && count > 0) return true;
  return deleteBookImage(imagePath);
}
