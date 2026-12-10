"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useGetIdentity } from "@refinedev/core";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, Pin, PinOff, Share2 } from "lucide-react";
import { AnnouncementBody } from "@/components/announcements/AnnouncementMedia";
import { PortalLayout } from "@/components/layout/PortalLayout";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { canComposeAnnouncements } from "@/utils/announcement-access";
import { announcementCategoryLabel, campusNoticeHref } from "@/utils/announcement-display";
import {
  latestAnnouncementsKey,
  loadCampusNotification,
  markPortalNotificationRead,
  notificationBadgeKey,
  notificationInboxKey,
  setCampusNotificationPinned,
  useNotificationAccount,
  type PortalNotification,
} from "@/utils/portal-notifications";

const secondaryButton = "inline-flex items-center gap-2 rounded-lg bg-[#EDF4F5] px-3 py-2 text-sm font-medium text-slate-700 "
  + "transition hover:bg-[#DCE8EA] focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73] disabled:opacity-60";

export default function AnnouncementDetailPage({ params }: { params: { id: string } }) {
  const account = useNotificationAccount();
  const { data: user } = useGetIdentity<AppUserIdentity>();

  return (
    <PortalLayout>
      <div className="mx-auto max-w-3xl space-y-4">
        <Link href="/notifications" className="inline-flex items-center gap-2 rounded-md text-sm font-medium text-[#086F73] hover:underline">
          <ArrowLeft aria-hidden="true" strokeWidth={1.75} className="h-4 w-4" />
          Về hộp thư thông báo
        </Link>
        {account === undefined
          ? <p role="status" className="py-8 text-sm text-slate-600">Đang tải thông báo…</p>
          : <CampusNotice key={(account ?? "guest") + ":" + params.id} account={account} id={params.id}
            canPin={Boolean(account && account === user?.id && canComposeAnnouncements(user.role))} />}
      </div>
    </PortalLayout>
  );
}

function CampusNotice({ account, id, canPin }: { account: string | null; id: string; canPin: boolean }) {
  const queryClient = useQueryClient();
  const queryKey = ["portal-campus-notice", account, id] as const;
  const notice = useQuery({ queryKey, queryFn: ({ signal }) => loadCampusNotification(id, account, signal) });
  const item = notice.data;
  const readStarted = useRef(false);
  const [shareStatus, setShareStatus] = useState("");

  const read = useMutation({
    mutationFn: ({ userId, item }: { userId: string; item: PortalNotification }) => markPortalNotificationRead(userId, item),
    onSuccess: (_, { userId }) => {
      queryClient.setQueryData<PortalNotification | null>(queryKey, (current) => current && { ...current, isRead: true });
      void queryClient.invalidateQueries({ queryKey: notificationInboxKey(userId) });
      void queryClient.invalidateQueries({ queryKey: notificationBadgeKey(userId) });
    },
  });
  const markRead = read.mutate;
  useEffect(() => {
    if (!account || !item || item.isRead || readStarted.current) return;
    readStarted.current = true;
    markRead({ userId: account, item });
  }, [account, item, markRead]);

  const pin = useMutation({
    mutationFn: ({ userId, pinned }: { userId: string; pinned: boolean }) => setCampusNotificationPinned(userId, id, pinned),
    onSuccess: async (_, { userId }) => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey }),
        queryClient.invalidateQueries({ queryKey: notificationInboxKey(userId) }),
        queryClient.invalidateQueries({ queryKey: latestAnnouncementsKey }),
      ]);
    },
  });

  if (!item) {
    if (notice.isLoading) return <p role="status" className="py-8 text-sm text-slate-600">Đang tải thông báo…</p>;
    return (
      <div className="space-y-3 rounded-xl bg-white p-5">
        {notice.isError
          ? <>
            <p role="alert" className="text-sm text-red-700">Không tải được thông báo.</p>
            <button type="button" className={secondaryButton} onClick={() => void notice.refetch()}>Thử lại</button>
          </>
          : <p role="status" className="text-sm text-slate-700">Tin này không còn trong Bảng tin.</p>}
      </div>
    );
  }

  async function share(title: string) {
    const url = new URL(campusNoticeHref(id), window.location.origin).href;
    setShareStatus("");
    try {
      if (navigator.share) await navigator.share({ title, url });
      else {
        await navigator.clipboard.writeText(url);
        setShareStatus("Đã sao chép liên kết.");
      }
    } catch (error) {
      if (!(error instanceof DOMException && error.name === "AbortError")) {
        setShareStatus("Chưa chia sẻ được liên kết.");
      }
    }
  }

  return (
    <article className="space-y-5 rounded-xl bg-white p-5 sm:p-8">
      <header className="space-y-2">
        <p className="text-xs font-semibold uppercase tracking-wider text-[#086F73]">{announcementCategoryLabel(item.category)}</p>
        <h2 className="break-words text-2xl font-semibold leading-tight tracking-tight text-slate-900 sm:text-3xl">{item.title}</h2>
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-slate-600">
          {item.author && <span>{item.author}</span>}
          <time dateTime={item.published_at} className="tabular-nums">
            {new Date(item.published_at).toLocaleDateString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })}
          </time>
        </div>
      </header>
      <div className="flex flex-wrap items-center gap-2">
        <button type="button" onClick={() => void share(item.title)} className={secondaryButton}>
          <Share2 aria-hidden="true" strokeWidth={1.75} className="h-4 w-4" /> Chia sẻ
        </button>
        {canPin && account && (
          <button type="button" onClick={() => pin.mutate({ userId: account, pinned: !item.isPinned })}
            disabled={pin.isLoading} aria-pressed={item.isPinned} className={secondaryButton}>
            {item.isPinned ? <PinOff aria-hidden="true" strokeWidth={1.75} className="h-4 w-4" />
              : <Pin aria-hidden="true" strokeWidth={1.75} className="h-4 w-4" />}
            {item.isPinned ? "Bỏ ghim" : "Ghim"}
          </button>
        )}
      </div>
      {shareStatus && <p role="status" className="text-sm text-slate-600">{shareStatus}</p>}
      {pin.isError && <p role="alert" className="text-sm text-red-700">Chưa cập nhật được trạng thái ghim.</p>}
      {read.isError && account && !item.isRead && (
        <p role="alert" className="text-sm text-red-700">
          Chưa lưu được trạng thái đã đọc.{" "}
          <button type="button" onClick={() => markRead({ userId: account, item })} className="rounded font-medium underline">
            Thử lại
          </button>
        </p>
      )}
      <AnnouncementBody {...item} />
    </article>
  );
}
