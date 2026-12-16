"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { Home, MapPin } from "lucide-react";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { getSafeHttpsImages } from "@/utils/zaloUrl";
import { useBrowserSessionUserId } from "@/utils/browserSession";

export interface HousingPostListItem {
  id: string;
  title: string;
  type: string;
  campus?: string | null;
  monthly_rent_vnd?: number | null;
  area_m2?: number | null;
  available_slots?: number | null;
  utilities_included?: boolean | null;
  address_label?: string | null;
  road_distance_m?: number | null;
  images?: unknown;
}

const campuses = [
  { label: "Tất cả cơ sở", value: "ALL" },
  { label: "CS1 Võ Oanh", value: "CS1_QUANG_TRUNG" },
  { label: "CS2 Thủ Đức", value: "CS2_THU_DUC" },
  { label: "CS3 Tô Ký", value: "CS3_TO_KY" },
];
const CAMPUS_LABELS: Record<string, string> = {
  CS1: "CS1 Võ Oanh",
  CS1_QUANG_TRUNG: "CS1 Võ Oanh",
  CS2: "CS2 Thủ Đức",
  CS2_THU_DUC: "CS2 Thủ Đức",
  CS3: "CS3 Tô Ký",
  CS3_TO_KY: "CS3 Tô Ký",
};
const types: Record<string, string> = {
  ROOM_FOR_RENT: "Phòng cho thuê",
  LOOKING_FOR_ROOMMATE: "Tìm người ở ghép",
  LOOKING_FOR_ROOM: "Tìm phòng",
};

function getCampusLabel(campus: string | null | undefined): string {
  if (!campus) return "";
  return CAMPUS_LABELS[campus] || "";
}

function formatRoadDistance(meters: number | null | undefined): string | null {
  if (meters == null || meters <= 0) return null;
  return meters >= 1000 ? `${(meters / 1000).toFixed(1)} km` : `${meters} m`;
}

function HousingCoverImage({ src, alt }: { src: string | null; alt: string }) {
  const [failed, setFailed] = useState(false);

  if (!src || failed) {
    return (
      <div className="w-full h-full flex flex-col items-center justify-center gap-1.5 text-slate-400">
        <Home className="w-7 h-7 stroke-[1.5]" aria-hidden="true" />
        <span className="text-xs font-medium">Chưa có ảnh phòng</span>
      </div>
    );
  }

  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      src={src}
      alt={alt}
      loading="lazy"
      onError={() => setFailed(true)}
      className="w-full h-full object-cover"
    />
  );
}

export default function HousingListings({ initialPosts, initialError, initialUserId }: {
  initialPosts: HousingPostListItem[];
  initialError: boolean;
  initialUserId: string | null;
}) {
  const router = useRouter();
  const browserUserId = useBrowserSessionUserId();
  const sessionMismatch = !initialError && browserUserId !== undefined && browserUserId !== initialUserId;
  const [sessionRetryNeeded, setSessionRetryNeeded] = useState(false);
  const [selectedCampus, setSelectedCampus] = useState<string>("ALL");
  const posts = selectedCampus === "ALL"
    ? initialPosts
    : initialPosts.filter((post) =>
        post.campus === selectedCampus || post.campus === selectedCampus.split("_")[0]
      );

  useEffect(() => {
    if (!sessionMismatch) {
      setSessionRetryNeeded(false);
      return;
    }
    router.refresh();
    const timeout = window.setTimeout(() => setSessionRetryNeeded(true), 5000);
    return () => window.clearTimeout(timeout);
  }, [router, sessionMismatch, browserUserId]);

  if (sessionMismatch) {
    return <PortalLayout><div role="status" className="py-12 text-center text-slate-500">{sessionRetryNeeded ? <><p>Chưa thể đồng bộ phiên. Vui lòng thử lại.</p><button type="button" onClick={() => window.location.reload()}>Thử lại</button></> : <p>Đang xác minh phiên...</p>}</div></PortalLayout>;
  }

  return (
    <PortalLayout>
      <div className="flex flex-wrap items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-slate-900">
            Ghép Trọ & Ký Túc Xá Sinh Viên UTH
          </h1>
          <p className="text-sm text-slate-500 mt-1">
            Tìm phòng trọ và bạn ở ghép gần các cơ sở UTH. Chỉ hiển thị tin đã được duyệt.
          </p>
        </div>
        <Link
          href="/housing/create"
          className="px-3.5 py-2 bg-slate-900 hover:bg-slate-800 text-white rounded-lg text-sm font-medium transition active:scale-[0.98]"
        >
          Đăng tin tìm trọ
        </Link>
      </div>
      <div
        role="group"
        aria-label="Lọc theo cơ sở"
        className="flex flex-wrap gap-2 mb-6"
      >
        {campuses.map((c) => (
          <button
            key={c.value}
            type="button"
            onClick={() => setSelectedCampus(c.value)}
            aria-pressed={selectedCampus === c.value}
            className={`px-3 py-2 rounded-lg text-sm font-medium transition active:scale-[0.98] ${
              selectedCampus === c.value
                ? "bg-slate-900 text-white"
                : "bg-white text-slate-600 hover:bg-[#F1F5F9]"
            }`}
          >
            {c.label}
          </button>
        ))}
      </div>
      {initialError ? (
        <div role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">
          Không tải được tin trọ. Vui lòng thử lại.
          <button type="button" onClick={() => router.refresh()} className="ml-3 underline">Thử lại</button>
        </div>
      ) : posts.length === 0 ? (
        <div className="bg-white rounded-xl p-10 text-center">
          <p className="text-sm text-slate-500">Chưa có tin đã duyệt ở cơ sở này.</p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5 items-stretch">
          {posts.map((post) => {
            const safeImages = getSafeHttpsImages(post.images);
            const coverImage = safeImages[0] ?? null;
            const imageCount = safeImages.length;
            const campusLabel = getCampusLabel(post.campus);
            const roadDistanceText = formatRoadDistance(post.road_distance_m);
            const typeLabel = types[post.type] || post.type;

            return (
              <article
                key={post.id}
                className="bg-white rounded-xl p-4 shadow-subtle min-w-0 flex flex-col"
              >
                <Link
                  href={`/housing/${post.id}`}
                  aria-label={`Xem chi tiết phòng: ${post.title}`}
                  className="relative block w-full aspect-[16/10] bg-[#F1F5F9] rounded-lg overflow-hidden mb-3.5"
                >
                  <HousingCoverImage key={coverImage ?? "empty"} src={coverImage} alt={post.title} />
                  {imageCount > 1 && (
                    <span className="absolute bottom-2 right-2 rounded bg-slate-900/75 px-2 py-0.5 text-[11px] font-medium text-white tabular-nums">
                      {imageCount} ảnh
                    </span>
                  )}
                </Link>

                <div className="flex-1 flex flex-col min-w-0">
                  <p className="text-xs font-medium text-slate-500">
                    {typeLabel}
                    {campusLabel ? ` · ${campusLabel}` : ""}
                    {roadDistanceText ? ` · ${roadDistanceText}` : ""}
                  </p>
                  <h2 className="text-base font-bold tracking-tight text-slate-900 mt-1.5 line-clamp-2 break-words">
                    {post.title}
                  </h2>
                  <p className="text-lg font-bold text-slate-900 mt-2 tabular-nums">
                    {new Intl.NumberFormat("vi-VN").format(
                      post.monthly_rent_vnd || 0
                    )}{" "}
                    đ <span className="text-sm font-normal text-slate-500">/tháng</span>
                  </p>

                  {(post.area_m2 != null ||
                    (post.available_slots != null && post.available_slots > 0) ||
                    Boolean(post.utilities_included)) && (
                    <div className="flex flex-wrap gap-1.5 mt-2.5">
                      {post.area_m2 != null && (
                        <span className="rounded bg-[#F1F5F9] px-2 py-0.5 text-xs text-slate-600 tabular-nums">
                          {post.area_m2} m²
                        </span>
                      )}
                      {post.available_slots != null && post.available_slots > 0 && (
                        <span className="rounded bg-[#F1F5F9] px-2 py-0.5 text-xs text-slate-600 tabular-nums">
                          Còn {post.available_slots} chỗ
                        </span>
                      )}
                      {post.utilities_included && (
                        <span className="rounded bg-[#F1F5F9] px-2 py-0.5 text-xs text-slate-600">
                          Bao điện nước
                        </span>
                      )}
                    </div>
                  )}

                  <p className="flex items-start gap-1.5 text-sm text-slate-600 mt-2.5 break-words">
                    <MapPin
                      className="w-4 h-4 stroke-[1.5] text-slate-400 shrink-0 mt-0.5"
                      aria-hidden="true"
                    />
                    <span className="line-clamp-2">
                      {post.address_label || "Gần cơ sở UTH"}
                    </span>
                  </p>

                  <div className="mt-auto pt-4">
                    <Link
                      href={`/housing/${post.id}`}
                      aria-label={`Xem chi tiết ${post.title}`}
                      className="inline-block px-3.5 py-2 rounded-lg bg-[#F1F5F9] hover:bg-slate-200 text-slate-800 text-sm font-medium transition active:scale-[0.98]"
                    >
                      Xem chi tiết
                    </Link>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </PortalLayout>
  );
}
