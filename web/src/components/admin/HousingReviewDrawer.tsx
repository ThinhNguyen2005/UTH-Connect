"use client";

import React, { useState } from "react";
import type { HousingModerationItem } from "@/types/housing";
import { isReferencePoint } from "@/utils/campusReference";
import {
  HOUSING_AMENITY_LABELS,
  HOUSING_CAMPUS_LABELS,
  HOUSING_GENDER_LABELS,
  HOUSING_TYPE_LABELS,
} from "@/utils/campuses";
import { getSafeHttpsImages, resolveHousingZaloUrl } from "@/utils/zaloUrl";
import { ModerationTriagePanel } from "@/features/moderation-triage/components/ModerationTriagePanel";
import type { ModerationTriageResult } from "@/features/moderation-triage/model";
import type { SessionEpoch } from "@/utils/sessionCacheCoordinator";

export type HousingModerationAction = "approve" | "reject" | "hide" | "delete";
export type HousingReportEntry = { reason: string; created_at: string };

const STATUS_LABEL: Record<string, string> = {
  PENDING: "Chờ duyệt",
  OPEN: "Đang hiện",
  REJECTED: "Bị từ chối",
  FULFILLED: "Hết phòng",
  HIDDEN_BY_REPORTS: "Bị ẩn",
};

function SafeModerationImage({ src, alt }: { src: string; alt: string }) {
  const [failed, setFailed] = useState(false);
  if (failed) {
    return (
      <div className="w-full h-56 sm:h-64 rounded-xl bg-slate-100 flex items-center justify-center text-sm text-slate-500">
        Không thể tải ảnh phòng.
      </div>
    );
  }
  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      src={src}
      alt={alt}
      onError={() => setFailed(true)}
      className="w-full h-56 sm:h-64 object-contain rounded-xl bg-slate-100"
    />
  );
}

interface HousingReviewDrawerProps {
  drawerRef: React.RefObject<HTMLDialogElement>;
  post: HousingModerationItem;
  imageIndex: number;
  onImageIndexChange: (index: number) => void;
  toast: string;
  busy: boolean;
  intent: HousingModerationAction | null;
  reason: string;
  reports: HousingReportEntry[];
  reportsLoading: boolean;
  reportError: string;
  onReasonChange: (value: string) => void;
  onIntentChange: (intent: HousingModerationAction | null) => void;
  onAction: (action: HousingModerationAction) => void;
  onClose: () => void;
  triageResult?: ModerationTriageResult | null;
  onTriageResult?: (result: ModerationTriageResult, epoch?: SessionEpoch) => void;
}

export const HousingReviewDrawer: React.FC<HousingReviewDrawerProps> = ({
  drawerRef,
  post,
  imageIndex,
  onImageIndexChange,
  toast,
  busy,
  intent,
  reason,
  reports,
  reportsLoading,
  reportError,
  onReasonChange,
  onIntentChange,
  onAction,
  onClose,
  triageResult = null,
  onTriageResult,
}) => {
  const mapDestination = isReferencePoint(post.latitude, post.longitude)
    ? post.address_label
    : post.latitude || post.longitude
    ? `${post.latitude},${post.longitude}`
    : post.address_label;

  const selectedImages = getSafeHttpsImages(post.images);
  const activeSelectedImage = selectedImages[imageIndex] ?? selectedImages[0] ?? null;
  const safeSelectedZaloUrl = resolveHousingZaloUrl(
    post.contact_zalo_enabled,
    post.contact_zalo_url,
    post.contact_phone
  );

  const campusLabel =
    HOUSING_CAMPUS_LABELS[post.campus] || post.campus || "Chưa rõ cơ sở";

  return (
    <dialog
      ref={drawerRef}
      aria-labelledby="housing-review-title"
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClose={() => onClose()}
      className="fixed inset-0 sm:left-auto m-0 h-dvh max-h-none w-screen max-w-full sm:w-full sm:max-w-2xl overflow-x-hidden p-0 bg-slate-50 backdrop:bg-slate-900/40"
    >
      <div className="flex flex-col h-full w-full min-w-0 overflow-hidden">
        <header className="bg-white px-4 sm:px-6 py-4 flex items-start justify-between gap-3 shrink-0 min-w-0">
          <div className="min-w-0 flex-1">
            <p className="text-xs text-slate-500 mb-1">
              {STATUS_LABEL[post.status] || post.status} · {HOUSING_TYPE_LABELS[post.type] || post.type} ·{" "}
              {campusLabel}
            </p>
            <h2
              id="housing-review-title"
              className="font-semibold text-base sm:text-lg tracking-tight text-slate-900 break-words"
            >
              {post.title}
            </h2>
          </div>
          <button
            type="button"
            autoFocus
            onClick={onClose}
            disabled={busy}
            aria-label="Đóng chi tiết"
            className="shrink-0 min-h-11 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-700 px-3 py-2 text-xs sm:text-sm font-medium transition"
          >
            Đóng
          </button>
        </header>

        <div className="overflow-y-auto overflow-x-hidden flex-1 min-h-0 p-4 sm:p-6 space-y-4 sm:space-y-5">
          {toast && (
            <p role="alert" className="bg-red-50 text-red-700 rounded-lg p-3 text-sm">
              {toast}
            </p>
          )}

          <section className="space-y-3">
            {activeSelectedImage ? (
              <>
                <SafeModerationImage
                  key={activeSelectedImage}
                  src={activeSelectedImage}
                  alt={`Ảnh phòng ${imageIndex + 1}`}
                />
                {selectedImages.length > 1 && (
                  <div className="flex gap-2 overflow-x-auto">
                    {selectedImages.map((image, index) => (
                      <button
                        key={image}
                        type="button"
                        onClick={() => onImageIndexChange(index)}
                        aria-pressed={imageIndex === index}
                        aria-label={`Xem ảnh ${index + 1}`}
                        className={`shrink-0 rounded-lg p-1 transition ${
                          imageIndex === index ? "bg-slate-900" : "bg-white"
                        }`}
                      >
                        {/* eslint-disable-next-line @next/next/no-img-element */}
                        <img
                          src={image}
                          alt=""
                          className="w-16 h-12 object-cover rounded-sm"
                        />
                      </button>
                    ))}
                  </div>
                )}
              </>
            ) : (
              <p className="text-sm text-slate-500 bg-white p-5 rounded-xl">
                Chưa có ảnh phòng.
              </p>
            )}
          </section>

          <section className="bg-white rounded-xl border border-slate-200 p-5 space-y-3 text-sm">
            <h3 className="font-semibold text-slate-900">Thông tin phòng</h3>
            <p className="text-xl font-bold tabular-nums text-slate-900">
              {new Intl.NumberFormat("vi-VN").format(post.monthly_rent_vnd)} đ / tháng
            </p>
            <p className="break-words text-slate-600">
              {post.address_label}
              {post.campus ? ` · ${campusLabel}` : ""}
            </p>
            <a
              className="inline-block underline"
              target="_blank"
              rel="noopener noreferrer"
              href={`https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(
                mapDestination
              )}`}
            >
              Xem vị trí trên bản đồ
            </a>

            <dl className="grid grid-cols-2 gap-3 sm:gap-4 pt-2">
              <div className="min-w-0">
                <dt className="text-slate-500">Cơ sở</dt>
                <dd className="mt-1 font-medium text-slate-900">
                  {HOUSING_CAMPUS_LABELS[post.campus] ||
                    post.campus ||
                    "Chưa cung cấp"}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-slate-500">Tiền cọc</dt>
                <dd className="mt-1 tabular-nums">
                  {new Intl.NumberFormat("vi-VN").format(post.deposit_vnd)} đ
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-slate-500">Diện tích</dt>
                <dd className="mt-1 tabular-nums">
                  {post.area_m2 == null ? "Chưa cung cấp" : `${post.area_m2} m²`}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-slate-500">Chỗ còn trống</dt>
                <dd className="mt-1 tabular-nums">{post.available_slots}</dd>
              </div>
              <div className="min-w-0">
                <dt className="text-slate-500">Giới tính</dt>
                <dd className="mt-1">
                  {HOUSING_GENDER_LABELS[post.gender_preference]}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-slate-500">Điện nước</dt>
                <dd className="mt-1">
                  {post.utilities_included
                    ? "Đã gồm trong giá"
                    : "Chưa gồm trong giá"}
                </dd>
              </div>
              {!post.utilities_included && post.electricity_price && (
                <div className="min-w-0">
                  <dt className="text-slate-500">Tiền điện</dt>
                  <dd className="mt-1 tabular-nums">{post.electricity_price}</dd>
                </div>
              )}
              {!post.utilities_included && post.water_price && (
                <div className="min-w-0">
                  <dt className="text-slate-500">Tiền nước</dt>
                  <dd className="mt-1 tabular-nums">{post.water_price}</dd>
                </div>
              )}
              {!post.utilities_included && post.service_fee && (
                <div className="min-w-0">
                  <dt className="text-slate-500">Phí dịch vụ</dt>
                  <dd className="mt-1 tabular-nums">{post.service_fee}</dd>
                </div>
              )}
              <div className="min-w-0">
                <dt className="text-slate-500">Giờ giấc</dt>
                <dd className="mt-1 break-words">
                  {post.schedule_note || "Chưa cung cấp"}
                </dd>
              </div>
            </dl>
          </section>

          <section className="bg-white rounded-xl border border-slate-200 p-5 text-sm">
            <h3 className="font-semibold text-slate-900 mb-3">
              Mô tả &amp; tiện ích
            </h3>
            <p className="whitespace-pre-wrap break-words leading-relaxed text-slate-600">
              {post.description || "Chưa có mô tả."}
            </p>
            <div className="flex flex-wrap gap-2 mt-4">
              {(post.amenities || []).map((item) => (
                <span
                  key={item}
                  className="bg-slate-100 rounded px-3 py-1.5 text-slate-700"
                >
                  {HOUSING_AMENITY_LABELS[item] || item}
                </span>
              ))}
            </div>
          </section>

          <section className="bg-white rounded-xl border border-slate-200 p-5 text-sm space-y-2 break-words">
            <h3 className="font-semibold text-slate-900 mb-3">
              Người đăng &amp; liên hệ
            </h3>
            <p className="tabular-nums">
              {post.host_name} · MSSV: {post.host_student_id}
            </p>
            <p className="text-slate-500">
              {post.verified
                ? "Đã xác minh sinh viên"
                : "Chưa xác minh sinh viên"}
            </p>
            <p className="select-text tabular-nums">
              Điện thoại: {post.contact_phone}
            </p>
            <p>{post.profiles?.email}</p>
            <p className="text-slate-500 tabular-nums">
              Đăng lúc{" "}
              {new Date(post.created_at).toLocaleString("vi-VN", {
                timeZone: "Asia/Ho_Chi_Minh",
              })}
            </p>
            {safeSelectedZaloUrl && (
              <a
                href={safeSelectedZaloUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-block underline"
              >
                Nhắn Zalo
              </a>
            )}
          </section>

          <ModerationTriagePanel
            key={`${post.id}:${post.updated_at}`}
            listingId={post.id}
            listingUpdatedAt={post.updated_at}
            listingStatus={post.status}
            disabled={busy}
            initialResult={triageResult}
            onResult={onTriageResult}
            onApplyRejectionReason={(suggested) => {
              onReasonChange(suggested);
              onIntentChange("reject");
            }}
          />

          <section className="bg-white rounded-xl border border-slate-200 p-5 text-sm">
            <h3 className="font-semibold text-slate-900 mb-2 tabular-nums">
              Báo cáo ({post.report_count || 0})
            </h3>
            <p className="text-slate-500 mb-3">
              Tin tự ẩn khi có báo cáo từ 3 người khác nhau.
            </p>
            {reportsLoading ? (
              <p role="status">Đang tải báo cáo...</p>
            ) : reportError ? (
              <p role="alert" className="text-red-700">
                {reportError}
              </p>
            ) : reports.length ? (
              <ul className="space-y-3">
                {reports.map((report, index) => (
                  <li key={index} className="rounded-lg bg-red-50 p-3">
                    <p className="whitespace-pre-wrap break-words">
                      {report.reason}
                    </p>
                    <p className="text-xs text-slate-500 mt-1 tabular-nums">
                      {new Date(report.created_at).toLocaleString("vi-VN", {
                        timeZone: "Asia/Ho_Chi_Minh",
                      })}
                    </p>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="text-slate-500">
                Chưa có lý do báo cáo được ghi nhận.
              </p>
            )}
          </section>

          {post.rejection_reason && (
            <p className="bg-red-50 p-4 rounded-xl text-sm break-words">
              Lý do từ chối: {post.rejection_reason}
            </p>
          )}
        </div>

        <footer className="bg-white p-4 sm:p-5 shrink-0 space-y-3">
          {intent ? (
            <div className="space-y-3">
              <p className="text-sm font-semibold text-slate-900">
                {intent === "delete"
                  ? "Xóa vĩnh viễn tin, toàn bộ báo cáo và tệp ảnh? Không thể hoàn tác."
                  : intent === "hide"
                  ? "Ẩn tin khỏi bảng tin? Nội dung và báo cáo vẫn được giữ để kiểm tra."
                  : "Nhập lý do từ chối để chủ tin có thể chỉnh sửa."}
              </p>
              {intent === "reject" && (
                <textarea
                  aria-label="Lý do từ chối"
                  value={reason}
                  onChange={(e) => onReasonChange(e.target.value)}
                  rows={2}
                  disabled={busy}
                  className="w-full bg-slate-100 rounded-lg p-3 text-sm focus:outline-none focus:ring-2 focus:ring-slate-900"
                />
              )}
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => onIntentChange(null)}
                  className="min-h-11 px-4 py-2 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-700 text-sm font-medium transition"
                >
                  Hủy
                </button>
                <button
                  type="button"
                  disabled={busy || (intent === "reject" && !reason.trim())}
                  onClick={() => onAction(intent)}
                  className="min-h-11 px-4 py-2 rounded-lg bg-red-700 hover:bg-red-800 text-white text-sm font-medium transition disabled:opacity-50"
                >
                  {busy ? "Đang xử lý..." : "Xác nhận"}
                </button>
              </div>
            </div>
          ) : (
            <div className="flex flex-wrap gap-2">
              {post.status === "PENDING" && (
                <>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => onAction("approve")}
                    className="min-h-11 rounded-lg bg-slate-900 hover:bg-teal-800 text-white px-4 py-2 text-sm font-medium transition"
                  >
                    Duyệt tin
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => onIntentChange("reject")}
                    className="min-h-11 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-800 px-4 py-2 text-sm font-medium transition"
                  >
                    Từ chối
                  </button>
                </>
              )}
              {post.status !== "HIDDEN_BY_REPORTS" && (
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => onIntentChange("hide")}
                  className="min-h-11 rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-800 px-4 py-2 text-sm font-medium transition"
                >
                  Ẩn tin
                </button>
              )}
              <button
                type="button"
                disabled={busy}
                onClick={() => onIntentChange("delete")}
                className="min-h-11 rounded-lg bg-red-50 hover:bg-red-100 text-red-700 px-4 py-2 text-sm font-medium transition ml-auto"
              >
                Xóa tin
              </button>
            </div>
          )}
        </footer>
      </div>
    </dialog>
  );
};
