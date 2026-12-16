"use client";

import React, { useEffect, useState, type ReactNode } from "react";
import { X, ZoomIn } from "lucide-react";

export interface FullImageFrameProps {
  src?: string | null;
  alt: string;
  className?: string;
  imgClassName?: string;
  fallback?: ReactNode;
  zoomable?: boolean;
  zoomLabel?: string;
  overlay?: ReactNode;
}

/**
 * Shared uncropped image container: always renders 100% of the image with
 * `object-contain` (never cropping) and tracks load failures per URL.
 */
export function FullImageFrame({
  src,
  alt,
  className = "",
  imgClassName = "",
  fallback = null,
  zoomable = false,
  zoomLabel = "Phóng to ảnh",
  overlay = null,
}: FullImageFrameProps) {
  const [failedSrc, setFailedSrc] = useState<string | null>(null);
  const [zoomOpen, setZoomOpen] = useState(false);

  const normalizedSrc = src?.trim() ? src.trim() : null;
  const hasImage = Boolean(normalizedSrc && failedSrc !== normalizedSrc);

  useEffect(() => {
    if (!zoomOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setZoomOpen(false);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [zoomOpen]);

  return (
    <>
      <div
        className={`relative overflow-hidden bg-[#F1F5F9] flex items-center justify-center ${className}`}
      >
        {hasImage && normalizedSrc ? (
          zoomable ? (
            <button
              type="button"
              onClick={() => setZoomOpen(true)}
              aria-label={zoomLabel}
              title={zoomLabel}
              className="group relative w-full h-full flex items-center justify-center cursor-zoom-in focus:outline-none focus-visible:ring-2 focus-visible:ring-[#0F5FC2]"
            >
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                key={normalizedSrc}
                src={normalizedSrc}
                alt={alt}
                onError={() => setFailedSrc(normalizedSrc)}
                className={`max-w-full max-h-full w-full h-full object-contain ${imgClassName}`}
              />
              <span className="inline-flex items-center gap-1 absolute bottom-2 right-2 px-2 py-1 rounded-md bg-slate-900/75 text-white text-[11px] font-medium opacity-85 group-hover:opacity-100 transition">
                <ZoomIn className="w-3.5 h-3.5 stroke-[1.5]" aria-hidden="true" />
                <span>Xem rõ</span>
              </span>
            </button>
          ) : (
            // eslint-disable-next-line @next/next/no-img-element
            <img
              key={normalizedSrc}
              src={normalizedSrc}
              alt={alt}
              onError={() => setFailedSrc(normalizedSrc)}
              className={`max-w-full max-h-full w-full h-full object-contain ${imgClassName}`}
            />
          )
        ) : (
          fallback
        )}
        {overlay}
      </div>

      {zoomable && zoomOpen && hasImage && normalizedSrc && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 backdrop-blur-sm p-4"
          role="dialog"
          aria-modal="true"
          aria-label={alt || zoomLabel}
          onClick={() => setZoomOpen(false)}
        >
          <div
            className="relative max-w-5xl w-full max-h-[90vh] flex flex-col items-center justify-center"
            onClick={(event) => event.stopPropagation()}
          >
            <button
              type="button"
              onClick={() => setZoomOpen(false)}
              aria-label="Đóng xem ảnh"
              className="absolute -top-2 -right-2 sm:top-2 sm:right-2 z-10 p-2 rounded-full bg-slate-900/85 hover:bg-slate-900 text-white transition"
            >
              <X className="w-5 h-5 stroke-[1.75]" aria-hidden="true" />
            </button>
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img
              src={normalizedSrc}
              alt={alt}
              className="max-w-full max-h-[85vh] w-auto h-auto object-contain rounded-xl bg-white/5 shadow-2xl"
            />
          </div>
        </div>
      )}
    </>
  );
}
