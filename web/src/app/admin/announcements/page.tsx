"use client";

import { useEffect, useId, useRef, useState } from "react";
import type { FormEvent, KeyboardEvent } from "react";
import { useGetIdentity } from "@refinedev/core";
import { Pin, RefreshCw, Search, Send } from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { supabaseBrowserClient } from "@/utils/supabase-client";

type Audience = "general" | "personal";

type Recipient = {
  id: string;
  display_name: string | null;
  student_id: string | null;
};

type Announcement = {
  id: string;
  title: string;
  summary: string | null;
  category: string;
  author: string;
  is_pinned: boolean;
  published_at: string;
  user_id: string | null;
  recipient_id: string | null;
};

type Feedback = { message: string; error?: boolean };

const tabs = [
  { id: "general", label: "Thông báo chung" },
  { id: "personal", label: "Thông báo cá nhân" },
] as const;

const categories = [
  { value: "GENERAL", label: "Thông báo chung" },
  { value: "ACADEMIC", label: "Đào tạo và học vụ" },
  { value: "EXAMINATION", label: "Khảo thí và thi cử" },
  { value: "TUITION", label: "Học phí" },
  { value: "ACTIVITIES", label: "Hoạt động Đoàn - Hội" },
];

const fieldClass =
  "w-full rounded-lg bg-slate-100 px-3 py-2.5 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-700 disabled:opacity-60";
const labelClass = "mb-1.5 block text-sm font-medium text-slate-700";
const primaryButton =
  "inline-flex items-center justify-center gap-2 rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-slate-800 active:scale-[0.98] disabled:opacity-50";
const secondaryButton =
  "inline-flex items-center justify-center gap-2 rounded-lg bg-slate-100 px-3 py-2.5 text-sm font-medium text-slate-700 transition hover:bg-slate-200 active:scale-[0.98] disabled:opacity-50";
const historyLimit = 50;
export default function AdminAnnouncementsPage() {
  return (
    <AdminLayout allowAnnouncementStaff>
      <AnnouncementsWorkspace />
    </AdminLayout>
  );
}

function AnnouncementsWorkspace() {
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const [audience, setAudience] = useState<Audience>("general");
  const [historyVersion, setHistoryVersion] = useState(0);
  const tabRefs = useRef<Partial<Record<Audience, HTMLButtonElement | null>>>({});

  function handleTabKey(event: KeyboardEvent<HTMLButtonElement>) {
    let next: Audience;
    switch (event.key) {
      case "ArrowRight":
      case "ArrowLeft":
        next = audience === "general" ? "personal" : "general";
        break;
      case "Home":
        next = "general";
        break;
      case "End":
        next = "personal";
        break;
      default:
        return;
    }

    event.preventDefault();
    setAudience(next);
    tabRefs.current[next]?.focus();
  }

  return (
    <>
      <h1 className="mb-5 text-xl font-bold leading-tight tracking-tight text-slate-900">Quản lý thông báo</h1>
      <div
        role="tablist"
        aria-label="Phạm vi gửi thông báo"
        className="mb-6 inline-flex max-w-full gap-1 rounded-xl bg-slate-100 p-1"
      >
        {tabs.map((tab) => (
          <button
            key={tab.id}
            ref={(element) => { tabRefs.current[tab.id] = element; }}
            type="button"
            role="tab"
            id={`announcement-tab-${tab.id}`}
            aria-controls={`announcement-panel-${tab.id}`}
            aria-selected={audience === tab.id}
            tabIndex={audience === tab.id ? 0 : -1}
            onClick={() => setAudience(tab.id)}
            onKeyDown={handleTabKey}
            className={`rounded-lg px-3 py-2.5 text-sm font-semibold transition focus-visible:ring-2 focus-visible:ring-slate-700 sm:px-4 ${
              audience === tab.id ? "bg-white text-slate-900" : "text-slate-600 hover:bg-slate-200"
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {tabs.map((tab) => (
        <section
          key={tab.id}
          role="tabpanel"
          id={`announcement-panel-${tab.id}`}
          aria-labelledby={`announcement-tab-${tab.id}`}
          hidden={audience !== tab.id}
        >
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            <AnnouncementComposer audience={tab.id} onPublished={() => setHistoryVersion((version) => version + 1)} />
            {audience === tab.id && (tab.id === "general" || user?.role === "admin") && (
              <AnnouncementHistory audience={tab.id} historyVersion={historyVersion} />
            )}
          </div>
        </section>
      ))}
    </>
  );
}

function AnnouncementComposer({ audience, onPublished }: { audience: Audience; onPublished: () => void }) {
  const prefix = useId();
  const lookupVersion = useRef(0);
  const sendInProgress = useRef(false);
  const personal = audience === "personal";
  const [title, setTitle] = useState("");
  const [category, setCategory] = useState("GENERAL");
  const [summary, setSummary] = useState("");
  const [author, setAuthor] = useState("Ban Giám Hiệu");
  const [isPinned, setIsPinned] = useState(false);
  const [lookup, setLookup] = useState("");
  const [recipient, setRecipient] = useState<Recipient | null>(null);
  const [searching, setSearching] = useState(false);
  const [lookupError, setLookupError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<Feedback | null>(null);

  async function findRecipient(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const identifier = lookup.trim();
    if (!identifier) return;

    const version = ++lookupVersion.current;
    setRecipient(null);
    setLookupError(null);
    setSearching(true);

    const { data, error } = await supabaseBrowserClient
      .rpc("find_announcement_recipient", { p_identifier: identifier })
      .overrideTypes<Recipient[], { merge: false }>();

    if (version !== lookupVersion.current) return;
    setSearching(false);
    if (error || !Array.isArray(data)) {
      setLookupError("Không thể tra cứu người nhận. Hãy thử lại.");
    } else if (data.length === 0) {
      setLookupError("Không tìm thấy người nhận. Hãy nhập chính xác MSSV hoặc email.");
    } else if (data.length !== 1) {
      setLookupError("Tìm thấy nhiều tài khoản. Hãy dùng email của người nhận.");
    } else {
      setRecipient(data[0]);
    }
  }

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (sendInProgress.current || !title.trim()) return;
    let recipientId: string | null = null;
    if (personal) {
      if (!recipient || !summary.trim()) return;
      recipientId = recipient.id;
    }

    sendInProgress.current = true;
    setSubmitting(true);
    setFeedback(null);
    const { error } = await supabaseBrowserClient.from("notifications").insert({
      title: title.trim(),
      summary: summary.trim(),
      content: summary.trim(),
      category,
      author: author.trim(),
      user_id: recipientId,
      recipient_id: recipientId,
      is_pinned: !personal && isPinned,
      published_at: new Date().toISOString(),
    });

    sendInProgress.current = false;
    setSubmitting(false);

    if (error) {
      setFeedback({ message: "Không gửi được thông báo. Hãy kiểm tra quyền và thử lại.", error: true });
      return;
    }

    setFeedback({ message: personal ? "Đã gửi thông báo cá nhân." : "Đã phát hành thông báo chung." });
    setTitle("");
    setSummary("");
    setIsPinned(false);
    setRecipient(null);
    setLookup("");
    onPublished();
  }

  return (
    <div className="rounded-xl bg-white p-5">
      <h2 className="mb-4 text-base font-semibold text-slate-900">
        {personal ? "Gửi cho một người" : "Phát hành toàn trường"}
      </h2>

      {personal && (
        <form onSubmit={findRecipient} className="mb-5 space-y-2">
          <label className={labelClass} htmlFor={`${prefix}-recipient`}>Người nhận</label>
          <div className="flex flex-wrap gap-2 sm:flex-nowrap">
            <input
              id={`${prefix}-recipient`}
              className={`${fieldClass} min-w-0 flex-1`}
              placeholder="MSSV hoặc email"
              value={lookup}
              required
              disabled={submitting}
              onChange={(event) => {
                lookupVersion.current++;
                setLookup(event.target.value);
                setRecipient(null);
                setSearching(false);
                setLookupError(null);
              }}
            />
            <button type="submit" disabled={searching || submitting || !lookup.trim()} className={secondaryButton}>
              <Search aria-hidden="true" className="size-4" />
              {searching ? "Đang tìm" : "Tìm"}
            </button>
          </div>
          {lookupError && <p role="alert" className="text-sm text-red-700">{lookupError}</p>}
          {recipient && (
            <div role="status" className="rounded-lg bg-slate-50 p-3 text-sm">
              <p className="font-semibold text-slate-900">{recipient.display_name || "Người nhận đã chọn"}</p>
              <p className="break-words text-xs text-slate-600">
                {recipient.student_id || lookup.trim()}
              </p>
            </div>
          )}
        </form>
      )}

      {feedback && (
        <p
          role={feedback.error ? "alert" : "status"}
          className={`mb-4 rounded-lg p-3 text-sm ${feedback.error ? "bg-red-50 text-red-700" : "bg-slate-100 text-slate-800"}`}
        >
          {feedback.message}
        </p>
      )}

      <form onSubmit={handleCreate}>
        <fieldset disabled={submitting} className="space-y-4">
          <div>
            <label className={labelClass} htmlFor={`${prefix}-title`}>Tiêu đề</label>
            <input id={`${prefix}-title`} className={fieldClass} required value={title} onChange={(e) => setTitle(e.target.value)} />
          </div>
          <div>
            <label className={labelClass} htmlFor={`${prefix}-category`}>Danh mục</label>
            <select id={`${prefix}-category`} className={fieldClass} value={category} onChange={(e) => setCategory(e.target.value)}>
              {categories.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
            </select>
          </div>
          <div>
            <label className={labelClass} htmlFor={`${prefix}-author`}>Đơn vị ban hành</label>
            <input id={`${prefix}-author`} className={fieldClass} value={author} onChange={(e) => setAuthor(e.target.value)} />
          </div>
          <div>
            <label className={labelClass} htmlFor={`${prefix}-summary`}>Nội dung</label>
            <textarea
              id={`${prefix}-summary`}
              className={fieldClass}
              rows={4}
              required={personal}
              value={summary}
              onChange={(e) => setSummary(e.target.value)}
            />
          </div>
          {!personal && (
            <label className="flex min-h-10 items-center gap-2 text-sm text-slate-700">
              <input type="checkbox" checked={isPinned} onChange={(e) => setIsPinned(e.target.checked)} />
              Ghim lên đầu bảng tin
            </label>
          )}
          <button type="submit" disabled={personal && !recipient} className={primaryButton}>
            <Send aria-hidden="true" className="size-4" />
            {submitting ? "Đang gửi…" : personal ? "Gửi cá nhân" : "Phát hành toàn trường"}
          </button>
        </fieldset>
      </form>
    </div>
  );
}

function AnnouncementHistory({ audience, historyVersion }: { audience: Audience; historyVersion: number }) {
  const [notifications, setNotifications] = useState<Announcement[]>([]);
  const [recipientNames, setRecipientNames] = useState<Map<string, string>>(new Map());
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const [refresh, setRefresh] = useState(0);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);

  useEffect(() => {
    const controller = new AbortController();

    async function fetchHistory() {
      setLoading(true);
      setError(false);
      const first = page * historyLimit;
      const query = supabaseBrowserClient
        .from("notifications")
        .select("id, title, summary, category, author, is_pinned, published_at, user_id, recipient_id")
        .order("published_at", { ascending: false })
        .order("id", { ascending: false })
        .range(first, first + historyLimit);

      const scopedQuery = audience === "general"
        ? query.is("user_id", null).is("recipient_id", null)
        : query.or("user_id.not.is.null,recipient_id.not.is.null");
      const { data, error } = await scopedQuery.abortSignal(controller.signal);
      if (controller.signal.aborted) return;
      if (error) {
        setError(true);
        setLoading(false);
        return;
      }

      const records = (data ?? []).slice(0, historyLimit);
      setHasMore((data?.length ?? 0) > historyLimit);
      const ids = [...new Set(records.flatMap((item) => item.user_id ?? item.recipient_id ?? []))];
      const names = new Map<string, string>();
      if (ids.length > 0) {
        const { data: profiles } = await supabaseBrowserClient
          .from("profiles")
          .select("id, display_name, student_id")
          .in("id", ids)
          .abortSignal(controller.signal);
        if (controller.signal.aborted) return;
        for (const profile of profiles ?? []) {
          const label = [profile.display_name, profile.student_id].filter(Boolean).join(" · ");
          if (label) names.set(profile.id, label);
        }
      }

      setNotifications(records);
      setRecipientNames(names);
      setLoading(false);
    }

    void fetchHistory();
    return () => controller.abort();
  }, [audience, historyVersion, page, refresh]);

  return (
    <div className="rounded-xl bg-white p-5 lg:col-span-2" aria-busy={loading}>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-base font-semibold text-slate-900">Lịch sử gửi</h2>
        <button
          type="button"
          className={secondaryButton}
          onClick={() => setRefresh((version) => version + 1)}
          disabled={loading}
        >
          <RefreshCw aria-hidden="true" className="size-4" />
          Tải lại
        </button>
      </div>

      {loading ? (
        <p role="status" className="text-sm text-slate-600">Đang tải lịch sử…</p>
      ) : error ? (
        <p role="alert" className="text-sm text-red-700">Không tải được lịch sử. Hãy thử tải lại.</p>
      ) : notifications.length === 0 ? (
        <p className="text-sm text-slate-600">Chưa có thông báo nào trong mục này.</p>
      ) : (
        <ul className="space-y-2">
          {notifications.map((item) => {
            const recipientId = item.user_id ?? item.recipient_id;
            const categoryLabel = categories.find((entry) => entry.value === item.category)?.label;
            return (
              <li key={item.id} className="rounded-lg bg-slate-50 p-4">
                <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-600">
                  <span className="inline-flex items-center gap-1.5">
                    {item.is_pinned && <Pin aria-label="Đã ghim" className="size-4" />}
                    {categoryLabel ?? item.category}
                  </span>
                  <time className="tabular-nums" dateTime={item.published_at}>
                    {new Date(item.published_at).toLocaleString("vi-VN")}
                  </time>
                </div>
                <h3 className="mt-1 break-words text-sm font-semibold text-slate-900">{item.title}</h3>
                {item.summary && <p className="mt-1 line-clamp-2 break-words text-sm text-slate-600">{item.summary}</p>}
                <p className="mt-2 break-words text-xs text-slate-600">
                  {recipientId ? (recipientNames.get(recipientId) ?? recipientId) : item.author}
                </p>
              </li>
            );
          })}
        </ul>
      )}
      {(page > 0 || hasMore) && (
        <div className="mt-4 flex flex-wrap items-center gap-2" aria-label="Phân trang lịch sử">
          <button type="button" className={secondaryButton} disabled={loading || page === 0} onClick={() => setPage(page - 1)}>
            Trang trước
          </button>
          <span className="px-2 text-sm tabular-nums text-slate-600">Trang {page + 1}</span>
          <button type="button" className={secondaryButton} disabled={loading || error || !hasMore} onClick={() => setPage(page + 1)}>
            Trang sau
          </button>
        </div>
      )}
    </div>
  );
}
