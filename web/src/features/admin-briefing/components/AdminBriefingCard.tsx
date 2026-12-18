"use client";

import Link from "next/link";
import React, { useEffect, useRef, useState } from "react";
import { useBrowserSessionUserId } from "@/utils/browserSession";
import {
  getSessionEpoch,
  invalidateSessionCaches,
  isSessionEpochCurrent,
  subscribeSessionInvalidation,
} from "@/utils/sessionCacheCoordinator";
import type {
  AdminBriefingAction,
  AdminBriefingPriority,
  AdminBriefingResult,
  AdminBriefingScope,
} from "../model";
import { readClientBriefingCache, writeClientBriefingCache } from "../clientCache";

interface AdminBriefingCardProps {
  scope: AdminBriefingScope;
  days?: 7 | 30 | 90;
  range?: { from: string; to: string };
  dataSignature?: string;
  disabled?: boolean;
}

type BriefingState =
  | { status: "idle"; data: null; errorMessage: null }
  | { status: "loading"; data: AdminBriefingResult | null; errorMessage: null }
  | { status: "ready"; data: AdminBriefingResult; errorMessage: null }
  | { status: "error"; data: AdminBriefingResult | null; errorMessage: string };

const SCOPE_COPY: Readonly<Record<AdminBriefingScope, { title: string; subtitle: string }>> = {
  operations: {
    title: "Trợ lý tóm tắt & điều hướng (Gemini 3.5 Flash-Lite)",
    subtitle: "Tổng hợp số liệu vận hành hiện tại và đề xuất việc quản trị viên nên xử lý trước.",
  },
  monitoring: {
    title: "Trợ lý phân tích giám sát (Gemini 3.5 Flash-Lite)",
    subtitle: "Đọc trạng thái GA4, Crashlytics, hiệu năng và gợi ý bước kiểm tra kỹ thuật tiếp theo.",
  },
  reports: {
    title: "Trợ lý thống kê & báo cáo (Gemini 3.5 Flash-Lite)",
    subtitle: "Tóm tắt quy mô dữ liệu toàn hệ thống và gợi ý báo cáo hoặc hàng đợi cần rà soát.",
  },
};

const PRIORITY_BADGE: Readonly<
  Record<AdminBriefingPriority, { label: string; className: string }>
> = {
  high: { label: "Ưu tiên cao", className: "bg-red-50 text-red-700" },
  medium: { label: "Trung bình", className: "bg-amber-50 text-amber-800" },
  low: { label: "Tham khảo", className: "bg-slate-100 text-slate-700" },
};

export function mapBriefingErrorCode(code: unknown): string {
  switch (code) {
    case "AI_NOT_CONFIGURED":
      return "Trợ lý Gemini chưa được cấu hình (thiếu GEMINI_API_KEY phía server).";
    case "AI_RATE_LIMITED":
      return "Gemini đang tạm giới hạn tần suất. Vui lòng thử lại sau ít phút.";
    case "FORBIDDEN":
    case "UNAUTHENTICATED":
      return "Phiên quản trị không đủ quyền cho mục này.";
    default:
      return "Không thể tạo tóm tắt lúc này. Vui lòng thử lại sau.";
  }
}

function formatBriefingTime(iso: string): string {
  try {
    const parsed = new Date(iso);
    if (!Number.isFinite(parsed.getTime())) return "";
    return new Intl.DateTimeFormat("vi-VN", { hour: "2-digit", minute: "2-digit" }).format(parsed);
  } catch {
    return "";
  }
}

export function AdminBriefingCard({
  scope,
  days,
  range,
  dataSignature,
  disabled = false,
}: AdminBriefingCardProps) {
  const browserUserId = useBrowserSessionUserId();
  const [state, setState] = useState<BriefingState>({
    status: "idle",
    data: null,
    errorMessage: null,
  });
  const abortRef = useRef<AbortController | null>(null);
  const contextKey = `${scope}:${days ?? ""}:${range?.from ?? ""}:${range?.to ?? ""}`;
  const activeKeyRef = useRef(contextKey);

  useEffect(() => {
    const unsubscribe = subscribeSessionInvalidation(() => {
      abortRef.current?.abort();
      abortRef.current = null;
      setState({ status: "idle", data: null, errorMessage: null });
    });
    return unsubscribe;
  }, []);

  useEffect(() => {
    activeKeyRef.current = contextKey;
    abortRef.current?.abort();
    abortRef.current = null;
    const epoch = getSessionEpoch();
    const cached = isSessionEpochCurrent(epoch)
      ? readClientBriefingCache(contextKey, scope, {
          epoch,
          inputSignature: dataSignature ?? null,
        })
      : null;
    if (cached) {
      setState({ status: "ready", data: cached, errorMessage: null });
    } else {
      setState({ status: "idle", data: null, errorMessage: null });
    }
    return () => {
      abortRef.current?.abort();
      abortRef.current = null;
    };
  }, [contextKey, scope, browserUserId, dataSignature]);

  async function requestBriefing(force: boolean) {
    if (disabled || state.status === "loading") return;
    const capturedEpoch = getSessionEpoch();
    if (!capturedEpoch.userId || !isSessionEpochCurrent(capturedEpoch)) {
      setState({
        status: "error",
        data: null,
        errorMessage: mapBriefingErrorCode("UNAUTHENTICATED"),
      });
      return;
    }

    const requestKey = contextKey;
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;

    setState((prev) => ({
      status: "loading",
      data: prev.data,
      errorMessage: null,
    }));

    try {
      const response = await fetch("/api/admin/assistant/briefing", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ scope, days, range, force }),
        signal: controller.signal,
      });
      const payload = (await response.json().catch(() => null)) as
        | (AdminBriefingResult & { error?: string })
        | { error?: string }
        | null;

      // Drop late responses even when Promise resolution ignores AbortSignal.
      if (
        controller.signal.aborted ||
        activeKeyRef.current !== requestKey ||
        !isSessionEpochCurrent(capturedEpoch)
      ) {
        return;
      }

      if (response.status === 401) {
        invalidateSessionCaches("session-expired");
        setState({
          status: "error",
          data: null,
          errorMessage: mapBriefingErrorCode(payload?.error ?? "UNAUTHENTICATED"),
        });
        return;
      }

      if (response.status === 403) {
        invalidateSessionCaches("permission-revoked");
        setState({
          status: "error",
          data: null,
          errorMessage: mapBriefingErrorCode(payload?.error ?? "FORBIDDEN"),
        });
        return;
      }

      if (!response.ok || !payload || !("headline" in payload)) {
        setState((prev) => ({
          status: "error",
          data: prev.data,
          errorMessage: mapBriefingErrorCode(payload?.error),
        }));
        return;
      }

      writeClientBriefingCache(requestKey, payload, {
        epoch: capturedEpoch,
        inputSignature: dataSignature ?? null,
      });
      setState({ status: "ready", data: { ...payload, stale: false }, errorMessage: null });
    } catch (err: unknown) {
      if (
        controller.signal.aborted ||
        (err instanceof Error && err.name === "AbortError") ||
        activeKeyRef.current !== requestKey ||
        !isSessionEpochCurrent(capturedEpoch)
      ) {
        return;
      }
      setState((prev) => ({
        status: "error",
        data: prev.data,
        errorMessage: mapBriefingErrorCode(null),
      }));
    }
  }

  const copy = SCOPE_COPY[scope];
  const data = state.data;
  const timeLabel = data ? formatBriefingTime(data.generatedAt) : "";

  return (
    <section
      aria-labelledby={`admin-briefing-title-${scope}`}
      className="rounded-xl border border-slate-200 bg-white p-4 sm:p-5 space-y-3"
    >
      <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0 flex-1 space-y-1">
          <h2 id={`admin-briefing-title-${scope}`} className="text-base font-semibold text-slate-900">
            {copy.title}
          </h2>
          <p className="text-sm text-slate-600">{copy.subtitle}</p>
        </div>
        <button
          type="button"
          onClick={() => requestBriefing(Boolean(data))}
          disabled={disabled || state.status === "loading"}
          className="inline-flex min-h-11 shrink-0 items-center justify-center rounded-lg bg-slate-900 px-4 text-sm font-medium text-white transition hover:bg-slate-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:cursor-not-allowed disabled:opacity-50"
        >
          {state.status === "loading"
            ? "Đang tóm tắt..."
            : data
              ? "Cập nhật tóm tắt"
              : "Tóm tắt & gợi ý việc cần làm"}
        </button>
      </div>

      {state.status === "error" && (
        <p role="alert" className="rounded-lg bg-red-50 px-3.5 py-2.5 text-sm text-red-700">
          {state.errorMessage}
        </p>
      )}

      {data && (
        <div className="space-y-4 border-t border-slate-100 pt-3">
          {data.stale && (
            <p role="status" className="rounded-lg bg-amber-50 px-3.5 py-2 text-xs font-medium text-amber-900">
              Dữ liệu đầu vào đã thay đổi — bấm &ldquo;Cập nhật tóm tắt&rdquo; để làm mới phân tích AI.
            </p>
          )}
          <div className="space-y-1.5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className="text-sm font-semibold text-slate-900">{data.headline}</p>
              <span className="text-xs text-slate-600 tabular-nums">
                {data.stale
                  ? "Bản cũ theo bộ lọc trước"
                  : data.cached
                    ? "Đã lưu cache phiên"
                    : "Vừa tổng hợp"}
                {timeLabel ? ` · ${timeLabel}` : ""} · {data.model}
              </span>
            </div>
            <p className="text-sm leading-6 text-slate-700">{data.summary}</p>
          </div>

          {data.highlights.length > 0 && (
            <ul className="list-disc space-y-1 pl-5 text-sm text-slate-700">
              {data.highlights.map((item) => (
                <li key={item} className="break-words">
                  {item}
                </li>
              ))}
            </ul>
          )}

          {data.nextActions.length > 0 && (
            <div className="space-y-2">
              <h3 className="text-sm font-semibold text-slate-900">
                Việc Admin nên làm tiếp theo
              </h3>
              <ul className="grid gap-2.5 md:grid-cols-3">
                {data.nextActions.map((action: AdminBriefingAction) => {
                  const badge = PRIORITY_BADGE[action.priority];
                  return (
                    <li
                      key={action.targetKey}
                      className="flex flex-col justify-between gap-3 rounded-lg border border-slate-200 bg-slate-50 p-3.5"
                    >
                      <div className="space-y-1.5">
                        <span
                          className={`inline-block rounded px-2 py-0.5 text-xs font-medium ${badge.className}`}
                        >
                          {badge.label}
                        </span>
                        <p className="text-sm font-semibold text-slate-900">{action.title}</p>
                        <p className="text-xs leading-5 text-slate-600">{action.reason}</p>
                      </div>
                      <Link
                        href={action.href}
                        className="inline-flex min-h-11 items-center justify-center rounded-lg border border-slate-300 bg-white px-3 text-xs font-semibold text-slate-800 transition hover:bg-slate-100"
                      >
                        {action.actionLabel}
                      </Link>
                    </li>
                  );
                })}
              </ul>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
