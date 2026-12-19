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

type AnnouncementAudience = "general" | "personal";

export type AnnouncementReceipt = { id: string; hasCover: boolean };

function receiptKey(userId: string, audience: AnnouncementAudience) {
  return "pending-announcement:" + userId + ":" + audience;
}

export function readAnnouncementReceipt(userId: string, audience: AnnouncementAudience): AnnouncementReceipt | null {
  try {
    const receipt = JSON.parse(localStorage.getItem(receiptKey(userId, audience)) ?? "null");
    if (typeof receipt?.id === "string" && /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i.test(receipt.id)
      && typeof receipt.hasCover === "boolean") {
      return { id: receipt.id, hasCover: receipt.hasCover };
    }
  } catch {
    return null;
  }
  return null;
}

function clearAnnouncementReceipt(userId: string, audience: AnnouncementAudience, id: string) {
  try {
    if (readAnnouncementReceipt(userId, audience)?.id === id) {
      localStorage.removeItem(receiptKey(userId, audience));
    }
  } catch {
    // A later check can confirm the same ID again if browser storage is unavailable.
  }
}

type AnnouncementAttempt = {
  row: AnnouncementDraft & { id: string; image_url: string | null };
};

type PublishResult =
  | { status: "published" | "already-published" | "rejected" }
  | { status: "editable"; receipt: AnnouncementReceipt }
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

async function queryPublication(id: string, authorization: string) {
  try {
    const { data, error } = await supabaseBrowserClient.from("notifications").select("id")
      .eq("id", id).setHeader("Authorization", authorization).maybeSingle();
    if (error) return "unknown";
    return data?.id === id ? "published" : "not-found";
  } catch {
    return "unknown";
  }
}

export async function checkAnnouncementReceipt(
  userId: string, audience: AnnouncementAudience, receipt: AnnouncementReceipt,
) {
  const result = await queryPublication(receipt.id, await announcementAuthorization(userId));
  if (result === "published") clearAnnouncementReceipt(userId, audience, receipt.id);
  return result;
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
  restored?: AnnouncementReceipt,
): Promise<PublishResult> {
  let authorization = await announcementAuthorization(userId);
  const audience = draft.recipient_id ? "personal" : "general";
  const stored = readAnnouncementReceipt(userId, audience);
  const receipt = stored ?? restored;
  const expectedId = previous?.row.id ?? restored?.id;
  if (expectedId && stored && expectedId !== stored.id) {
    throw new Error("Có lần gửi khác chưa xác nhận. Hãy tải lại trang để kiểm tra.");
  }
  const resuming = Boolean(receipt || previous);
  const id = previous?.row.id ?? receipt?.id ?? crypto.randomUUID();
  const path = userId + "/announcement-" + id + ".webp";

  const published = (status: "published" | "already-published" = "published"): PublishResult => {
    clearAnnouncementReceipt(userId, audience, id);
    return { status };
  };
  if (resuming && await queryPublication(id, authorization) === "published") return published("already-published");

  const bucket = supabaseBrowserClient.storage.from(EVENT_IMAGE_BUCKET);
  const newCover = !resuming && cover;
  const imageUrl = previous?.row.image_url ?? (newCover || receipt?.hasCover ? bucket.getPublicUrl(path).data.publicUrl : null);

  if (newCover) {
    const blob = await prepareEventBanner(newCover);
    await announcementAuthorization(userId);
    const { error } = await bucket.upload(path, blob, { cacheControl: "3600", contentType: "image/webp", upsert: false });
    if (error) throw new Error("Không thể tải ảnh bìa lên máy chủ.");
  }

  const attempt = previous ?? { row: { ...draft, id, image_url: imageUrl } };
  const attemptReceipt = { id, hasCover: imageUrl !== null };

  try {
    authorization = await announcementAuthorization(userId);
    const latestReceipt = readAnnouncementReceipt(userId, audience);
    if (latestReceipt && latestReceipt.id !== id) {
      throw new Error("Có lần gửi khác chưa xác nhận. Hãy tải lại trang để kiểm tra.");
    }
    try {
      // Save the ID before sending so a page reload cannot lose an in-flight insert.
      localStorage.setItem(receiptKey(userId, audience), JSON.stringify(attemptReceipt));
    } catch {
      throw new Error("Trình duyệt không lưu được mã lần gửi. Hãy bật bộ nhớ trang web rồi thử lại.");
    }
  } catch (error) {
    if (newCover) await removeRejectedCover(userId, path);
    throw error;
  }

  try {
    const { error, status } = await supabaseBrowserClient.from("notifications").insert(attempt.row)
      .setHeader("Authorization", authorization);
    if (!error) return published();
    // An organizer may publish an activity notice without permission to select the resulting row.
    if (resuming && status === 409 && error.code === "23505" && error.message.includes('"notifications_pkey"')) {
      return published("already-published");
    }

    if ([400, 401, 403, 409, 422].includes(status)) {
      if (resuming) {
        // The rejection only settles this request. Editing must retain the original ID and cover.
        if (await queryPublication(id, authorization) === "published") return published("already-published");
        return { status: "editable", receipt: attemptReceipt };
      }
      clearAnnouncementReceipt(userId, audience, id);
      if (imageUrl) await removeRejectedCover(userId, path);
      return { status: "rejected" };
    }
  } catch {
    // A transport error does not tell us whether Postgres committed the insert.
  }

  return await queryPublication(id, authorization) === "published" ? published() : { status: "unknown", attempt };
}
