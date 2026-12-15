"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import jsQR from "jsqr";
import {
  AlertCircle,
  Camera,
  CheckCircle2,
  Clock,
  RotateCcw,
  ScanLine,
  X,
} from "lucide-react";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { canScanStudentTickets } from "@/utils/roles";
import {
  executeTwoWayQrScan,
  formatCheckInTimeVN,
  type TwoWayScanResult,
} from "@/utils/eventQr";

interface TwoWayQrScannerModalProps {
  userRole: string;
  onClose: () => void;
  onCheckInSuccess?: () => void;
}

const SCAN_INTERVAL_MS = 120;

export const TwoWayQrScannerModal: React.FC<TwoWayQrScannerModalProps> = ({
  userRole,
  onClose,
  onCheckInSuccess,
}) => {
  const isStudent = !canScanStudentTickets(userRole);

  const [cameraState, setCameraState] = useState<
    "starting" | "ready" | "unavailable"
  >("starting");
  const [cameraNotice, setCameraNotice] = useState<string | null>(null);
  const [manualCode, setManualCode] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [scanResult, setScanResult] = useState<TwoWayScanResult | null>(null);
  const [sessionCount, setSessionCount] = useState(0);

  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const busyRef = useRef(false);
  const lastScannedRef = useRef<string | null>(null);

  const stopCamera = useCallback(() => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((track) => track.stop());
      streamRef.current = null;
    }
  }, []);

  const handleToken = useCallback(
    async (rawToken: string) => {
      const trimmed = rawToken.trim();
      if (!trimmed || busyRef.current) return;
      busyRef.current = true;
      setSubmitting(true);
      setScanResult(null);

      const result = await executeTwoWayQrScan(
        supabaseBrowserClient,
        trimmed,
        userRole
      );
      setScanResult(result);
      if (result.outcome === "checked_in") {
        setSessionCount((prev) => prev + 1);
        onCheckInSuccess?.();
      }
      busyRef.current = false;
      setSubmitting(false);
    },
    [userRole, onCheckInSuccess]
  );

  useEffect(() => {
    let cancelled = false;

    async function initCamera() {
      if (
        typeof navigator === "undefined" ||
        !navigator.mediaDevices?.getUserMedia
      ) {
        setCameraState("unavailable");
        setCameraNotice(
          "Trình duyệt không hỗ trợ camera trực tiếp. Bạn có thể dán mã QR vào ô bên dưới."
        );
        return;
      }

      try {
        const stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: { ideal: "environment" } },
          audio: false,
        });
        if (cancelled) {
          stream.getTracks().forEach((track) => track.stop());
          return;
        }
        streamRef.current = stream;
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
          await videoRef.current.play().catch(() => undefined);
        }
        setCameraState("ready");
      } catch {
        if (!cancelled) {
          setCameraState("unavailable");
          setCameraNotice(
            "Không mở được camera (chưa cấp quyền hoặc thiết bị không có webcam). Bạn vẫn có thể nhập hoặc dán mã QR thủ công bên dưới."
          );
        }
      }
    }

    initCamera();
    return () => {
      cancelled = true;
      stopCamera();
    };
  }, [stopCamera]);

  useEffect(() => {
    if (cameraState !== "ready" || scanResult !== null || submitting) return;

    const timer = window.setInterval(() => {
      const video = videoRef.current;
      const canvas = canvasRef.current;
      if (
        !video ||
        !canvas ||
        busyRef.current ||
        video.readyState < HTMLMediaElement.HAVE_ENOUGH_DATA
      ) {
        return;
      }
      const width = video.videoWidth;
      const height = video.videoHeight;
      if (!width || !height) return;

      canvas.width = width;
      canvas.height = height;
      const ctx = canvas.getContext("2d", { willReadFrequently: true });
      if (!ctx) return;

      ctx.drawImage(video, 0, 0, width, height);
      const imageData = ctx.getImageData(0, 0, width, height);
      const decoded = jsQR(imageData.data, width, height, {
        inversionAttempts: "dontInvert",
      });
      if (decoded?.data && decoded.data !== lastScannedRef.current) {
        lastScannedRef.current = decoded.data;
        handleToken(decoded.data);
      }
    }, SCAN_INTERVAL_MS);

    return () => window.clearInterval(timer);
  }, [cameraState, scanResult, submitting, handleToken]);

  const handleResetScan = () => {
    lastScannedRef.current = null;
    setScanResult(null);
  };

  const handleManualSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!manualCode.trim() || submitting) return;
    lastScannedRef.current = manualCode.trim();
    handleToken(manualCode);
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 backdrop-blur-sm p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="two-way-scanner-title"
    >
      <div className="w-full max-w-lg bg-white rounded-2xl shadow-ambient p-6">
        {/* Header */}
        <div className="flex items-start justify-between gap-3 mb-4">
          <div className="min-w-0">
            <div className="flex items-center gap-2 mb-1.5">
              <span className="inline-block text-[10px] font-semibold uppercase tracking-wider text-uth-navy bg-uth-navy-subtle px-2 py-0.5 rounded">
                {isStudent ? "Sinh viên tự điểm danh" : "Điểm danh QR 2 chiều"}
              </span>
              {sessionCount > 0 && (
                <span className="inline-block text-[10px] font-semibold text-emerald-800 bg-emerald-50 px-2 py-0.5 rounded tabular-nums">
                  Đã điểm danh {sessionCount} lượt
                </span>
              )}
            </div>
            <h2
              id="two-way-scanner-title"
              className="text-base font-bold text-slate-900 tracking-tight"
            >
              Quét mã QR điểm danh
            </h2>
            <p className="text-xs text-slate-500 mt-1 leading-relaxed">
              {isStudent
                ? "Đưa mã QR sự kiện do Ban tổ chức chiếu vào khung camera để tự điểm danh."
                : "Hỗ trợ quét 2 chiều: quét vé QR của sinh viên hoặc tự quét mã QR sự kiện."}
            </p>
          </div>
          <button
            type="button"
            onClick={() => {
              stopCamera();
              onClose();
            }}
            aria-label="Đóng máy quét"
            className="h-8 w-8 rounded-lg flex items-center justify-center text-slate-500 hover:bg-slate-100 hover:text-slate-900 transition shrink-0"
          >
            <X className="w-4 h-4 stroke-[1.75]" />
          </button>
        </div>

        {/* Camera Viewport */}
        <div className="relative w-full aspect-[4/3] bg-slate-900 rounded-xl overflow-hidden flex items-center justify-center">
          <video
            ref={videoRef}
            playsInline
            muted
            className={`w-full h-full object-cover ${
              cameraState === "ready" ? "block" : "hidden"
            }`}
          />
          <canvas ref={canvasRef} className="hidden" />

          {cameraState === "starting" && (
            <div className="flex flex-col items-center gap-2 text-slate-300">
              <Camera className="w-6 h-6 stroke-[1.5]" />
              <span className="text-xs">Đang khởi động camera…</span>
            </div>
          )}

          {cameraState === "unavailable" && (
            <div className="px-6 flex flex-col items-start gap-2 text-slate-300">
              <Camera className="w-6 h-6 stroke-[1.5] text-slate-400" />
              <p className="text-xs leading-relaxed text-slate-300">
                {cameraNotice}
              </p>
            </div>
          )}

          {cameraState === "ready" && !scanResult && (
            <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
              <div className="w-48 h-48 rounded-xl ring-2 ring-white/80 shadow-ambient flex items-center justify-center">
                <ScanLine className="w-6 h-6 text-white/80 stroke-[1.5]" />
              </div>
            </div>
          )}
        </div>

        {/* Result Banner */}
        {submitting && (
          <div className="mt-4 bg-[#F1F5F9] rounded-xl p-3.5 flex items-center gap-2.5">
            <div className="w-4 h-4 rounded-full border-2 border-slate-300 border-t-uth-navy animate-spin shrink-0" />
            <span className="text-xs font-medium text-slate-700">
              Đang xác thực mã QR trên máy chủ…
            </span>
          </div>
        )}

        {scanResult && !submitting && (
          <div
            className={`mt-4 rounded-xl p-4 flex items-start justify-between gap-3 ${
              scanResult.outcome === "checked_in"
                ? "bg-emerald-50 text-emerald-900"
                : scanResult.outcome === "already_checked_in"
                  ? "bg-amber-50 text-amber-900"
                  : "bg-red-50 text-red-800"
            }`}
          >
            <div className="flex items-start gap-2.5 min-w-0">
              {scanResult.outcome === "checked_in" ? (
                <CheckCircle2 className="w-4 h-4 text-emerald-700 stroke-[1.75] shrink-0 mt-0.5" />
              ) : scanResult.outcome === "already_checked_in" ? (
                <Clock className="w-4 h-4 text-amber-700 stroke-[1.75] shrink-0 mt-0.5" />
              ) : (
                <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0 mt-0.5" />
              )}
              <div className="space-y-0.5 min-w-0">
                <div className="text-xs font-bold">
                  {scanResult.outcome === "checked_in"
                    ? "Điểm danh thành công"
                    : scanResult.outcome === "already_checked_in"
                      ? "Đã điểm danh trước đó"
                      : "Không điểm danh được"}
                </div>
                <p className="text-xs leading-relaxed">
                  {scanResult.outcome === "checked_in"
                    ? scanResult.eventTitle
                      ? `Đã ghi nhận tham gia "${scanResult.eventTitle}" lúc ${formatCheckInTimeVN(scanResult.checkedInAt)}.`
                      : `Đã ghi nhận vé điểm danh lúc ${formatCheckInTimeVN(scanResult.checkedInAt)}.`
                    : scanResult.outcome === "already_checked_in"
                      ? scanResult.eventTitle
                        ? `Bạn đã điểm danh "${scanResult.eventTitle}" trước đó lúc ${formatCheckInTimeVN(scanResult.checkedInAt)}.`
                        : `Vé này đã điểm danh trước đó lúc ${formatCheckInTimeVN(scanResult.checkedInAt)}.`
                      : scanResult.message}
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={handleResetScan}
              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-white/80 hover:bg-white text-slate-900 text-[11px] font-semibold shrink-0 transition active:scale-[0.98]"
            >
              <RotateCcw className="w-3 h-3 stroke-[1.75]" />
              <span>{scanResult.outcome === "error" ? "Thử lại" : "Quét tiếp"}</span>
            </button>
          </div>
        )}

        {/* Manual Code Input */}
        <form onSubmit={handleManualSubmit} className="mt-4 flex gap-2">
          <input
            type="text"
            value={manualCode}
            onChange={(e) => setManualCode(e.target.value)}
            placeholder="Dán hoặc nhập mã QR điểm danh (EVQR… hoặc mã vé)"
            disabled={submitting}
            className="flex-1 px-3 py-2 bg-[#F8FAFC] rounded-lg text-xs text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-1 focus:ring-slate-900 focus:bg-white transition"
          />
          <button
            type="submit"
            disabled={submitting || !manualCode.trim()}
            className="px-3.5 py-2 rounded-lg bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold transition active:scale-[0.98] disabled:opacity-50 shrink-0"
          >
            Kiểm tra mã
          </button>
        </form>
      </div>
    </div>
  );
};
