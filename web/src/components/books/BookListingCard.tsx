"use client";

import Link from "next/link";
import { BookOpen, Trash2, User } from "lucide-react";
import { FullImageFrame } from "@/components/ui/FullImageFrame";
import { getBookImageUrl } from "@/utils/bookImages";
import type { BookListingSummary } from "@/types/books";

const CONDITION_MAP: Record<string, { label: string; badgeClass: string }> = {
  NEW: { label: "Mới 100%", badgeClass: "bg-emerald-50 text-emerald-700 font-medium" },
  GOOD: { label: "Còn tốt", badgeClass: "bg-blue-50 text-blue-700 font-medium" },
  USED: { label: "Đã qua sử dụng", badgeClass: "bg-slate-100 text-slate-700 font-medium" },
};

const DEAL_TYPE_MAP: Record<string, { label: string; badgeClass: string }> = {
  SALE: { label: "Bán lại", badgeClass: "bg-amber-50 text-amber-800 font-medium" },
  EXCHANGE: { label: "Trao đổi", badgeClass: "bg-purple-50 text-purple-700 font-medium" },
};

interface Props {
  item: BookListingSummary;
  isOwner?: boolean;
  togglingId?: string | null;
  deletingId?: string | null;
  refreshing?: boolean;
  handleToggleStatus?: (item: BookListingSummary) => Promise<void>;
  handleDeleteListing?: (item: BookListingSummary) => Promise<void>;
}

export function BookListingCard({
  item,
  isOwner = false,
  togglingId = null,
  deletingId = null,
  refreshing = false,
  handleToggleStatus,
  handleDeleteListing,
}: Props) {
  const imageUrl = getBookImageUrl(item.image_path);
  const isSold = item.status === "SOLD";
  const showOwnerActions = Boolean(isOwner && handleToggleStatus && handleDeleteListing);
  return (
    <article

      className={`bg-white rounded-xl p-4 shadow-subtle flex flex-col justify-between transition hover:shadow-subtle-hover ${
        isSold ? "opacity-75" : ""
      }`}
    >
      <div className="space-y-3">
        {/* Book Cover Image: full uncropped frame (object-contain) */}
        <Link
          href={`/books/${item.id}`}
          className="block rounded-lg overflow-hidden group"
        >
          <FullImageFrame
            src={imageUrl}
            alt={item.title}
            className="w-full aspect-[4/3] rounded-lg p-1.5"
            imgClassName="group-hover:scale-[1.02] transition-transform duration-300"
            fallback={
              <div className="w-full h-full flex flex-col items-center justify-center text-slate-400 gap-1.5">
                <BookOpen className="w-8 h-8 stroke-[1.2]" />
                <span className="text-[11px] font-medium">Chưa có ảnh bìa</span>
              </div>
            }
            overlay={
              isSold ? (
                <div className="absolute inset-0 bg-slate-900/40 backdrop-blur-[1px] flex items-center justify-center">
                  <span className="px-3 py-1 bg-red-600 text-white rounded-md text-xs font-bold uppercase tracking-wider">
                    Đã giao dịch xong
                  </span>
                </div>
              ) : null
            }
          />
        </Link>

        {/* Status Badges Row (outside image so zero cover area is obscured) */}
        <div className="flex flex-wrap items-center gap-1.5">
          <span
            className={`px-2 py-0.5 rounded text-[10px] font-semibold tracking-wide ${
              DEAL_TYPE_MAP[item.deal_type]?.badgeClass || "bg-slate-100 text-slate-700"
            }`}
          >
            {DEAL_TYPE_MAP[item.deal_type]?.label || item.deal_type}
          </span>

          <span
            className={`px-2 py-0.5 rounded text-[10px] font-semibold tracking-wide ${
              CONDITION_MAP[item.condition]?.badgeClass || "bg-slate-100 text-slate-700"
            }`}
          >
            {CONDITION_MAP[item.condition]?.label || item.condition}
          </span>
        </div>

        {/* Book Details */}
        <div>
          {/* Subject Tag */}
          <div className="flex items-center justify-between text-xs text-slate-500 mb-1">
            <span className="font-medium text-slate-600 truncate max-w-[200px]">
              {item.subject}
            </span>
            {isOwner && (
              <span className="px-1.5 py-0.5 rounded-md text-[10px] font-bold bg-blue-100 text-[#0F5FC2]">
                Tin của bạn
              </span>
            )}
          </div>

          {/* Book Title */}
          <Link href={`/books/${item.id}`} className="block group">
            <h2 className="text-sm font-bold text-slate-900 line-clamp-2 leading-snug group-hover:text-[#0F5FC2] transition-colors">
              {item.title}
            </h2>
          </Link>

          {/* Price Section with tabular-nums */}
          <div className="mt-2.5 flex items-baseline gap-1.5">
            {item.deal_type === "SALE" && item.price_vnd ? (
              <>
                <span className="text-base font-bold text-slate-900 tabular-nums">
                  {new Intl.NumberFormat("vi-VN").format(item.price_vnd)}
                </span>
                <span className="text-xs text-slate-500 font-medium">VNĐ</span>
              </>
            ) : (
              <span className="text-sm font-bold text-purple-700">
                Đổi lấy giáo trình khác
              </span>
            )}
          </div>

          {/* Description excerpt */}
          {item.description && (
            <p className="text-xs text-slate-500 line-clamp-2 mt-1.5 leading-relaxed">
              {item.description}
            </p>
          )}
        </div>
      </div>

      {/* Card Footer: Tonal Seller Row + Action Buttons (No divider border) */}
      <div className="mt-4 space-y-2.5">
        {/* Seller name & contact preview */}
        <div className="flex items-center justify-between gap-2 rounded-lg bg-[#F8FAFC] px-2.5 py-2 text-[11px] text-slate-500">
          <div className="flex items-center gap-1.5 min-w-0">
            <User className="w-3.5 h-3.5 stroke-[1.5] text-slate-400 shrink-0" />
            <span className="truncate font-medium text-slate-700">
              {item.seller_name}
            </span>
          </div>
          <span className="shrink-0 text-slate-400 tabular-nums">
            {new Date(item.created_at).toLocaleDateString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })}
          </span>
        </div>

        {/* Role-based Bottom Actions */}
        {showOwnerActions ? (
          <div className="flex items-center gap-2">
            <button
              onClick={() => handleToggleStatus?.(item)}
              disabled={refreshing || togglingId !== null || deletingId !== null}
              className={`flex-1 py-1.5 px-2 rounded-lg text-xs font-semibold transition active:scale-[0.98] ${
                isSold
                  ? "bg-slate-100 text-slate-700 hover:bg-slate-200"
                  : "bg-emerald-50 text-emerald-800 hover:bg-emerald-100"
              }`}
            >
              {togglingId === item.id
                ? "Đang lưu..."
                : isSold
                ? "Đăng lại (Còn sách)"
                : "Đánh dấu Đã bán"}
            </button>

            <button
              onClick={() => handleDeleteListing?.(item)}
              disabled={refreshing || togglingId !== null || deletingId !== null}
              title="Xóa bài đăng"
              className="p-1.5 bg-slate-100 hover:bg-red-50 text-slate-500 hover:text-red-600 rounded-lg transition"
            >
              <Trash2 className="w-4 h-4 stroke-[1.5]" />
            </button>
          </div>
        ) : (
          <div className="flex items-center gap-2">
            <Link
              href={`/books/${item.id}`}
              className="flex-1 text-center py-1.5 px-3 bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-800 rounded-lg text-xs font-semibold transition active:scale-[0.98]"
            >
              Xem chi tiết & Liên hệ
            </Link>
          </div>
        )}
      </div>
    </article>
  );
}
