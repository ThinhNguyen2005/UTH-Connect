"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import QRCode from "qrcode";
import {
  AlertCircle,
  Maximize2,
  Minimize2,
  RefreshCw,
  X,
} from "lucide-react";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import {
  formatQrErrorMessage,
  parseQrErrorCode,
  type EventCheckInQrPayload,
} from "@/utils/eventQr";

interface EventCheckInQrModalProps {
  event: { id: string; title: string };
  onClose: () => void;
}

const AUTO_REFRESH_THRESHOLD_SECONDS = 5;

export const EventCheckInQrModal: React.FC<EventCheckInQrModalProps> = ({
  event,
  onClose,
}) => {
  const [qr, setQr] = useState<EventCheckInQrPayload | null>(null);
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [secondsRemaining, setSecondsRemaining] = useState<number>(0);
  const [projectorMode, setProjectorMode] = useState(false);

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const loadingRef = useRef(false);
  const autoRefreshedTokenRef = useRef<string | null>(null);

  const fetchQr = useCallback(async () => {
    if (loadingRef.current) return;
    loadingRef.current = true;
    setLoading(true);
    setErrorMsg(null);

    try {
      const { data, error } = await supabaseBrowserClient.rpc(
        "issue_event_checkin_qr",
        { p_event_id: event.id }
      );
      if (error) {
        const code = parseQrErrorCode(error);
        setErrorMsg(formatQrErrorMessage(code, error.message));
      } else if (data?.token) {
        setQr(data as EventCheckInQrPayload);
      } else {
        setErrorMsg("Máy chủ không trả về mã QR hợp lệ.");
      }
    } catch (err) {
      const code = parseQrErrorCode(err);
      setErrorMsg(formatQrErrorMessage(code));
    } finally {
      loadingRef.current = false;
      setLoading(false);
    }
  }, [event.id]);

  useEffect(() => {
    fetchQr();
  }, [fetchQr]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas || !qr?.token) return;
    const size = projectorMode ? 340 : 256;
    QRCode.toCanvas(canvas, qr.token, {
      width: size,
      margin: 2,
      errorCorrectionLevel: "M",
      color: {
        dark: "#0F172A",
        light: "#FFFFFF",
      },
    }).catch(() => {
      setErrorMsg("Không thể kết xuất hình ảnh mã QR trên trình duyệt.");
    });
  }, [qr?.token, projectorMode]);

  useEffect(() => {
    if (!qr?.expires_at) return;
    const expiresAtMs = new Date(qr.expires_at).getTime();
    if (Number.isNaN(expiresAtMs)) {
      setSecondsRemaining(qr.ttl_seconds || 120);
      return;
    }

    const updateRemaining = () => {
      const left = Math.max(0, Math.floor((expiresAtMs - Date.now()) / 1000));
      setSecondsRemaining(left);
      if (
        left <= AUTO_REFRESH_THRESHOLD_SECONDS &&
        autoRefreshedTokenRef.current !== qr.token &&
        !loadingRef.current
      ) {
        autoRefreshedTokenRef.current = qr.token;
        fetchQr();
      }
    };

    updateRemaining();
    const timer = window.setInterval(updateRemaining, 1000);
    return () => window.clearInterval(timer);
  }, [qr?.token, qr?.expires_at, qr?.ttl_seconds, fetchQr]);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 backdrop-blur-sm p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="event-qr-modal-title"
    >
      <div
        className={`w-full bg-white rounded-2xl shadow-ambient p-6 transition-all ${
          projectorMode ? "max-w-lg" : "max-w-md"
        }`}
      >
        {/* Header */}
        <div className="flex items-start justify-between gap-3 mb-4">
          <div className="min-w-0">
            <span className="inline-block text-[10px] font-semibold uppercase tracking-wider text-uth-navy bg-uth-navy-subtle px-2 py-0.5 rounded mb-1.5">
              Mã QR điểm danh 2 chiều
            </span>
            <h2
              id="event-qr-modal-title"
              className="text-base font-bold text-slate-900 tracking-tight leading-tight line-clamp-2"
            >
              {qr?.event_title || event.title}
            </h2>
            <p className="text-xs text-slate-500 mt-1 leading-relaxed">
              Sinh viên mở nút Quét QR trên app hoặc cổng web và quét mã này để tự điểm danh.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng"
            className="h-8 w-8 rounded-lg flex items-center justify-center text-slate-500 hover:bg-slate-100 hover:text-slate-900 transition shrink-0"
          >
            <X className="w-4 h-4 stroke-[1.75]" />
          </button>
        </div>

        {/* Body */}
        <div className="bg-[#F8FAFC] rounded-xl p-5 flex flex-col items-center">
          {loading && !qr ? (
            <div className="py-12 flex flex-col items-center gap-3">
              <div className="w-8 h-8 rounded-full border-2 border-slate-200 border-t-uth-navy animate-spin" />
              <p className="text-xs text-slate-500">
                Đang tạo mã QR bảo mật từ máy chủ…
              </p>
            </div>
          ) : errorMsg && !qr ? (
            <div className="w-full bg-red-50 rounded-xl p-4 text-left">
              <div className="flex items-start gap-2.5">
                <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0 mt-0.5" />
                <div className="space-y-2.5 flex-1">
                  <p className="text-xs font-medium text-red-800 leading-relaxed">
                    {errorMsg}
                  </p>
                  <button
                    type="button"
                    onClick={fetchQr}
                    disabled={loading}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-slate-900 text-white rounded-lg text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98]"
                  >
                    <RefreshCw className="w-3.5 h-3.5 stroke-[1.75]" />
                    <span>Thử lại</span>
                  </button>
                </div>
              </div>
            </div>
          ) : qr ? (
            <>
              <div className="bg-white rounded-xl p-3 shadow-subtle">
                <canvas ref={canvasRef} className="block rounded-lg" />
              </div>

              <div className="mt-4 flex items-center gap-2 px-3 py-1.5 rounded-lg bg-[#F1F5F9]">
                <span className="w-2 h-2 rounded-full bg-emerald-500 shrink-0" />
                <span className="text-xs font-medium text-slate-700 tabular-nums">
                  Mã tự làm mới sau {secondsRemaining}s
                </span>
              </div>

              {errorMsg && (
                <div className="mt-3 w-full bg-red-50 rounded-lg p-3 flex items-start gap-2">
                  <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0 mt-0.5" />
                  <p className="text-xs text-red-800 leading-relaxed">
                    {errorMsg}
                  </p>
                </div>
              )}
            </>
          ) : null}
        </div>

        {/* Footer */}
        <div className="mt-5 flex flex-wrap items-center justify-between gap-2">
          <button
            type="button"
            onClick={() => setProjectorMode((prev) => !prev)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-xs font-semibold transition active:scale-[0.98]"
          >
            {projectorMode ? (
              <>
                <Minimize2 className="w-3.5 h-3.5 stroke-[1.75]" />
                <span>Thu gọn</span>
              </>
            ) : (
              <>
                <Maximize2 className="w-3.5 h-3.5 stroke-[1.75]" />
                <span>Phóng to trình chiếu</span>
              </>
            )}
          </button>

          <div className="flex items-center gap-2">
            {qr && (
              <button
                type="button"
                onClick={fetchQr}
                disabled={loading}
                className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-xs font-semibold transition active:scale-[0.98] disabled:opacity-50"
              >
                <RefreshCw
                  className={`w-3.5 h-3.5 stroke-[1.75] ${loading ? "animate-spin" : ""}`}
                />
                <span>Tạo mã mới</span>
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 rounded-lg bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold transition active:scale-[0.98]"
            >
              Đóng
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
