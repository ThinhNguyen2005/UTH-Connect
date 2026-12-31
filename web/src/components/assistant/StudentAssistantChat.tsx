"use client";

import { FormEvent, useEffect, useRef, useState } from "react";
import Link from "next/link";
import Image from "next/image";
import { Send, X } from "lucide-react";
import { useGetIdentity } from "@refinedev/core";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { validatedAssistantClarification, validatedAssistantSummary } from "@/utils/studentAssistantClarification";
import { StudentAssistantContextReceipt } from "@/utils/studentAssistantContext";

type Citation = { id: string; title: string; section: string; excerpt: string; url: string };
type Reply = { message: string; parts?: string[]; citations?: Citation[]; items: Array<{ id: string; title: string; kind?: string; location?: string; href?: string; label: string }>; followUps?: string[] };
type ChatMessage = { role: "user" | "assistant"; text: string; items?: Reply["items"]; citations?: Citation[]; followUps?: string[]; parts?: string[]; contextToken?: string };

const MAX_PRIOR_TURNS = 4;
function appendQuestion(messages: ChatMessage[], text: string): ChatMessage[] {
  // Archive completed question/answer pairs only. A failed pending turn is retained
  // until retry or a new question, never counted as a completed conversation turn.
  const completed = messages.flatMap((message, index) =>
    message.role === "user" && messages[index + 1]?.role === "assistant"
      ? [message, messages[index + 1]] : [],
  );
  return [...completed.slice(-2 * MAX_PRIOR_TURNS), { role: "user", text }];
}

export function StudentAssistantChat() {
  const { data: user } = useGetIdentity<AppUserIdentity>();
  if (user?.role !== "student") return null;
  return <StudentAssistantSession key={JSON.stringify([user.id, user.role, user.studentIdVerified])} userId={user.id} />;
}

type AssistantRequest = {
  question: string; locale: "vi"; requestId: string; context?: string; expectedUserId: string; providerConsentVersion: 1;
  groqConsent: boolean; viettelConsent: boolean; documentCitations: true; smartClarify: true; aiAnswer: true;
};

function StudentAssistantSession({ userId }: { userId: string }) {
  const [open, setOpen] = useState(false);
  const [question, setQuestion] = useState("");
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [groqConsent, setGroqConsent] = useState(false);
  const [viettelConsent, setViettelConsent] = useState(false);
  const [retryRequest, setRetryRequest] = useState<AssistantRequest | null>(null);
  const [consentLoaded, setConsentLoaded] = useState(false);
  const [context, setContext] = useState<string | undefined>();
  const inputRef = useRef<HTMLInputElement>(null);
  const activeRequest = useRef<AbortController | null>(null);
  const contextReceipt = useRef(new StudentAssistantContextReceipt());

  useEffect(() => {
    try {
      setGroqConsent(localStorage.getItem(`uth-ai-provider-consent-v1:groq:${userId}`) === "yes");
      setViettelConsent(localStorage.getItem(`uth-ai-provider-consent-v1:viettel:${userId}`) === "yes");
    } catch {
      setGroqConsent(false);
      setViettelConsent(false);
    }
    setConsentLoaded(true);
    return () => { activeRequest.current?.abort(); activeRequest.current = null; contextReceipt.current.clear(); };
  }, [userId]);

  useEffect(() => {
    if (!context) return;
    const timer = window.setTimeout(() => {
      if (!contextReceipt.current.activeToken()) setContext(undefined);
    }, Math.ceil(contextReceipt.current.remainingMillis()));
    return () => window.clearTimeout(timer);
  }, [context]);

  function updateConsent(provider: "groq" | "viettel", enabled: boolean) {
    const setConsent = provider === "groq" ? setGroqConsent : setViettelConsent;
    setConsent(enabled);
    try {
      const key = `uth-ai-provider-consent-v1:${provider}:${userId}`;
      if (enabled) localStorage.setItem(key, "yes");
      else localStorage.removeItem(key);
    } catch {
      setConsent(false);
    }
    if (!enabled && retryRequest?.[provider === "groq" ? "groqConsent" : "viettelConsent"]) {
      setRetryRequest(null);
      setQuestion((draft) => draft || retryRequest.question);
    }
  }

  function resetConversation() {
    activeRequest.current?.abort();
    activeRequest.current = null;
    setLoading(false);
    setMessages([]);
    contextReceipt.current.clear();
    setContext(undefined);
    setQuestion("");
    setError("");
    setRetryRequest(null);
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    const text = question.trim();
    if (!text || activeRequest.current || !consentLoaded) return;
    const validContext = contextReceipt.current.activeToken();
    if (!validContext) setContext(undefined);
    const request: AssistantRequest = {
      question: text, locale: "vi", requestId: crypto.randomUUID(), context: validContext, expectedUserId: userId,
      providerConsentVersion: 1, groqConsent, viettelConsent,
      documentCitations: true, smartClarify: true, aiAnswer: true,
    };
    setMessages((current) => appendQuestion(current, text));
    setQuestion("");
    void send(request);
  }

  async function send(request: AssistantRequest) {
    if (activeRequest.current || !consentLoaded) return;
    if (request.context && request.context !== contextReceipt.current.activeToken()) {
      setContext(undefined);
      setRetryRequest(null);
      setQuestion((draft) => draft || request.question);
      setError("Ngữ cảnh đã hết hạn. Hãy nêu lại câu hỏi.");
      return;
    }
    setLoading(true);
    setError("");
    setRetryRequest(null);
    const controller = new AbortController();
    activeRequest.current = controller;
    try {
      const response = await fetch("/api/student/assistant", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(request),
        signal: controller.signal,
      });
      if (!response.ok) {
        const labels: Record<number, string> = {
          400: "Câu hỏi hoặc ngữ cảnh không hợp lệ.", 401: "Phiên đăng nhập đã hết hạn.",
          403: "Tài khoản không có quyền sử dụng Buddy.", 429: "Bạn đã đạt giới hạn yêu cầu. Hãy thử lại sau.",
          503: "Buddy tạm thời không khả dụng.", 504: "Yêu cầu đã hết thời gian chờ.",
        };
        if (activeRequest.current !== controller || controller.signal.aborted) return;
        setError(labels[response.status] ?? "Không gửi được câu hỏi. Hãy thử lại.");
        if (response.status >= 500 || response.status === 429) setRetryRequest(request);
        return;
      }
      const data: Record<string, unknown> = await response.json();
      if (!data || data.requestId !== request.requestId || typeof data.messageCode !== "string" || !Array.isArray(data.items)) {
        throw new Error("UTH AI trả về phản hồi chưa hợp lệ.");
      }
      if (activeRequest.current !== controller || controller.signal.aborted) return;
      const replyContext = contextReceipt.current.receive(data.context);
      setContext(replyContext);
      const message = validatedAssistantClarification(data) ??
        validatedAssistantSummary(data, parseCitations(data.citations).length) ??
        messageFor(String(data.messageCode), data.regulationHint);
      setMessages((current) => [...current, { role: "assistant", text: message,
        items: [...(data.items as unknown[]), ...(Array.isArray(data.parts) ? data.parts.flatMap((part: unknown) => {
          if (!part || typeof part !== "object") return [];
          const p = part as Record<string, unknown>;
          return Array.isArray(p.items) ? p.items : [];
        }) : [])].flatMap((item: unknown) => {
          if (!item || typeof item !== "object") return [];
          const row = item as Record<string, unknown>;
          const topic = typeof row.topic === "string" ? row.topic : typeof data.topic === "string" ? data.topic : "";
          return typeof row.id === "string" && typeof row.title === "string"
            ? [{ id: row.id, title: row.title, kind: typeof row.kind === "string" ? row.kind : undefined,
                location: typeof row.location === "string" ? row.location : undefined,
                href: resultHref(topic, row.id), label: resultLabel(topic, row.kind) }]
            : [];
        }), contextToken: replyContext, parts: Array.isArray(data.parts) ? data.parts.flatMap((part: unknown) => {
          if (!part || typeof part !== "object") return [];
          const p = part as Record<string, unknown>;
          return typeof p.messageCode === "string" ? [`${resultLabel(String(p.topic), undefined)}: ${messageFor(p.messageCode, undefined)}`] : [];
        }) : [], citations: parseCitations(data.citations), followUps: Array.isArray(data.followUps) && (data.context == null || replyContext) ? data.followUps.filter((value): value is string => typeof value === "string") : [] }]);
    } catch {
      if (activeRequest.current === controller && !controller.signal.aborted) {
        setError("Không gửi được câu hỏi. Kiểm tra kết nối rồi thử lại.");
        setRetryRequest(request);
      }
    } finally {
      if (activeRequest.current === controller) {
        activeRequest.current = null;
        setLoading(false);
      }
    }
  }

  return (
    <div className="fixed bottom-4 right-4 z-[60]">
      {open && (
        <section aria-label="UTH AI chat" className="mb-3 flex h-[min(34rem,calc(100dvh-6rem))] w-[min(24rem,calc(100vw-2rem))] flex-col overflow-hidden rounded-xl bg-white shadow-ambient ring-1 ring-slate-200">
          <header className="flex items-center justify-between bg-slate-900 px-4 py-3 text-white">
            <div className="flex items-center gap-2"><Image src="/images/uth-assistant-mascot.webp" alt="" width={32} height={32} className="h-8 w-8 rounded-full bg-white object-contain p-0.5"/><h2 className="font-semibold">UTH AI</h2></div>
            <button type="button" onClick={resetConversation} className="min-h-11 px-2 text-xs underline">Cuộc trò chuyện mới</button>
            <button type="button" onClick={() => setOpen(false)} aria-label="Đóng UTH AI" className="rounded p-1 focus-visible:outline focus-visible:outline-2 focus-visible:outline-white"><X size={18} /></button>
          </header>
          <div className="flex-1 space-y-3 overflow-y-auto p-4 text-sm" aria-live="polite">
            <p className="text-slate-700">Bạn có thể hỏi về đồ thất lạc, sự kiện và thông tin UTH.</p>
            {messages.map((message, index) => <div key={`${message.role}-${index}`} className={`max-w-[90%] rounded-lg p-3 ${message.role === "assistant" ? "bg-slate-100 text-slate-800" : "ml-auto bg-slate-900 text-white"}`}><p>{message.text}</p>
              {message.parts?.map((part, partIndex) => <p key={partIndex} className="mt-2 text-xs font-medium">{part}</p>)}
              {message.items?.map((item) => item.href
                ? <Link key={item.id} href={item.href} className="mt-2 block rounded-md bg-white p-2 font-medium text-[#086F73] underline">{item.label}: {item.title}{item.location ? ` · ${item.location}` : ""}</Link>
                : <p key={item.id} className="mt-2 rounded-md bg-white p-2">{item.title}{item.location ? ` · ${item.location}` : ""}</p>)}
              {message.citations?.map((citation) => (
                <blockquote key={citation.id} className="mt-2 rounded-md bg-white p-2">
                  <p>{citation.excerpt}</p>
                  <a href={citation.url} className="mt-1 block font-medium text-[#086F73] underline">
                    {citation.title} · {citation.section}
                  </a>
                </blockquote>
              ))}
              {message.followUps?.map((followUp) => <button key={followUp} type="button" disabled={index !== messages.length - 1 || loading || Boolean(message.contextToken && contextReceipt.current.activeToken() !== message.contextToken)} onClick={() => {
                if (index !== messages.length - 1 || activeRequest.current) return;
                if (message.contextToken && contextReceipt.current.activeToken() !== message.contextToken) {
                  setContext(undefined);
                  setError("Ngữ cảnh đã hết hạn. Hãy nêu lại câu hỏi.");
                  return;
                }
                setQuestion(followUp);
              }} className="mt-2 mr-2 rounded-full bg-white px-3 py-1 text-left text-xs font-medium text-slate-800 ring-1 ring-slate-300">{followUp}</button>)}
            </div>)}
            {error && <p role="alert" className="text-red-700">{error}</p>}
            {retryRequest && <button type="button" disabled={loading} onClick={() => void send(retryRequest)} className="min-h-11 rounded border px-3">Thử lại câu hỏi</button>}
          </div>
          <div className="border-t border-slate-200 p-3">
            <label className="mb-2 flex items-start gap-2 text-xs leading-5 text-slate-700">
              <input type="checkbox" checked={groqConsent} disabled={!consentLoaded || loading} onChange={(event) => updateConsent("groq", event.target.checked)} className="mt-1 accent-[#086F73]" />
              Cho phép gửi câu hỏi đã qua bộ lọc tới Groq để hỗ trợ tìm kiếm.
            </label>
            <label className="mb-2 flex items-start gap-2 text-xs leading-5 text-slate-700">
              <input type="checkbox" checked={viettelConsent} disabled={!consentLoaded || loading} onChange={(event) => updateConsent("viettel", event.target.checked)} className="mt-1 accent-[#086F73]" />
              Cho phép gửi câu hỏi đã lọc thông tin cá nhân tới Viettel AI để tìm tài liệu phù hợp.
            </label>
            <p className="mb-2 text-xs text-slate-600">Không nhập thông tin cá nhân; bộ lọc không phát hiện được mọi trường hợp. Hai quyền là tùy chọn, dịch vụ có thể không khả dụng.</p>
            <form onSubmit={submit} className="flex gap-2">
              <input ref={inputRef} value={question} onChange={(event) => setQuestion(event.target.value)} maxLength={400} aria-label="Nhập câu hỏi cho UTH AI" placeholder="Bạn đang tìm món đồ gì?" className="min-w-0 flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73]" />
              <button type="submit" disabled={!question.trim() || loading || !consentLoaded} aria-label="Gửi câu hỏi" className="flex min-h-10 min-w-10 items-center justify-center rounded-lg bg-slate-900 text-white disabled:opacity-50"><Send size={17} /></button>
            </form>
            {loading && <p role="status" className="mt-2 text-xs text-slate-600">Đang tìm câu trả lời…</p>}
          </div>
        </section>
      )}
      <button type="button" onClick={() => { setOpen(!open); if (!open) window.setTimeout(() => inputRef.current?.focus(), 0); }} aria-expanded={open} aria-label={open ? "Đóng UTH AI" : "Mở UTH AI"} className="ml-auto flex min-h-12 min-w-12 items-center justify-center gap-2 rounded-full bg-slate-900 px-4 text-white shadow-ambient focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73]">
        {open ? <X size={18} /> : <><Image src="/images/uth-assistant-mascot.webp" alt="" width={32} height={32} className="h-8 w-8 rounded-full bg-white object-contain p-0.5"/><span className="text-sm font-semibold">UTH AI</span></>}
      </button>
    </div>
  );
}

function parseCitations(value: unknown): Citation[] {
  if (!Array.isArray(value)) return [];
  return value.slice(0, 3).flatMap((candidate: unknown) => {
    if (!candidate || typeof candidate !== "object") return [];
    const { id, title, section, excerpt, url } = candidate as Record<string, unknown>;
    if (typeof id !== "string" || typeof title !== "string" || typeof section !== "string"
      || typeof excerpt !== "string" || typeof url !== "string") return [];
    try {
      const source = new URL(url);
      if (source.origin !== "https://daotao.ut.edu.vn" || source.username || source.password) return [];
    } catch {
      return [];
    }
    return [{ id, title, section, excerpt, url }];
  });
}

function messageFor(code: string, regulationHint: unknown) {
  if (code === "REGULATION_SOURCE_MATCH") return "Mình tìm được trích dẫn từ tài liệu UTH đã xác minh bên dưới.";
  if (code === "REGULATION_INSUFFICIENT_EVIDENCE" || code === "REGULATION_SOURCE_UNAVAILABLE") {
    if (regulationHint === "TUITION_PRICE") return "Mình chưa thể xác nhận đơn giá cho câu hỏi này. Mức thu phụ thuộc năm học, khóa, chương trình và ngôn ngữ học phần nếu là hệ tiếng Anh.";
    if (regulationHint === "CREDIT_MEANING") return "Bạn muốn hỏi giá một tín chỉ hay số tiết học tương ứng?";
    if (regulationHint === "OWED_REGISTRATION") return "Mình chưa có đủ căn cứ để xác nhận việc đăng ký môn khác khi còn nợ tín chỉ. Bạn học khóa nào và có đang bị cảnh báo học tập không?";
    return "Mình chưa có nguồn UTH đủ để xác nhận câu trả lời cho câu hỏi này.";
  }
  if (code === "SEARCH_MIXED_RESULTS") return "Mình đã xử lý từng phần của câu hỏi.";
  if (code === "CONTEXT_EXPIRED") return "Ngữ cảnh đã hết hạn. Bạn hãy nêu lại chủ đề và điều kiện tìm kiếm.";
  if (code === "CLARIFY_MISSING_PRICE_UNIT") return "Bạn muốn mức giá theo nghìn hay triệu đồng?";
  if (code === "CLARIFY_INVERTED_PRICE_RANGE") return "Mức giá thấp nhất phải không vượt mức cao nhất.";
  if (code === "CLARIFY_CONFLICTING_CAMPUS") return "Bạn muốn chọn cơ sở nào?";
  if (code === "CLARIFY_MISSING_REFERENCE") return "Bạn đang nhắc đến kết quả hay chủ đề nào?";
  if (code === "SEARCH_CLARIFY" || code.endsWith("CLARIFICATION")) return "Bạn muốn tìm phòng trọ, sách, sự kiện, đồ thất lạc hay hỏi quy định UTH?";
  if (code === "SEARCH_NO_MATCH" || code === "SEARCH_PARTIAL") return "Mình chưa tìm thấy kết quả phù hợp. Bạn thử điều chỉnh điều kiện tìm kiếm nhé.";
  if (code === "SEARCH_MATCHES" || code === "SEARCH_ALTERNATIVES") return "Mình tìm thấy một số kết quả phù hợp bên dưới.";
  if (code === "OUT_OF_SCOPE") return "Mình chỉ có thể hỗ trợ các tiện ích và thông tin của UTH Connect.";
  if (code === "ASSISTANT_HELP") return "Mình có thể tìm sự kiện, chợ sách, tin đồ thất lạc và trả lời thông tin UTH đã được kiểm chứng.";
  return "Mình đã xử lý câu hỏi. Bạn có thể hỏi thêm chi tiết.";
}

function resultHref(topic: string, id: string) {
  const encodedId = encodeURIComponent(id);
  if (topic === "LOST_FOUND_SEARCH") return `/lost-found/${encodedId}`;
  if (topic === "BOOK_SEARCH") return `/books/${encodedId}`;
  if (topic === "EVENT_SEARCH") return `/events/${encodedId}`;
  if (topic === "HOUSING_SEARCH") return `/housing/${encodedId}`;
  return undefined;
}

function resultLabel(topic: string, kind: unknown) {
  if (topic === "LOST_FOUND_SEARCH") return kind === "FOUND" ? "Đã nhặt" : "Bị mất";
  if (topic === "BOOK_SEARCH") return "Sách";
  if (topic === "EVENT_SEARCH") return "Sự kiện";
  if (topic === "HOUSING_SEARCH") return "Tin trọ";
  return "Kết quả";
}
