"use client";

import { FormEvent, useEffect, useRef, useState } from "react";
import Link from "next/link";
import Image from "next/image";
import { Send, X } from "lucide-react";
import { useGetIdentity } from "@refinedev/core";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { validatedAssistantClarification } from "@/utils/studentAssistantClarification";

type Citation = { id: string; title: string; section: string; excerpt: string; url: string };
type Reply = { message: string; citations?: Citation[]; items: Array<{ id: string; title: string; kind?: string; location?: string; href?: string; label: string }>; followUps?: string[] };

export function StudentAssistantChat() {
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const [open, setOpen] = useState(false);
  const [question, setQuestion] = useState("");
  const [messages, setMessages] = useState<Array<{ role: "user" | "assistant"; text: string; items?: Reply["items"]; citations?: Citation[]; followUps?: string[] }>>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [groqConsent, setGroqConsent] = useState(false);
  const [consentLoaded, setConsentLoaded] = useState(false);
  const [context, setContext] = useState<string | undefined>();
  const inputRef = useRef<HTMLInputElement>(null);
  const activeRequest = useRef<AbortController | null>(null);

  useEffect(() => {
    activeRequest.current?.abort();
    setMessages([]);
    setContext(undefined);
    setGroqConsent(false);
    setConsentLoaded(false);
    if (user?.role !== "student") return;
    try {
      setGroqConsent(localStorage.getItem(`uth-ai-groq-consent:${user.id}`) === "yes");
    } catch {
      setGroqConsent(false);
    }
    setConsentLoaded(true);
    return () => activeRequest.current?.abort();
  }, [user?.id, user?.role, user?.studentIdVerified]);

  if (user?.role !== "student") return null;
  const userId = user.id;

  function updateConsent(enabled: boolean) {
    setGroqConsent(enabled);
    try {
      if (enabled) localStorage.setItem(`uth-ai-groq-consent:${userId}`, "yes");
      else localStorage.removeItem(`uth-ai-groq-consent:${userId}`);
    } catch {
      setGroqConsent(false);
    }
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const text = question.trim();
    if (!text || loading || !consentLoaded) return;
    setLoading(true);
    setError("");
    setMessages((current) => [...current, { role: "user", text }]);
    const controller = new AbortController();
    activeRequest.current = controller;
    try {
      const response = await fetch("/api/student/assistant", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          question: text,
          locale: "vi",
          requestId: crypto.randomUUID(),
          context,
          groqConsent,
          documentCitations: true,
          smartClarify: true,
          aiAnswer: true,
        }),
        signal: controller.signal,
      });
      if (!response.ok) throw new Error("Assistant unavailable");
      const data: Record<string, unknown> = await response.json();
      if (!data || typeof data.messageCode !== "string" || !Array.isArray(data.items)) {
        throw new Error("UTH AI trả về phản hồi chưa hợp lệ.");
      }
      setContext(typeof data.context === "string" ? data.context : undefined);
      const message = validatedAssistantClarification(data) ?? (typeof data.aiSummary === "string" ? data.aiSummary : messageFor(String(data.messageCode), data.regulationHint));
      setMessages((current) => [...current, { role: "assistant", text: message,
        items: (data.items as unknown[]).flatMap((item: unknown) => {
          if (!item || typeof item !== "object") return [];
          const row = item as Record<string, unknown>;
          const topic = typeof row.topic === "string" ? row.topic : typeof data.topic === "string" ? data.topic : "";
          return typeof row.id === "string" && typeof row.title === "string"
            ? [{ id: row.id, title: row.title, kind: typeof row.kind === "string" ? row.kind : undefined,
                location: typeof row.location === "string" ? row.location : undefined,
                href: resultHref(topic, row.id), label: resultLabel(topic, row.kind) }]
            : [];
        }), citations: parseCitations(data.citations), followUps: Array.isArray(data.followUps) ? data.followUps.filter((value): value is string => typeof value === "string") : [] }]);
      setQuestion((current) => current.trim() === text ? "" : current);
    } catch {
      if (!controller.signal.aborted) setError("Không gửi được câu hỏi. Kiểm tra kết nối rồi thử lại.");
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
            <button type="button" onClick={() => setOpen(false)} aria-label="Đóng UTH AI" className="rounded p-1 focus-visible:outline focus-visible:outline-2 focus-visible:outline-white"><X size={18} /></button>
          </header>
          <div className="flex-1 space-y-3 overflow-y-auto p-4 text-sm" aria-live="polite">
            <p className="text-slate-700">Bạn có thể hỏi về đồ thất lạc, sự kiện và thông tin UTH.</p>
            {messages.map((message, index) => <div key={`${message.role}-${index}`} className={`max-w-[90%] rounded-lg p-3 ${message.role === "assistant" ? "bg-slate-100 text-slate-800" : "ml-auto bg-slate-900 text-white"}`}><p>{message.text}</p>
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
              {message.followUps?.map((followUp) => <button key={followUp} type="button" onClick={() => setQuestion(followUp)} className="mt-2 mr-2 rounded-full bg-white px-3 py-1 text-left text-xs font-medium text-slate-800 ring-1 ring-slate-300">{followUp}</button>)}
            </div>)}
            {error && <p role="alert" className="text-red-700">{error}</p>}
          </div>
          <div className="border-t border-slate-200 p-3">
            <label className="mb-2 flex items-start gap-2 text-xs leading-5 text-slate-700">
              <input type="checkbox" checked={groqConsent} onChange={(event) => updateConsent(event.target.checked)} className="mt-1 accent-[#086F73]" />
              Cho phép gửi câu hỏi đã khử thông tin cá nhân tới Groq để cải thiện câu trả lời. Tắt nếu muốn tìm kiếm cơ bản.
            </label>
            <form onSubmit={submit} className="flex gap-2">
              <input ref={inputRef} value={question} onChange={(event) => setQuestion(event.target.value)} maxLength={400} aria-label="Nhập câu hỏi cho UTH AI" placeholder="Bạn đang tìm món đồ gì?" className="min-w-0 flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73]" />
              <button type="submit" disabled={!question.trim() || loading} aria-label="Gửi câu hỏi" className="flex min-h-10 min-w-10 items-center justify-center rounded-lg bg-slate-900 text-white disabled:opacity-50"><Send size={17} /></button>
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
  if (code === "SEARCH_CLARIFY" || code.endsWith("CLARIFICATION")) return "Bạn đang tìm món đồ bị mất hay muốn báo tin nhặt được? Mô tả thêm đặc điểm hoặc địa điểm nhé.";
  if (code === "SEARCH_NO_MATCH" || code === "SEARCH_PARTIAL") return "Mình chưa tìm thấy tin phù hợp. Thử mô tả món đồ hoặc địa điểm khác nhé.";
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
