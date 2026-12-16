"use client";

import React, { useEffect, useMemo, useState } from "react";
import Image from "next/image";
import { useRouter } from "next/navigation";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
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
  validateEventForm,
} from "@/utils/eventAdmin";
import { ArrowLeft, Send, AlertCircle, ShieldAlert } from "lucide-react";
import type { AppUserIdentity } from "@/providers/auth-provider";
import Link from "next/link";
import { canManageEvents, normalizeRole, ROLE_META } from "@/utils/roles";

export default function CreateEventPage() {
  const router = useRouter();
  const { data: user, isLoading: identityLoading } =
    useGetIdentity<AppUserIdentity>();

  const defaultRange = useMemo(() => getDefaultEventDateRange(), []);
  const minStartAt = useMemo(
    () => toLocalDateTimeValue(new Date(Date.now() + 60_000)),
    []
  );

  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [location, setLocation] = useState("");
  const [campus, setCampus] = useState("CS1");
  const [startAt, setStartAt] = useState(defaultRange.startAt);
  const [endAt, setEndAt] = useState(defaultRange.endAt);
  const [registrationDeadline, setRegistrationDeadline] = useState("");

  const handleStartAtChange = (nextStart: string) => {
    setStartAt(nextStart);
    setEndAt((prevEnd) => shiftEndAfterStart(nextStart, startAt, prevEnd));
    setRegistrationDeadline((prevDeadline) =>
      prevDeadline && nextStart && prevDeadline >= nextStart ? "" : prevDeadline
    );
  };

  const minEndAt = startAt ? addMinutesToLocalDateTime(startAt, 5) : minStartAt;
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
    return [
      { label: "Trước 1 giờ", value: addMinutesToLocalDateTime(startAt, -60) },
      {
        label: "Trước 1 ngày",
        value: addMinutesToLocalDateTime(startAt, -24 * 60),
      },
    ].filter((item) => item.value >= minStartAt);
  }, [startAt, minStartAt]);
  const [maxParticipants, setMaxParticipants] = useState<number>(100);
  const [bannerUrl, setBannerUrl] = useState("");
  const [bannerFile, setBannerFile] = useState<File | null>(null);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [createdEventId, setCreatedEventId] = useState<string | null>(null);

  const [bannerPreview, setBannerPreview] = useState("");

  useEffect(() => {
    if (!bannerFile) {
      setBannerPreview(bannerUrl);
      return;
    }
    const objectUrl = URL.createObjectURL(bannerFile);
    setBannerPreview(objectUrl);
    return () => URL.revokeObjectURL(objectUrl);
  }, [bannerFile, bannerUrl]);

  const role = normalizeRole(user?.role);
  const canCreate = Boolean(user) && canManageEvents(role);

  useEffect(() => {
    if (!identityLoading && user && !canCreate) {
      router.replace("/");
    }
  }, [identityLoading, user, canCreate, router]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);

    if (!canCreate) {
      setErrorMsg(
        "Bạn không có quyền tạo sự kiện (Chỉ Ban tổ chức và Quản trị viên)."
      );
      return;
    }

    const values = {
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
    const validationError = validateEventForm(
      { ...values, bannerUrl: bannerFile ? "pending" : bannerUrl },
      { requireFutureStart: true, requireBanner: true }
    );
    if (validationError) {
      setErrorMsg(validationError);
      return;
    }

    setLoading(true);

    let resolvedBanner = bannerUrl;
    if (bannerFile) {
      if (!user?.id) {
        setLoading(false);
        setErrorMsg("Vui lòng đăng nhập lại để tải ảnh bìa.");
        return;
      }
      try {
        resolvedBanner = await uploadEventBanner(bannerFile, user.id);
        setBannerUrl(resolvedBanner);
        setBannerFile(null);
      } catch (uploadError) {
        setLoading(false);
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
        mode: "create",
        eventId: createdEventId,
        values: { ...values, bannerUrl: resolvedBanner },
        publish: true,
      }
    );

    setLoading(false);
    if (eventId) setCreatedEventId(eventId);

    if (error) {
      setErrorMsg(error);
      return;
    }
    router.push("/events");
  };

  if (identityLoading) {
    return (
      <PortalLayout>
        <div className="max-w-2xl mx-auto">
          <div className="bg-white rounded-xl p-6 shadow-subtle">
            <p className="text-xs font-semibold text-slate-500 tracking-wider uppercase animate-pulse">
              Đang kiểm tra quyền truy cập...
            </p>
          </div>
        </div>
      </PortalLayout>
    );
  }

  if (!canCreate) {
    return (
      <PortalLayout>
        <div className="max-w-2xl mx-auto">
          <Link
            href="/events"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 hover:text-slate-900 mb-4 transition"
          >
            <ArrowLeft className="w-3.5 h-3.5 stroke-[1.75]" />
            <span>Quay lại sự kiện</span>
          </Link>

          <div className="bg-white rounded-xl p-6 shadow-subtle space-y-4">
            <div className="flex items-start gap-3">
              <ShieldAlert className="w-5 h-5 text-slate-600 stroke-[1.5] shrink-0 mt-0.5" />
              <div className="space-y-1">
                <h1 className="text-base font-bold text-slate-900 tracking-tight">
                  Không có quyền tổ chức sự kiện
                </h1>
                <p className="text-xs text-slate-600 leading-relaxed">
                  {user ? (
                    <>
                      Tài khoản hiện tại đang ở vai trò{" "}
                      <span className="font-semibold text-slate-900">
                        {ROLE_META[role].shortLabel}
                      </span>
                      , nên không được phép tạo sự kiện mới. Chức năng này chỉ dành cho Ban tổ chức sự kiện và Quản trị viên.
                    </>
                  ) : (
                    "Bạn cần đăng nhập bằng tài khoản Ban tổ chức sự kiện hoặc Quản trị viên để truy cập trang này."
                  )}
                </p>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2.5 pt-1">
              <Link
                href="/events"
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-slate-900 text-white text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98]"
              >
                <ArrowLeft className="w-3.5 h-3.5 stroke-[1.75]" />
                <span>Danh sách sự kiện</span>
              </Link>
              <Link
                href="/"
                className="px-3.5 py-2 rounded-lg bg-[#F1F5F9] text-xs font-semibold text-slate-700 hover:bg-[#E2E8F0] transition active:scale-[0.98]"
              >
                Về trang chủ
              </Link>
            </div>
          </div>
        </div>
      </PortalLayout>
    );
  }

  return (
    <PortalLayout>
      <div className="max-w-2xl mx-auto">
        <Link
          href="/events"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 hover:text-slate-900 mb-4 transition"
        >
          <ArrowLeft className="w-3.5 h-3.5" />
          <span>Quay lại sự kiện</span>
        </Link>

        <div className="bg-white rounded-xl p-6 shadow-subtle">
          <div className="mb-5">
            <h1 className="text-base font-bold text-slate-900 tracking-tight">
              Tổ Chức Sự Kiện Mới
            </h1>
            <p className="text-xs text-slate-500 mt-0.5">
              Thiết lập thông tin sự kiện Đoàn - Hội, hội thảo và số lượng tham gia
            </p>
          </div>

          {errorMsg && (
            <div className="p-3 mb-4 rounded-lg bg-red-50 text-red-700 text-xs flex items-start gap-2">
              <AlertCircle className="w-4 h-4 text-red-600 shrink-0 mt-0.5" />
              <span>{errorMsg}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div>
              <label
                htmlFor="create-event-banner"
                className="block text-[11px] font-semibold text-slate-700 mb-1"
              >
                Ảnh bìa sự kiện *
              </label>
              <input
                id="create-event-banner"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                onChange={(e) => setBannerFile(e.target.files?.[0] ?? null)}
                className="block w-full text-xs text-slate-600 file:mr-3 file:rounded-lg file:border-0 file:bg-slate-900 file:px-3 file:py-1.5 file:text-xs file:font-semibold file:text-white hover:file:bg-slate-800"
              />
              <p className="mt-1 text-[11px] text-slate-400">
                Ảnh được nén WebP, tối đa 150KB. Bắt buộc trước khi xuất bản.
              </p>
              {bannerPreview && (
                <div className="relative mt-2 h-32 w-full rounded-lg overflow-hidden">
                  <Image
                    src={bannerPreview}
                    alt="Ảnh bìa sự kiện"
                    fill
                    sizes="(max-width: 672px) 100vw, 672px"
                    unoptimized
                    className="object-cover"
                  />
                </div>
              )}
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-slate-700 mb-1">
                Tên sự kiện *
              </label>
              <input
                type="text"
                required
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="vd: Hội nghị Nghiên cứu Khoa học Sinh viên UTH 2026"
                className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
              />
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              <div>
                <label className="block text-[11px] font-semibold text-slate-700 mb-1">
                  Cơ sở tổ chức
                </label>
                <select
                  value={campus}
                  onChange={(e) => setCampus(e.target.value)}
                  className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
                >
                  <option value="CS1">Cơ sở 1 (Bình Thạnh)</option>
                  <option value="CS2">Cơ sở 2 (An Khánh)</option>
                  <option value="CS3">Cơ sở 3 (Quận 12)</option>
                </select>
              </div>

              <div>
                <label className="block text-[11px] font-semibold text-slate-700 mb-1">
                  Địa điểm cụ thể *
                </label>
                <input
                  type="text"
                  required
                  value={location}
                  onChange={(e) => setLocation(e.target.value)}
                  placeholder="vd: Hội trường A, Khu E CS1"
                  className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              <EventDateTimeField
                id="create-event-start"
                label="Thời gian bắt đầu *"
                value={startAt}
                onChange={handleStartAtChange}
                min={minStartAt}
                disabled={loading}
                align="left"
              />

              <EventDateTimeField
                id="create-event-end"
                label="Thời gian kết thúc *"
                value={endAt}
                onChange={setEndAt}
                min={minEndAt}
                disabled={loading}
                align="right"
                quickActions={endQuickActions}
              />
            </div>

            <EventDateTimeField
              id="create-event-deadline"
              label="Hạn đăng ký (để trống = đăng ký đến khi sự kiện bắt đầu)"
              value={registrationDeadline}
              onChange={setRegistrationDeadline}
              min={minStartAt}
              max={maxDeadlineAt}
              allowClear
              disabled={loading}
              placeholder="Không giới hạn (đến lúc bắt đầu)"
              quickActions={deadlineQuickActions}
              helperText="Sinh viên chỉ đăng ký được trước mốc này; phải sớm hơn giờ bắt đầu."
            />

            <div>
              <label className="block text-[11px] font-semibold text-slate-700 mb-1">
                Số lượng người tối đa (0 = Không giới hạn)
              </label>
              <input
                type="number"
                min={0}
                value={maxParticipants}
                onChange={(e) => setMaxParticipants(Number(e.target.value))}
                className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition tabular-nums"
              />
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-slate-700 mb-1">
                Mô tả chi tiết sự kiện
              </label>
              <textarea
                rows={4}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Mô tả quyền lợi, diễn giả, lưu ý tham gia..."
                className="w-full px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
              />
            </div>

            <div className="pt-3 flex items-center justify-end gap-2.5">
              <Link
                href="/events"
                className="px-3.5 py-2 rounded-lg text-xs font-semibold text-slate-600 hover:bg-slate-100 transition"
              >
                Hủy bỏ
              </Link>
              <button
                type="submit"
                disabled={loading || !canCreate}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-slate-900 text-white text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98] disabled:opacity-50"
              >
                <Send className="w-3.5 h-3.5" />
                <span>{loading ? "Đang xuất bản..." : "Xuất bản sự kiện"}</span>
              </button>
            </div>
          </form>
        </div>
      </div>
    </PortalLayout>
  );
}
