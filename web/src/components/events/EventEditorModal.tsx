"use client";

import React, { useEffect, useMemo, useState } from "react";
import Image from "next/image";
import { useGetIdentity } from "@refinedev/core";
import { AlertCircle, Save, Send, X } from "lucide-react";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { uploadEventBanner } from "@/utils/eventImages";
import { EventDateTimeField } from "@/components/events/EventDateTimeField";
import {
  addMinutesToLocalDateTime,
  getDefaultEventDateRange,
  shiftEndAfterStart,
  toLocalDateTimeValue,
} from "@/utils/eventDateTime";
import {
  persistEvent,
  resolveInitialEventCampus,
  validateEventForm,
  type EventFormValues,
} from "@/utils/eventAdmin";
import type { AppUserIdentity } from "@/providers/auth-provider";

export interface AdminEventLike {
  id: string;
  title: string;
  description: string | null;
  location: string | null;
  campus: string | null;
  start_at: string;
  end_at: string;
  registration_deadline?: string | null;
  max_participants: number;
  current_registered?: number;
  status: string;
  organizer_name?: string | null;
  points?: number;
  banner_url?: string | null;
}

interface EventEditorModalProps {
  mode: "create" | "edit";
  event?: AdminEventLike;
  onClose: () => void;
  onSaved: (eventId: string | null) => void;
}

function toDateTimeLocal(iso: string): string {
  return toLocalDateTimeValue(new Date(iso));
}

export const EventEditorModal: React.FC<EventEditorModalProps> = ({
  mode,
  event,
  onClose,
  onSaved,
}) => {
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const defaultRange = useMemo(() => getDefaultEventDateRange(), []);
  const minFutureDateTime = useMemo(
    () => toLocalDateTimeValue(new Date(Date.now() + 60_000)),
    []
  );
  const enforceFutureStart = mode === "create" || event?.status === "DRAFT";
  const minStartAt = enforceFutureStart ? minFutureDateTime : undefined;
  const [title, setTitle] = useState(event?.title ?? "");
  const [description, setDescription] = useState(event?.description ?? "");
  const [location, setLocation] = useState(event?.location ?? "");
  const initialCampus = useMemo(
    () => resolveInitialEventCampus(mode, event?.campus),
    [mode, event?.campus]
  );
  const [campus, setCampus] = useState<string>(() =>
    resolveInitialEventCampus(mode, event?.campus)
  );
  const preservedCampus =
    mode === "edit" &&
    initialCampus.length > 0 &&
    initialCampus !== "CS1" &&
    initialCampus !== "CS2" &&
    initialCampus !== "CS3"
      ? initialCampus
      : null;
  const [startAt, setStartAt] = useState(
    event ? toDateTimeLocal(event.start_at) : defaultRange.startAt
  );
  const [endAt, setEndAt] = useState(
    event ? toDateTimeLocal(event.end_at) : defaultRange.endAt
  );
  const [registrationDeadline, setRegistrationDeadline] = useState(
    event?.registration_deadline
      ? toDateTimeLocal(event.registration_deadline)
      : ""
  );

  const handleStartAtChange = (nextStart: string) => {
    setStartAt(nextStart);
    setEndAt((prevEnd) => shiftEndAfterStart(nextStart, startAt, prevEnd));
    setRegistrationDeadline((prevDeadline) =>
      prevDeadline && nextStart && prevDeadline >= nextStart ? "" : prevDeadline
    );
  };

  const minEndAt = startAt
    ? addMinutesToLocalDateTime(startAt, 5)
    : minStartAt;
  const maxDeadlineAt = startAt
    ? addMinutesToLocalDateTime(startAt, -1)
    : undefined;

  const endQuickActions = useMemo(() => {
    if (!startAt) return [];
    return [
      { label: "+1 giờ", value: addMinutesToLocalDateTime(startAt, 60) },
      { label: "+2 giờ", value: addMinutesToLocalDateTime(startAt, 120) },
      { label: "+3 giờ", value: addMinutesToLocalDateTime(startAt, 180) },
    ];
  }, [startAt]);

  const deadlineQuickActions = useMemo(() => {
    if (!startAt) return [];
    const candidates = [
      { label: "Trước 1 giờ", value: addMinutesToLocalDateTime(startAt, -60) },
      {
        label: "Trước 1 ngày",
        value: addMinutesToLocalDateTime(startAt, -24 * 60),
      },
    ];
    return minStartAt
      ? candidates.filter((item) => item.value >= minStartAt)
      : candidates;
  }, [startAt, minStartAt]);
  const [maxParticipants, setMaxParticipants] = useState(
    event?.max_participants ?? 100
  );
  const [saving, setSaving] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [createdEventId, setCreatedEventId] = useState<string | null>(null);
  const [bannerUrl, setBannerUrl] = useState(event?.banner_url ?? "");
  const [bannerFile, setBannerFile] = useState<File | null>(null);

  const [bannerPreview, setBannerPreview] = useState(event?.banner_url ?? "");

  useEffect(() => {
    if (!bannerFile) {
      setBannerPreview(bannerUrl);
      return;
    }
    const objectUrl = URL.createObjectURL(bannerFile);
    setBannerPreview(objectUrl);
    return () => URL.revokeObjectURL(objectUrl);
  }, [bannerFile, bannerUrl]);

  const values: EventFormValues = {
    title,
    description,
    location,
    campus,
    startAt,
    endAt,
    maxParticipants,
    bannerUrl,
    registrationDeadline,
  };

  const submit = async (publish: boolean) => {
    setErrorMsg(null);
    const validationError = validateEventForm(
      { ...values, bannerUrl: bannerFile ? "pending" : bannerUrl },
      {
        // create_event bắt buộc start_at tương lai cho cả nháp lẫn xuất bản.
        requireFutureStart: mode === "create" || publish,
        requireBanner: publish,
      }
    );
    if (validationError) {
      setErrorMsg(validationError);
      return;
    }

    setSaving(true);

    let resolvedBanner = bannerUrl;
    if (bannerFile) {
      if (!user?.id) {
        setSaving(false);
        setErrorMsg("Vui lòng đăng nhập lại để tải ảnh bìa.");
        return;
      }
      try {
        resolvedBanner = await uploadEventBanner(bannerFile, user.id);
        setBannerUrl(resolvedBanner);
        setBannerFile(null);
      } catch (uploadError) {
        setSaving(false);
        setErrorMsg(
          uploadError instanceof Error
            ? uploadError.message
            : "Không thể tải ảnh bìa lên máy chủ."
        );
        return;
      }
    }

    const { eventId, error } = await persistEvent(
      async (fn, args) => {
        const { data, error: rpcError } = await supabaseBrowserClient.rpc(
          fn,
          args
        );
        return { data, error: rpcError };
      },
      {
        mode,
        eventId: mode === "edit" ? event?.id ?? null : createdEventId,
        values: { ...values, bannerUrl: resolvedBanner },
        publish,
      }
    );

    setSaving(false);
    if (eventId && mode === "create") setCreatedEventId(eventId);

    if (error) {
      setErrorMsg(error);
      if (eventId) onSaved(eventId);
      return;
    }

    onSaved(eventId);
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 backdrop-blur-sm p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="event-editor-title"
    >
      <div className="w-full max-w-xl bg-white rounded-xl shadow-ambient max-h-[90vh] flex flex-col overflow-hidden">
        <div className="shrink-0 px-5 sm:px-6 pt-5 pb-4 bg-white flex items-start justify-between gap-3">
          <div>
            <h2
              id="event-editor-title"
              className="text-base font-bold text-slate-900 tracking-tight"
            >
              {mode === "edit" ? "Chỉnh sửa sự kiện" : "Tổ chức sự kiện mới"}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              {mode === "edit"
                ? "Cập nhật thông tin sự kiện. Trạng thái hiện tại được giữ nguyên."
                : "Lưu nháp để hoàn thiện sau, hoặc xuất bản ngay cho sinh viên."}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={saving}
            aria-label="Đóng"
            className="h-8 w-8 rounded-lg flex items-center justify-center text-slate-500 hover:bg-slate-100 hover:text-slate-900 transition shrink-0 disabled:opacity-50 disabled:pointer-events-none"
          >
            <X className="w-4 h-4 stroke-[1.75]" />
          </button>
        </div>

        <div className="flex-1 min-h-0 overflow-y-auto px-5 sm:px-6 pb-5">
          {errorMsg && (
            <div className="p-3 mb-4 rounded-lg bg-red-50 text-red-700 text-xs flex items-start gap-2">
              <AlertCircle className="w-4 h-4 text-red-600 shrink-0 mt-0.5" />
              <span>{errorMsg}</span>
            </div>
          )}

          {mode === "edit" && event?.organizer_name && (
            <div className="mb-4 text-[11px] text-slate-500">
              Người tổ chức:{" "}
              <span className="font-semibold text-slate-700">
                {event.organizer_name}
              </span>
            </div>
          )}

          <fieldset
            disabled={saving}
            className="space-y-4 min-w-0 border-0 p-0 m-0"
          >
          <div>
            <label
              htmlFor="event-banner"
              className="block text-[11px] font-semibold text-slate-700 mb-1"
            >
              Ảnh bìa sự kiện
            </label>
            <input
              id="event-banner"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              onChange={(e) => setBannerFile(e.target.files?.[0] ?? null)}
              className="block w-full text-xs text-slate-600 file:mr-3 file:rounded-lg file:border-0 file:bg-slate-900 file:px-3 file:py-1.5 file:text-xs file:font-semibold file:text-white hover:file:bg-slate-800"
            />
            <p className="mt-1 text-[11px] text-slate-400">
              Bắt buộc khi xuất bản. Ảnh được nén WebP, tối đa 150KB.
            </p>
            {bannerPreview && (
              <div className="relative mt-2 h-32 w-full rounded-lg overflow-hidden">
                <Image
                  src={bannerPreview}
                  alt="Ảnh bìa sự kiện"
                  fill
                  sizes="(max-width: 576px) 100vw, 576px"
                  unoptimized
                  className="object-cover"
                />
              </div>
            )}
          </div>

          <div>
            <label
              htmlFor="event-title"
              className="block text-[11px] font-semibold text-slate-700 mb-1"
            >
              Tên sự kiện *
            </label>
            <input
              id="event-title"
              type="text"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="vd: Hội nghị Nghiên cứu Khoa học Sinh viên UTH 2026"
              className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
            />
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            <div>
              <label
                htmlFor="event-campus"
                className="block text-[11px] font-semibold text-slate-700 mb-1"
              >
                Cơ sở tổ chức
              </label>
              <select
                id="event-campus"
                value={campus}
                onChange={(e) => setCampus(e.target.value)}
                className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
              >
                {mode === "edit" && initialCampus === "" && (
                  <option value="" disabled>
                    Chọn cơ sở tổ chức...
                  </option>
                )}
                {preservedCampus && (
                  <option value={preservedCampus}>
                    {preservedCampus} (giữ nguyên)
                  </option>
                )}
                <option value="CS1">Cơ sở 1 (Bình Thạnh)</option>
                <option value="CS2">Cơ sở 2 (An Khánh)</option>
                <option value="CS3">Cơ sở 3 (Quận 12)</option>
              </select>
            </div>

            <div>
              <label
                htmlFor="event-location"
                className="block text-[11px] font-semibold text-slate-700 mb-1"
              >
                Địa điểm cụ thể *
              </label>
              <input
                id="event-location"
                type="text"
                value={location}
                onChange={(e) => setLocation(e.target.value)}
                placeholder="vd: Hội trường A, Khu E CS1"
                className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            <EventDateTimeField
              id="event-start"
              label="Thời gian bắt đầu *"
              value={startAt}
              onChange={handleStartAtChange}
              min={minStartAt}
              disabled={saving}
              align="left"
            />

            <EventDateTimeField
              id="event-end"
              label="Thời gian kết thúc *"
              value={endAt}
              onChange={setEndAt}
              min={minEndAt}
              disabled={saving}
              align="right"
              quickActions={endQuickActions}
            />
          </div>

          <EventDateTimeField
            id="event-registration-deadline"
            label="Hạn đăng ký (để trống = đến khi sự kiện bắt đầu)"
            value={registrationDeadline}
            onChange={setRegistrationDeadline}
            min={minStartAt}
            max={maxDeadlineAt}
            allowClear
            disabled={saving}
            placeholder="Không giới hạn (đến lúc bắt đầu)"
            quickActions={deadlineQuickActions}
            helperText="Phải sớm hơn giờ bắt đầu. Sau mốc này sinh viên không thể đăng ký."
          />

          <div>
            <label
              htmlFor="event-capacity"
              className="block text-[11px] font-semibold text-slate-700 mb-1"
            >
              Số lượng người tối đa (0 = Không giới hạn)
            </label>
            <input
              id="event-capacity"
              type="number"
              min={0}
              value={maxParticipants}
              onChange={(e) => setMaxParticipants(Number(e.target.value))}
              className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition tabular-nums"
            />
          </div>

          <div>
            <label
              htmlFor="event-description"
              className="block text-[11px] font-semibold text-slate-700 mb-1"
            >
              Mô tả chi tiết sự kiện
            </label>
            <textarea
              id="event-description"
              rows={4}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Mô tả quyền lợi, diễn giả, lưu ý tham gia..."
              className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
            />
          </div>
        </fieldset>
        </div>

        <div className="shrink-0 px-5 sm:px-6 py-4 bg-[#F8FAFC] flex flex-wrap items-center justify-end gap-2.5">
          <button
            type="button"
            onClick={onClose}
            disabled={saving}
            className="px-3.5 py-2 rounded-lg text-xs font-semibold text-slate-600 hover:bg-slate-100 transition disabled:opacity-50 disabled:pointer-events-none"
          >
            Hủy bỏ
          </button>

          {mode === "create" && (
            <button
              type="button"
              onClick={() => submit(false)}
              disabled={saving}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-xs font-semibold transition active:scale-[0.98] disabled:opacity-50"
            >
              <Save className="w-3.5 h-3.5 stroke-[1.75]" />
              <span>Lưu nháp</span>
            </button>
          )}

          <button
            type="button"
            onClick={() => submit(mode === "create")}
            disabled={saving}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-slate-900 text-white text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98] disabled:opacity-50"
          >
            <Send className="w-3.5 h-3.5" />
            <span>
              {saving
                ? "Đang lưu..."
                : mode === "edit"
                ? "Lưu thay đổi"
                : "Xuất bản"}
            </span>
          </button>
        </div>
      </div>
    </div>
  );
};
