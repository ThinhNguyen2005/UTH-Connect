import { EVENT_IMAGE_BUCKET, prepareEventBanner } from "./eventImages";
import { supabaseBrowserClient } from "./supabase-client";

export type AnnouncementDraft = {
  title: string;
  summary: string;
  content: string;
  category: string;
  author: string;
  user_id: string | null;
  recipient_id: string | null;
  is_pinned: boolean;
};

type AnnouncementAttempt = {
  row: AnnouncementDraft & { id: string; image_url: string | null; published_at: string };
};

type PublishResult =
  | { status: "published" | "rejected" }
  | { status: "unknown"; attempt: AnnouncementAttempt };

function cleanupKey(userId: string) {
  return "announcement-cover-cleanup:" + userId;
}

function queuedCovers(userId: string): string[] {
  try {
    const paths: unknown = JSON.parse(localStorage.getItem(cleanupKey(userId)) ?? "[]");
    return Array.isArray(paths) ? paths.filter((path): path is string =>
      typeof path === "string" && path.startsWith(userId + "/announcement-"),
    ) : [];
  } catch {
    return [];
  }
}

function updateQueuedCovers(userId: string, path: string, pending: boolean) {
  try {
    const paths = new Set(queuedCovers(userId));
    if (pending) paths.add(path);
    else paths.delete(path);
    if (paths.size) localStorage.setItem(cleanupKey(userId), JSON.stringify([...paths]));
    else localStorage.removeItem(cleanupKey(userId));
  } catch {
    // Keep publishing available if browser storage is disabled.
  }
}

async function announcementAuthorization(userId: string) {
  const { data: { session } } = await supabaseBrowserClient.auth.getSession();
  if (session?.user.id !== userId) throw new Error("Phiên đăng nhập đã thay đổi.");
  return "Bearer " + session.access_token;
}

async function removeRejectedCover(userId: string, path: string) {
  updateQueuedCovers(userId, path, true);
  try {
    await announcementAuthorization(userId);
    const { error } = await supabaseBrowserClient.storage.from(EVENT_IMAGE_BUCKET).remove([path]);
    if (!error) updateQueuedCovers(userId, path, false);
  } catch {
    // The same account can retry cleanup the next time the composer opens.
  }
}

export async function cleanupRejectedAnnouncementCovers(userId: string) {
  for (const path of queuedCovers(userId)) await removeRejectedCover(userId, path);
}

export async function publishAnnouncement(
  draft: AnnouncementDraft,
  cover: File | null,
  userId: string,
  previous?: AnnouncementAttempt,
): Promise<PublishResult> {
  let authorization = await announcementAuthorization(userId);
  const id = previous?.row.id ?? crypto.randomUUID();
  const path = userId + "/announcement-" + id + ".webp";
  let imageUrl: string | null = null;

  if (!previous && cover) {
    const blob = await prepareEventBanner(cover);
    await announcementAuthorization(userId);
    const bucket = supabaseBrowserClient.storage.from(EVENT_IMAGE_BUCKET);
    imageUrl = bucket.getPublicUrl(path).data.publicUrl;
    const { error } = await bucket.upload(path, blob, { cacheControl: "3600", contentType: "image/webp", upsert: false });
    if (error) throw new Error("Không thể tải ảnh bìa lên máy chủ.");
    try {
      authorization = await announcementAuthorization(userId);
    } catch (error) {
      await removeRejectedCover(userId, path);
      throw error;
    }
  }

  const attempt = previous ?? { row: { ...draft, id, image_url: imageUrl, published_at: new Date().toISOString() } };
  const findPublished = async () => {
    try {
      const { data, error } = await supabaseBrowserClient.from("notifications").select("id")
        .eq("id", id).setHeader("Authorization", authorization).maybeSingle();
      return !error && data?.id === id;
    } catch {
      return false;
    }
  };

  if (previous && await findPublished()) return { status: "published" };

  try {
    const { error, status } = await supabaseBrowserClient.from("notifications").insert(attempt.row)
      .setHeader("Authorization", authorization);
    if (!error) return { status: "published" };
    // A previous request may still commit even if this particular request was rejected.
    if (!previous && [400, 401, 403, 409, 422].includes(status)) {
      if (imageUrl) await removeRejectedCover(userId, path);
      return { status: "rejected" };
    }
  } catch {
    // A transport error does not tell us whether Postgres committed the insert.
  }

  return await findPublished() ? { status: "published" } : { status: "unknown", attempt };
}
