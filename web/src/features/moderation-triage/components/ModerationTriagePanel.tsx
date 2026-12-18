"use client";

import React, { useEffect, useRef, useState } from "react";
import {
  getSessionEpoch,
  invalidateSessionCaches,
  isSessionEpochCurrent,
  subscribeSessionInvalidation,
  type SessionEpoch,
} from "@/utils/sessionCacheCoordinator";
import type {
  ModerationRecommendation,
  ModerationTriageFlag,
  ModerationTriageResult,
  TriageFlagSeverity,
} from "../model";

interface ModerationTriagePanelProps {
  listingId: string;
  listingUpdatedAt: string;
  listingStatus: string;
  disabled?: boolean;
  initialResult?: ModerationTriageResult | null;
  onApplyRejectionReason: (reason: string) => void;
  onResult?: (result: ModerationTriageResult, epoch?: SessionEpoch) => void;
}

type PanelState =
  | { status: "idle"; result: null; errorMessage: null }
  | { status: "loading"; result: ModerationTriageResult | null; errorMessage: null }
  | { status: "ready"; result: ModerationTriageResult; errorMessage: null }
  | { status: "error"; result: ModerationTriageResult | null; errorMessage: string };

const RECOMMENDATION_BADGE: Readonly<
  Record<ModerationRecommendation, { label: string; className: string }>
> = {
  likely_safe: {
    label: "Rủi ro thấp · Có thể duyệt",
    className: "bg-emerald-50 text-emerald-700",
  },
  needs_review: {
    label: "Rủi ro trung bình · Cần kiểm tra kỹ",
    className: "bg-amber-50 text-amber-800",
  },
  likely_reject: {
    label: "Rủi ro cao · Cân nhắc từ chối",
    className: "bg-red-50 text-red-700",
  },
};

const SEVERITY_BADGE: Readonly<
  Record<TriageFlagSeverity, { label: string; className: string }>
> = {
  high: { label: "Cảnh báo cao", className: "bg-red-50 text-red-700" },
  medium: { label: "Cần xem", className: "bg-amber-50 text-amber-800" },
  ok: { label: "Ổn", className: "bg-slate-100 text-slate-600" },
};

export function mapTriageErrorCode(code: unknown): string {
  switch (code) {
    case "AI_NOT_CONFIGURED":
      return "Trợ lý Gemini chưa được cấu hình (thiếu GEMINI_API_KEY phía server).";
    case "AI_RATE_LIMITED":
      return "Gemini đang tạm giới hạn tần suất. Vui lòng thử lại sau ít phút hoặc duyệt thủ công.";
    case "FORBIDDEN":
    case "UNAUTHENTICATED":
      return "Phiên quản trị không hợp lệ. Vui lòng tải lại trang.";
    default:
      return "Không thể sơ duyệt bằng Gemini lúc này. Vui lòng kiểm tra thủ công.";
  }
}

export function ModerationTriagePanel({
  listingId,
  listingUpdatedAt,
  listingStatus,
  disabled = false,
  initialResult = null,
  onApplyRejectionReason,
  onResult,
}: ModerationTriagePanelProps) {
  const [state, setState] = useState<PanelState>(() =>
    initialResult
      ? { status: "ready", result: initialResult, errorMessage: null }
      : { status: "idle", result: null, errorMessage: null },
  );
  const abortRef = useRef<AbortController | null>(null);
  const activeKeyRef = useRef<string>(`${listingId}:${listingUpdatedAt}`);
  const initialResultRef = useRef(initialResult);
  initialResultRef.current = initialResult;

  useEffect(() => {
    const nextKey = `${listingId}:${listingUpdatedAt}`;
    activeKeyRef.current = nextKey;
    abortRef.current?.abort();
    abortRef.current = null;
    const seed = initialResultRef.current;
    setState(
      seed
        ? { status: "ready", result: seed, errorMessage: null }
        : { status: "idle", result: null, errorMessage: null },
    );
    return () => {
      abortRef.current?.abort();
      abortRef.current = null;
    };
  }, [listingId, listingUpdatedAt]);

  useEffect(() => {
    const unsubscribe = subscribeSessionInvalidation(() => {
      abortRef.current?.abort();
      abortRef.current = null;
      setState({ status: "idle", result: null, errorMessage: null });
    });
    return unsubscribe;
  }, []);

  useEffect(() => {
    if (!initialResult) return;
    setState((prev) => {
      if (prev.status === "loading") return prev;
      return { status: "ready", result: initialResult, errorMessage: null };
    });
  }, [initialResult]);

  async function runTriage(forceRefresh: boolean) {
    if (disabled || state.status === "loading") return;
    const requestKey = `${listingId}:${listingUpdatedAt}`;
    const capturedEpoch = getSessionEpoch();
    if (!isSessionEpochCurrent(capturedEpoch)) return;
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;

    setState((prev) => ({
      status: "loading",
      result: prev.result,
      errorMessage: null,
    }));

    try {
      const response = await fetch("/api/admin/moderation/triage", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ listingId, force: forceRefresh }),
        signal: controller.signal,
      });
      const payload = (await response.json().catch(() => null)) as
        | (ModerationTriageResult & { error?: string })
        | { error?: string }
        | null;

      if (
        controller.signal.aborted ||
        activeKeyRef.current !== requestKey ||
        !isSessionEpochCurrent(capturedEpoch)
      ) {
        return;
      }

      if (response.status === 401 || response.status === 403) {
        invalidateSessionCaches(response.status === 401 ? "session-expired" : "permission-revoked");
        setState({
          status: "error",
          result: null,
          errorMessage: mapTriageErrorCode(
            payload?.error ?? (response.status === 401 ? "UNAUTHENTICATED" : "FORBIDDEN"),
          ),
        });
        return;
      }

      if (!response.ok || !payload || !("recommendation" in payload)) {
        setState((prev) => ({
          status: "error",
          result: prev.result,
          errorMessage: mapTriageErrorCode(payload?.error),
        }));
        return;
      }

      setState({ status: "ready", result: payload, errorMessage: null });
      onResult?.(payload, capturedEpoch);
    } catch (error: unknown) {
      if (
        controller.signal.aborted ||
        (error instanceof Error && error.name === "AbortError") ||
        activeKeyRef.current !== requestKey ||
        !isSessionEpochCurrent(capturedEpoch)
      ) {
        return;
      }
      setState((prev) => ({
        status: "error",
        result: prev.result,
        errorMessage: mapTriageErrorCode(null),
      }));
    }
  }

  const result = state.result;
  const recommendation = result ? RECOMMENDATION_BADGE[result.recommendation] : null;

  return (
    <section
      aria-labelledby="moderation-triage-heading"
      className="bg-white rounded-xl border border-slate-200 p-5 text-sm space-y-3"
    >
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0 flex-1 space-y-1">
          <h3 id="moderation-triage-heading" className="font-semibold text-slate-900">
            Gắn tag sơ duyệt (Gemini Decision 2)
          </h3>
          <p className="text-xs leading-5 text-slate-600">
            Phân loại rủi ro tự động từ nội dung và tối đa 4 ảnh phòng. Quản trị viên tự quyết định.
          </p>
        </div>
        <button
          type="button"
          onClick={() => runTriage(Boolean(result))}
          disabled={disabled || state.status === "loading"}
          className="shrink-0 min-h-10 rounded-lg bg-slate-900 hover:bg-slate-800 text-white px-3.5 py-2 text-xs font-medium transition disabled:opacity-50"
        >
          {state.status === "loading"
            ? "Đang gắn tag..."
            : result
              ? "Quét lại AI"
              : "Chạy gắn tag AI"}
        </button>
      </div>

      {state.status === "error" && (
        <p role="alert" className="rounded-lg bg-red-50 text-red-700 p-3 text-xs leading-5">
          {state.errorMessage}
        </p>
      )}

      {result && recommendation && (
        <div className="space-y-3 pt-1">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span
              className={`inline-block rounded px-2.5 py-1 text-xs font-medium ${recommendation.className}`}
            >
              AI: {recommendation.label}
            </span>
            <div className="flex flex-wrap items-center gap-2 text-xs text-slate-500 tabular-nums">
              <span>
                {result.cached ? "Đã lưu cache" : "Vừa phân tích"}
                {result.storage === "supabase" ? " (Supabase)" : ""}
              </span>
              <span>·</span>
              <span>{result.model}</span>
            </div>
          </div>

          <dl className="grid grid-cols-2 sm:grid-cols-3 gap-2 rounded-lg bg-slate-50 p-3 text-xs">
            <div>
              <dt className="text-slate-500">Điểm rủi ro</dt>
              <dd className="mt-0.5 font-semibold text-slate-900 tabular-nums">
                {result.riskScore}/100
              </dd>
            </div>
            <div>
              <dt className="text-slate-500">Độ tin cậy</dt>
              <dd className="mt-0.5 font-semibold text-slate-900 tabular-nums">
                {Math.round(result.riskConfidence * 100)}%
              </dd>
            </div>
            <div className="col-span-2 sm:col-span-1">
              <dt className="text-slate-500">Ảnh đã kiểm tra</dt>
              <dd className="mt-0.5 font-semibold text-slate-900 tabular-nums">
                {result.analyzedImageCount}/{result.totalImageCount}
                {result.skippedImageCount > 0
                  ? ` (bỏ qua ${result.skippedImageCount})`
                  : ""}
              </dd>
            </div>
          </dl>

          <ul className="divide-y divide-slate-100 border border-slate-100 rounded-lg">
            {result.flags.map((flag: ModerationTriageFlag) => {
              const badge = SEVERITY_BADGE[flag.severity];
              return (
                <li
                  key={flag.id}
                  className="flex items-center justify-between gap-3 px-3 py-2 text-xs"
                >
                  <span className="text-slate-800 break-words">{flag.label}</span>
                  <div className="flex items-center gap-2 shrink-0">
                    <span className="text-slate-500 tabular-nums">
                      {Math.round(flag.probability * 100)}%
                    </span>
                    <span className={`rounded px-2 py-0.5 font-medium ${badge.className}`}>
                      {badge.label}
                    </span>
                  </div>
                </li>
              );
            })}
          </ul>

          {result.suggestedRejectionReason && listingStatus === "PENDING" && (
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-50 p-3">
              <p className="text-xs text-slate-700 leading-5 flex-1 min-w-0 break-words">
                <span className="font-medium text-slate-900">Lý do gợi ý: </span>
                {result.suggestedRejectionReason}
              </p>
              <button
                type="button"
                disabled={disabled}
                onClick={() => onApplyRejectionReason(result.suggestedRejectionReason!)}
                className="shrink-0 rounded-lg bg-white border border-slate-200 hover:bg-slate-100 text-slate-800 px-3 py-1.5 text-xs font-medium transition disabled:opacity-50"
              >
                Điền lý do từ chối gợi ý
              </button>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
