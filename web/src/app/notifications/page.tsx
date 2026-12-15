"use client";

import { Suspense, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { redirect, useSearchParams } from "next/navigation";
import { useGetIdentity } from "@refinedev/core";
import { useInfiniteQuery, useMutation, useQueryClient, type InfiniteData } from "@tanstack/react-query";
import { Bell, ChevronDown, ChevronRight, Pin, Plus, Search } from "lucide-react";
import { AnnouncementBody, AnnouncementThumbnail } from "@/components/announcements/AnnouncementMedia";
import { announcementCategories, announcementCategoryLabel, campusNoticeHref, isCampusNoticeId } from "@/utils/announcement-display";
import { PortalLayout } from "@/components/layout/PortalLayout";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { announcementsPath, canComposeAnnouncements } from "@/utils/announcement-access";
import {
  loadPortalNotificationPage,
  markPortalNotificationRead,
  notificationBadgeKey,
  notificationInboxKey,
  notificationKey,
  useNotificationAccount,
  type NotificationAudience,
  type PortalNotification,
  type PortalNotificationPage,
} from "@/utils/portal-notifications";

const audiences = [
  { value: "general", label: "Thông báo chung" },
  { value: "personal", label: "Thông báo cá nhân" },
] as const;

const categories = [{ label: "Tất cả", value: "ALL" }, ...announcementCategories];

const filterClass = (selected: boolean) => `rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
  selected ? "bg-slate-900 text-white" : "bg-white text-slate-600 shadow-subtle hover:bg-slate-100"
}`;

export default function NotificationsListPage() {
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const account = useNotificationAccount();

  return (
    <PortalLayout>
      <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-xl font-bold tracking-tight text-slate-900">Hộp thư thông báo</h2>
        {account && account === user?.id && canComposeAnnouncements(user.role) && (
          <Link
            href={announcementsPath}
            className="inline-flex items-center gap-1.5 rounded-lg bg-slate-900 px-3 py-2 text-xs font-semibold text-white transition hover:bg-slate-800"
          >
            <Plus aria-hidden="true" className="h-3.5 w-3.5" />
            Đăng thông báo
          </Link>
        )}
      </div>
      {account === undefined
        ? <p role="status" className="py-12 text-center text-sm text-slate-500">Đang tải thông báo…</p>
        : (
          <Suspense fallback={<p role="status" className="py-12 text-center text-sm text-slate-500">Đang tải thông báo…</p>}>
            <NotificationInboxEntry account={account} />
          </Suspense>
        )}
    </PortalLayout>
  );
}

function NotificationInboxEntry({ account }: { account: string | null }) {
  const notice = useSearchParams().get("notice");
  if (notice && isCampusNoticeId(notice)) redirect(campusNoticeHref(notice));
  return <NotificationInbox key={account ?? "guest"} account={account} />;
}

function NotificationInbox({ account }: { account: string | null }) {
  const [audience, setAudience] = useState<NotificationAudience>("general");
  const [category, setCategory] = useState("ALL");
  const [searchTerm, setSearchTerm] = useState("");
  const [openItem, setOpenItem] = useState<string | null>(null);
  const pendingReadKeys = useRef(new Set<string>());
  const [readStates, setReadStates] = useState(new Map<string, "pending" | "error">());
  const queryClient = useQueryClient();
  const [search, setSearch] = useState("");
  const sentinel = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const timeout = window.setTimeout(() => setSearch(searchTerm.trim()), 250);
    return () => window.clearTimeout(timeout);
  }, [searchTerm]);
  const queryKey = [...notificationInboxKey(account), audience, category, search] as const;
  const inbox = useInfiniteQuery({
    queryKey,
    queryFn: ({ pageParam, signal }) => loadPortalNotificationPage(account, { audience, category, search }, pageParam, signal),
    getNextPageParam: (page) => page.next,
    refetchOnMount: "always",
    refetchOnWindowFocus: "always",
  });
  const { fetchNextPage, hasNextPage, isFetching } = inbox;
  const isFetchNextPageError = inbox.isError && Boolean(inbox.data);
  useEffect(() => {
    if (!hasNextPage || isFetching || isFetchNextPageError || !sentinel.current || !("IntersectionObserver" in window)) return;
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) void fetchNextPage({ cancelRefetch: false });
    }, { rootMargin: "0px 0px 200px 0px" });
    observer.observe(sentinel.current);
    return () => observer.disconnect();
  }, [fetchNextPage, hasNextPage, isFetching, isFetchNextPageError]);
  const markRead = useMutation({
    mutationFn: ({ userId, item }: { userId: string; item: PortalNotification }) =>
      markPortalNotificationRead(userId, item),
    onSuccess: (_, { userId, item }) => {
      queryClient.setQueriesData<InfiniteData<PortalNotificationPage>>(notificationInboxKey(userId), (current) =>
        current && {
          ...current,
          pages: current.pages.map((page) => ({
            ...page,
            items: page.items.map((row) => row.id === item.id && row.table === item.table ? { ...row, isRead: true } : row),
          })),
        },
      );
      void queryClient.invalidateQueries({ queryKey: notificationBadgeKey(userId) });
      void queryClient.invalidateQueries({ queryKey: notificationInboxKey(userId) });
    },
    onSettled: (_, error, { item }) => {
      const key = notificationKey(item.table, item.id);
      pendingReadKeys.current.delete(key);
      setReadStates((current) => {
        const next = new Map(current);
        if (error) next.set(key, "error");
        else next.delete(key);
        return next;
      });
    },
  });
  const items = inbox.data?.pages.flatMap(({ items }) => items) ?? [];
  const visible = new Map(items.map((item) => [notificationKey(item.table, item.id), item]));
  const filtered = [...visible.values()];

  function changeAudience(value: NotificationAudience) {
    setAudience(value);
    setCategory("ALL");
    setOpenItem(null);
  }

  function markItemRead(item: PortalNotification) {
    const key = notificationKey(item.table, item.id);
    if (!account || pendingReadKeys.current.has(key)) return;
    pendingReadKeys.current.add(key);
    setReadStates((current) => new Map(current).set(key, "pending"));
    markRead.mutate({ userId: account, item });
  }

  return (
    <>
      <div role="group" aria-label="Loại hộp thư" className="mb-4 flex flex-wrap gap-2">
        {audiences.map(({ value, label }) => (
          <button key={value} type="button" aria-pressed={audience === value} className={filterClass(audience === value)}
            onClick={() => changeAudience(value)}>
            {label}
          </button>
        ))}
      </div>

      {audience === "personal" && !account ? (
        <div className="rounded-xl bg-white p-8 text-center shadow-subtle">
          <p className="text-sm text-slate-700">Đăng nhập để xem thông báo gửi riêng cho bạn.</p>
          <Link href="/login?next=%2Fnotifications" className="mt-2 inline-block text-sm font-semibold text-blue-700 underline">Đăng nhập</Link>
        </div>
      ) : (
        <>
          <div className="mb-6 flex flex-col justify-between gap-3 md:flex-row md:items-center">
            <div role="group" aria-label="Lọc theo danh mục" className="flex flex-wrap gap-1.5">
              {categories.map(({ value, label }) => (
                <button key={value} type="button" aria-pressed={category === value} className={filterClass(category === value)}
                  onClick={() => setCategory(value)}>
                  {label}
                </button>
              ))}
            </div>
            <div className="relative w-full md:w-64 md:shrink-0">
              <Search aria-hidden="true" className="absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-500" />
              <input
                type="search"
                aria-label="Tìm thông báo"
                placeholder="Tìm thông báo…"
                value={searchTerm}
                onChange={(event) => setSearchTerm(event.target.value)}
                className="w-full rounded-lg bg-white py-2 pl-9 pr-3 text-xs shadow-subtle focus:outline-none focus:ring-1 focus:ring-slate-900"
              />
            </div>
          </div>

          {inbox.isLoading && <p role="status" className="py-12 text-center text-sm text-slate-500">Đang tải thông báo…</p>}
          {inbox.isError && !isFetchNextPageError && (
            <div className="mb-3 rounded-xl bg-white p-5 shadow-subtle">
              <p role="alert" className="text-sm text-red-700">Không tải được thông báo.</p>
              <button type="button" onClick={() => void inbox.refetch()} className="mt-2 text-sm font-semibold text-slate-800 underline">Thử lại</button>
            </div>
          )}
          {inbox.isSuccess && filtered.length === 0 && (
            <div className="rounded-xl bg-white px-4 py-12 text-center shadow-subtle">
              <Bell aria-hidden="true" className="mx-auto mb-2 h-8 w-8 text-slate-400" />
              <p className="text-sm font-semibold text-slate-800">
                {search || category !== "ALL" ? "Không có thông báo phù hợp."
                  : audience === "personal" ? "Bạn chưa có thông báo cá nhân."
                    : "Chưa có thông báo chung."}
              </p>
            </div>
          )}
          {filtered.length > 0 && (
            <ul className="space-y-3">
              {filtered.map((item) => {
                const key = notificationKey(item.table, item.id);
                const markState = readStates.get(key);
                return (
                  <li key={key}>
                    <NotificationCard
                      item={item}
                      signedIn={account !== null}
                      expanded={openItem === key}
                      onToggle={() => setOpenItem(openItem === key ? null : key)}
                      onMarkRead={() => markItemRead(item)}
                      isMarking={markState === "pending"}
                      markFailed={markState === "error"}
                    />
                  </li>
                );
              })}
            </ul>
          )}
          <div ref={sentinel} className="py-3">
            {hasNextPage && (
              <button type="button" disabled={isFetching}
                onClick={() => void fetchNextPage({ cancelRefetch: false })}
                className="rounded-lg bg-white px-4 py-2 text-sm font-medium text-[#086F73] disabled:text-slate-500">
                {inbox.isFetchingNextPage ? "Đang tải thêm…" : isFetchNextPageError ? "Thử tải thêm lại" : "Tải thêm"}
              </button>
            )}
          </div>
        </>
      )}
    </>
  );
}

function NotificationCard({
  item, signedIn, expanded, onToggle, onMarkRead, isMarking, markFailed,
}: {
  item: PortalNotification;
  signedIn: boolean;
  expanded: boolean;
  onToggle: () => void;
  onMarkRead: () => void;
  isMarking: boolean;
  markFailed: boolean;
}) {
  const unread = signedIn && !item.isRead;
  const href = item.audience === "general" && item.sourceId ? campusNoticeHref(item.sourceId) : null;
  const title = (
    <>
      {!expanded && item.coverUrl && <AnnouncementThumbnail url={item.coverUrl} />}
      <span className="min-w-0 flex-1 break-words">{item.title}</span>
      {item.isPinned && <Pin aria-label="Đã ghim" role="img" className="h-4 w-4 shrink-0 rotate-45 text-[#086F73]" />}
    </>
  );
  const metadata = (
    <div className="mt-2 flex flex-wrap items-center gap-2 text-xs text-slate-600">
      {unread && (
        <span className="inline-flex items-center gap-1.5 font-semibold text-blue-800">
          <span aria-hidden="true" className="h-2 w-2 rounded-full bg-blue-700" /> Chưa đọc
        </span>
      )}
      <span>{announcementCategoryLabel(item.category)}</span>
      <time className="tabular-nums" dateTime={item.published_at}>
        {new Date(item.published_at).toLocaleDateString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })}
      </time>
      {item.author && <span>{item.author}</span>}
    </div>
  );
  const summary = item.summary && <p className="mt-2 line-clamp-2 text-sm text-slate-600">{item.summary}</p>;
  const surface = unread ? "bg-blue-50/70" : "bg-white";
  const detailsId = "notice-" + notificationKey(item.table, item.id).replace(":", "-");

  if (href) {
    return (
      <article>
        <Link href={href}
          className={"block rounded-xl px-4 py-4 shadow-subtle transition hover:bg-[#EDF4F5] focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73] sm:px-5 " + surface}>
          <h3 className="flex items-center justify-between gap-3 text-base font-semibold text-slate-900">
            {title}
            <ChevronRight aria-hidden="true" strokeWidth={1.75} className="h-4 w-4 shrink-0 text-slate-500" />
          </h3>
          {metadata}
          {summary}
        </Link>
      </article>
    );
  }

  return (
    <article className={"rounded-xl px-4 py-4 shadow-subtle sm:px-5 " + surface}>
      <h3 className="text-base font-semibold text-slate-900">
        <button type="button" aria-expanded={expanded} aria-controls={detailsId}
          onClick={() => {
            onToggle();
            if (!expanded && unread && !isMarking) onMarkRead();
          }}
          className="flex w-full items-center justify-between gap-3 rounded text-left focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700">
          {title}
          <ChevronDown aria-hidden="true" className={"h-4 w-4 shrink-0 text-slate-500 transition " + (expanded ? "rotate-180" : "")} />
        </button>
      </h3>
      {metadata}
      {!expanded && summary}
      <div id={detailsId} hidden={!expanded} className="mt-3">
        {expanded && <AnnouncementBody {...item} />}
        {markFailed && <p role="alert" className="mt-2 text-xs text-red-700">Chưa lưu được trạng thái đã đọc.</p>}
        {unread && (
          <button type="button" onClick={onMarkRead} disabled={isMarking}
            className="mt-3 rounded text-xs font-semibold text-blue-800 underline disabled:text-slate-500">
            {markFailed ? "Thử lại" : "Đánh dấu đã đọc"}
          </button>
        )}
      </div>
    </article>
  );
}
