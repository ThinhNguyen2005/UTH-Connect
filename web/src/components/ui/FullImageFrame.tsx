"use client";

import React, { useCallback, useEffect, useRef, useState, type ReactNode } from "react";
import { X, ZoomIn } from "lucide-react";
import {
  focusInitialModalElement,
  restoreFocus,
  trapModalFocusKeyDown,
  type FocusableElement,
} from "@/utils/modalFocus";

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

  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const dialogRef = useRef<HTMLDialogElement | null>(null);
  const closeButtonRef = useRef<HTMLButtonElement | null>(null);
  const previousFocusRef = useRef<FocusableElement | null>(null);

  const normalizedSrc = src?.trim() ? src.trim() : null;
  const hasImage = Boolean(normalizedSrc && failedSrc !== normalizedSrc);

  const openZoom = useCallback(() => {
    const active =
      typeof document !== "undefined"
        ? (document.activeElement as FocusableElement | null)
        : null;
    previousFocusRef.current = active ?? triggerRef.current;
    setZoomOpen(true);
  }, []);

  const closeZoom = useCallback(() => {
    setZoomOpen(false);
  }, []);

  useEffect(() => {
    const dialog = dialogRef.current;
    const fallbackTrigger = triggerRef.current;
    if (!zoomOpen) return;

    if (dialog && typeof dialog.showModal === "function" && !dialog.open) {
      dialog.showModal();
    }
    focusInitialModalElement(dialog, closeButtonRef.current);

    return () => {
      if (dialog && typeof dialog.close === "function" && dialog.open) {
        dialog.close();
      }
      restoreFocus(previousFocusRef.current ?? fallbackTrigger);
      previousFocusRef.current = null;
    };
  }, [zoomOpen]);

  const handleDialogKeyDown = useCallback(
    (event: React.KeyboardEvent<HTMLDialogElement>) => {
      const active =
        typeof document !== "undefined" ? document.activeElement : null;
      trapModalFocusKeyDown(event, dialogRef.current, active, closeZoom);
    },
    [closeZoom]
  );

  return (
    <>
      <div
        className={`relative overflow-hidden bg-[#F1F5F9] flex items-center justify-center ${className}`}
      >
        {hasImage && normalizedSrc ? (
          zoomable ? (
            <button
              ref={triggerRef}
              type="button"
              onClick={openZoom}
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
        <dialog
          ref={dialogRef}
          aria-modal="true"
          aria-label={alt || zoomLabel}
          onCancel={(event) => {
            event.preventDefault();
            closeZoom();
          }}
          onKeyDown={handleDialogKeyDown}
          onClick={(event) => {
            if (event.target === dialogRef.current) {
              closeZoom();
            }
          }}
          className="fixed inset-0 m-auto max-w-5xl w-[calc(100%-2rem)] max-h-[90vh] bg-transparent p-0 overflow-visible backdrop:bg-slate-950/80 backdrop:backdrop-blur-sm"
        >
          <div className="relative w-full max-h-[90vh] flex flex-col items-center justify-center">
            <button
              ref={closeButtonRef}
              type="button"
              onClick={closeZoom}
              aria-label="Đóng xem ảnh"
              className="absolute top-2 right-2 z-10 p-2 rounded-full bg-slate-900/85 hover:bg-slate-900 text-white transition focus:outline-none focus-visible:ring-2 focus-visible:ring-white"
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
        </dialog>
      )}
    </>
  );
}
