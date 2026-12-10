"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import Image from "next/image";
import { Bell, FileDown, X } from "lucide-react";
import { announcementLead, webMediaUrl } from "@/utils/announcement-display";

export function AnnouncementThumbnail({ url }: { url?: string | null }) {
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  const src = webMediaUrl(url);
  return (
    <div className="relative grid h-16 w-20 shrink-0 place-items-center overflow-hidden rounded-lg bg-[#EDF4F5]">
      {src && failedUrl !== src
        ? <Image src={src} alt="" fill sizes="80px" unoptimized className="object-cover" onError={() => setFailedUrl(src)} />
        : <Bell aria-hidden="true" className="h-5 w-5 text-slate-500" />}
    </div>
  );
}

export function AnnouncementDialog({ children, title, onClose, wide = false }: {
  children: ReactNode;
  title: string;
  onClose: () => void;
  wide?: boolean;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const dialog = ref.current;
    dialog?.showModal();
    return () => { dialog?.close(); };
  }, []);
  return (
    <dialog
      ref={ref}
      aria-label={title}
      onCancel={(event) => { event.preventDefault(); onClose(); }}
      className={"max-h-[90dvh] w-[calc(100%_-_2rem)] rounded-2xl bg-white p-5 text-slate-900 backdrop:bg-slate-950/50 "
        + (wide ? "max-w-5xl" : "max-w-md")}
    >
      <div className="mb-4 flex items-center justify-between gap-3">
        <h2 className="font-semibold">{title}</h2>
        <button type="button" onClick={onClose} aria-label="Đóng" className="rounded-lg p-2 hover:bg-slate-100">
          <X aria-hidden="true" className="h-5 w-5" />
        </button>
      </div>
      {children}
    </dialog>
  );
}

export function AnnouncementCover({ url, title }: { url?: string | null; title: string }) {
  const [open, setOpen] = useState(false);
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  const src = webMediaUrl(url);
  if (!src) return null;
  if (failedUrl === src) return <p className="text-sm text-slate-600">Không tải được ảnh bìa.</p>;
  return (
    <>
      <button type="button" aria-label="Xem ảnh bìa toàn màn hình" onClick={() => setOpen(true)}
        className="relative block h-[clamp(10rem,45vw,24rem)] w-full overflow-hidden rounded-xl bg-[#EDF4F5]">
        <Image src={src} alt={title} fill sizes="(max-width: 640px) 100vw, 900px" unoptimized
          className="object-contain" onError={() => setFailedUrl(src)} />
      </button>
      {open && (
        <AnnouncementDialog title={title} onClose={() => setOpen(false)} wide>
          <div className="relative h-[min(68dvh,44rem)] w-full">
            <Image src={src} alt={title} fill sizes="100vw" unoptimized className="object-contain" />
          </div>
        </AnnouncementDialog>
      )}
    </>
  );
}

export function AnnouncementBody({ title, summary, content, coverUrl, attachmentUrl }: {
  title: string;
  summary?: string | null;
  content?: string | null;
  coverUrl?: string | null;
  attachmentUrl?: string | null;
}) {
  const lead = announcementLead(summary ?? "", content ?? "");
  const attachment = webMediaUrl(attachmentUrl);
  return (
    <div className="space-y-4">
      <AnnouncementCover url={coverUrl} title={title} />
      {lead && <p className="whitespace-pre-wrap break-words text-sm font-medium text-slate-900">{lead}</p>}
      {content && <p className="whitespace-pre-wrap break-words text-sm leading-relaxed text-slate-700">{content}</p>}
      {attachment && (
        <a href={attachment} target="_blank" rel="noopener noreferrer"
          className="inline-flex items-center gap-2 rounded-lg bg-[#EDF4F5] px-3 py-2 text-sm font-medium text-[#086F73]">
          <FileDown aria-hidden="true" className="h-4 w-4" /> Mở tệp đính kèm
        </a>
      )}
    </div>
  );
}
