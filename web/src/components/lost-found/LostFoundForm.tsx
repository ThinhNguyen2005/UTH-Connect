"use client";

import { useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { createLostFoundItem, updateLostFoundItem } from "@/features/lost-found/queries";
import { LOST_FOUND_CATEGORIES, type LostFoundItem, type LostFoundKind } from "@/types/lostFound";
import { LOST_FOUND_CATEGORY_LABEL } from "@/types/lostFound";
import { isLostFoundImage, isValidLostFoundImageUrl, validateLostFoundDraft, type LostFoundDraft } from "@/utils/lostFound";
import { supabaseBrowserClient } from "@/utils/supabase-client";

export function LostFoundForm({ userId, initialItem, admin = false }: { userId: string; initialItem?: LostFoundItem; admin?: boolean }) {
  const router = useRouter();
  const inFlight = useRef(false);
  const [kind, setKind] = useState<LostFoundKind>(initialItem?.kind ?? "LOST");
  const [title, setTitle] = useState(initialItem?.title ?? "");
  const [description, setDescription] = useState(initialItem?.description ?? "");
  const [category, setCategory] = useState(initialItem?.category === "ALL" ? "OTHER" : initialItem?.category ?? "OTHER");
  const [location, setLocation] = useState(initialItem?.location ?? "");
  const [date, setDate] = useState(toInputDate(initialItem?.date ?? ""));
  const [contactName, setContactName] = useState(initialItem?.contact_name ?? "");
  const [contactPhone, setContactPhone] = useState(initialItem?.contact_phone ?? "");
  const [file, setFile] = useState<File | null>(null);
  const [removeImage, setRemoveImage] = useState(false);
  const [preview, setPreview] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [attempted, setAttempted] = useState(false);
  const draft: LostFoundDraft = { title, description, kind, category, location, date, contact_name: contactName, contact_phone: contactPhone };
  const fieldErrors = {
    title: !title.trim() ? "Nhập tên món đồ." : title.trim().length > 200 ? "Tên món đồ tối đa 200 ký tự." : "",
    location: !location.trim() ? "Nhập địa điểm." : location.trim().length > 250 ? "Địa điểm tối đa 250 ký tự." : "",
    date: !/^\d{4}-\d{2}-\d{2}$/.test(date) || Number.isNaN(new Date(`${date}T00:00:00Z`).getTime()) ? "Chọn ngày hợp lệ." : "",
    contactPhone: contactPhone.trim().length < 9 || contactPhone.trim().length > 20 ? "Số điện thoại cần từ 9 đến 20 ký tự." : "",
  };
  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);

  function onFileChange(next: File | null) {
    if (next && !isLostFoundImage(next)) { setError("Ảnh phải là JPG, PNG hoặc WebP và không quá 5 MB."); return; }
    if (preview) URL.revokeObjectURL(preview);
    setFile(next);
    setPreview(next ? URL.createObjectURL(next) : null);
    setError(null);
  }

  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (inFlight.current) return;
    setAttempted(true);
    const validation = validateLostFoundDraft(draft);
    if (validation) { setError(validation); return; }
    inFlight.current = true; setBusy(true); setError(null);
    try {
      const item = initialItem
        ? await updateLostFoundItem(supabaseBrowserClient, userId, initialItem.id, draft, file, removeImage, { admin })
        : await createLostFoundItem(supabaseBrowserClient, userId, draft, file);
      router.replace(`/lost-found/${item.id}`);
      router.refresh();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Không thể lưu tin. Vui lòng thử lại.");
      inFlight.current = false; setBusy(false);
    }
  }

  return <PortalLayout><main className="mx-auto max-w-2xl"><a href={initialItem ? `/lost-found/${initialItem.id}` : "/lost-found"} className="inline-flex min-h-11 items-center text-sm font-semibold text-[#086F73] underline">← Quay lại</a><h1 className="mt-3 text-2xl font-bold text-slate-900">{initialItem ? "Sửa tin đồ thất lạc" : "Đăng tin đồ thất lạc"}</h1><p className="mt-1 text-sm text-slate-600">Chỉ chia sẻ thông tin cần thiết. Số điện thoại sẽ hiển thị cho người dùng đã đăng nhập.</p>
    <form onSubmit={submit} className="mt-5 space-y-4 rounded-xl bg-white p-5 ring-1 ring-slate-200">
      {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      <div className="grid gap-4 sm:grid-cols-2"><label className="text-sm font-medium">Loại tin<select value={kind} onChange={(e) => setKind(e.target.value as LostFoundKind)} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3"><option value="LOST">Bị mất</option><option value="FOUND">Đã nhặt được</option></select></label><label className="text-sm font-medium">Danh mục<select value={category} onChange={(e) => setCategory(e.target.value as typeof category)} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3">{LOST_FOUND_CATEGORIES.map((value) => <option key={value} value={value}>{LOST_FOUND_CATEGORY_LABEL[value]}</option>)}</select></label></div>
      <label className="block text-sm font-medium">Tên món đồ<span aria-hidden="true"> *</span><input required maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} aria-invalid={attempted && Boolean(fieldErrors.title)} aria-describedby={attempted && fieldErrors.title ? "lf-title-error" : undefined} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 px-3" />{attempted && fieldErrors.title && <span id="lf-title-error" className="mt-1 block text-sm text-red-700">{fieldErrors.title}</span>}</label>
      <label className="block text-sm font-medium">Mô tả<textarea maxLength={4000} rows={4} value={description} onChange={(e) => setDescription(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 p-3" /></label>
      <div className="grid gap-4 sm:grid-cols-2"><label className="text-sm font-medium">Địa điểm<span aria-hidden="true"> *</span><input required maxLength={250} value={location} onChange={(e) => setLocation(e.target.value)} placeholder="Ví dụ: sảnh cơ sở 1" aria-invalid={attempted && Boolean(fieldErrors.location)} aria-describedby={attempted && fieldErrors.location ? "lf-location-error" : undefined} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 px-3" />{attempted && fieldErrors.location && <span id="lf-location-error" className="mt-1 block text-sm text-red-700">{fieldErrors.location}</span>}</label><label className="text-sm font-medium">Ngày xảy ra<span aria-hidden="true"> *</span><input type="date" required value={date} onChange={(e) => setDate(e.target.value)} aria-invalid={attempted && Boolean(fieldErrors.date)} aria-describedby={attempted && fieldErrors.date ? "lf-date-error" : undefined} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 px-3" />{attempted && fieldErrors.date && <span id="lf-date-error" className="mt-1 block text-sm text-red-700">{fieldErrors.date}</span>}</label></div>
      <div className="grid gap-4 sm:grid-cols-2"><label className="text-sm font-medium">Tên liên hệ<span aria-hidden="true"> *</span><input required maxLength={120} value={contactName} onChange={(e) => setContactName(e.target.value)} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 px-3" /></label><label className="text-sm font-medium">Số điện thoại<span aria-hidden="true"> *</span><input type="tel" required maxLength={20} value={contactPhone} onChange={(e) => setContactPhone(e.target.value)} aria-invalid={attempted && Boolean(fieldErrors.contactPhone)} aria-describedby={attempted && fieldErrors.contactPhone ? "lf-phone-error" : undefined} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 px-3" />{attempted && fieldErrors.contactPhone && <span id="lf-phone-error" className="mt-1 block text-sm text-red-700">{fieldErrors.contactPhone}</span>}</label></div>
      <div><label className="block text-sm font-medium" htmlFor="lost-found-image">Ảnh minh họa (JPG, PNG hoặc WebP, tối đa 5 MB)</label><input id="lost-found-image" type="file" accept="image/jpeg,image/png,image/webp" onChange={(e) => onFileChange(e.target.files?.[0] ?? null)} className="mt-2 block min-h-11 w-full text-sm file:mr-3 file:min-h-11 file:rounded-lg file:border-0 file:bg-slate-100 file:px-3"/>{preview && <img src={preview} alt="Xem trước ảnh đã chọn" className="mt-3 max-h-56 rounded-lg object-contain"/>}{initialItem?.image_url && !preview && isValidLostFoundImageUrl(initialItem.image_url, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "") && <><img src={initialItem.image_url} alt={`Ảnh ${initialItem.title}`} className="mt-3 max-h-56 rounded-lg object-contain"/><label className="mt-2 flex min-h-11 items-center gap-2 text-sm"><input type="checkbox" checked={removeImage} onChange={(e) => setRemoveImage(e.target.checked)}/>Xóa ảnh hiện tại</label></>}</div>
      <div className="flex flex-wrap justify-end gap-3 border-t border-slate-100 pt-4"><a href={initialItem ? `/lost-found/${initialItem.id}` : "/lost-found"} className="inline-flex min-h-11 items-center px-4 text-sm font-semibold text-slate-700 underline">Hủy</a><button type="submit" disabled={busy} className="min-h-11 rounded-lg bg-[#086F73] px-5 text-sm font-semibold text-white disabled:opacity-60">{busy ? "Đang lưu…" : initialItem ? "Lưu thay đổi" : "Đăng tin"}</button></div>
    </form></main></PortalLayout>;
}

function toInputDate(value: string): string {
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return value;
  const match = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(value);
  return match ? `${match[3]}-${match[2].padStart(2, "0")}-${match[1].padStart(2, "0")}` : "";
}
