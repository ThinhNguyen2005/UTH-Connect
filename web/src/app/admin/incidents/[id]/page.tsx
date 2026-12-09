"use client";

import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  ExternalLink,
  RefreshCw,
  Wrench,
} from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { fetchAllRows } from "@/utils/supabasePaged";
import {
  INCIDENT_OPEN_STATUSES,
  INCIDENT_REJECTION_PRESETS,
  INCIDENT_RESOLUTION_PRESETS,
  INCIDENT_SELECT_COLUMNS,
  describeIncidentAdminError,
  formatIncidentDateTime,
  getIncidentCategoryLabel,
  getIncidentSeverityMeta,
  getIncidentStatusMeta,
  isIncidentConflictError,
  isValidIncidentUuid,
  resolveIncidentImageUrls,
  type IncidentRecord,
} from "@/utils/incidentAdmin";

interface ReporterProfile {
  id: string;
  display_name: string | null;
  email: string | null;
  student_id: string | null;
}

interface IncidentLogEntry {
  id: string;
  from_status: string | null;
  to_status: string;
  note: string | null;
  created_at: string;
}

interface DuplicateCandidate {
  id: string;
  code: string;
  campus: string;
  room_code: string;
  title: string;
  status: string;
}

function SafeIncidentPhoto({
  src,
  alt,
  index,
}: {
  src: string;
  alt: string;
  index: number;
}) {
  const [failedSrc, setFailedSrc] = useState<string | null>(null);
  const failed = failedSrc === src;

  if (failed) {
    return (
      <div className="w-full h-56 rounded-lg bg-[#F1F5F9] flex items-center justify-center text-xs text-slate-600 tabular-nums">
        Không thể tải ảnh #{index + 1}.
      </div>
    );
  }

  return (
    <a
      href={src}
      target="_blank"
      rel="noopener noreferrer"
      className="group relative block rounded-lg bg-[#F1F5F9] overflow-hidden"
      title="Mở ảnh kích thước gốc ở tab mới"
    >
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img
        key={src}
        src={src}
        alt={alt}
        onError={() => setFailedSrc(src)}
        className="w-full max-h-80 object-contain mx-auto"
      />
      <span className="inline-flex items-center gap-1 absolute bottom-2 right-2 px-2 py-1 rounded bg-slate-900/80 text-white text-[10px] font-medium tabular-nums opacity-95 group-hover:opacity-100 transition">
        <span>Ảnh #{index + 1}</span>
        <ExternalLink className="w-3 h-3 stroke-[1.5]" aria-hidden="true" />
      </span>
    </a>
  );
}

function IncidentDetailContent() {
  const params = useParams<{ id: string }>();
  const incidentId = params?.id;

  const [incident, setIncident] = useState<IncidentRecord | null>(null);
  const [reporter, setReporter] = useState<ReporterProfile | null>(null);
  const [logs, setLogs] = useState<IncidentLogEntry[]>([]);
  const [candidates, setCandidates] = useState<DuplicateCandidate[]>([]);
  const [linkedOriginal, setLinkedOriginal] = useState<{
    id: string;
    code: string;
    title: string;
  } | null>(null);

  const [loading, setLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [reporterLoadError, setReporterLoadError] = useState(false);
  const [logsLoadError, setLogsLoadError] = useState(false);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<{
    kind: "success" | "error";
    text: string;
  } | null>(null);

  const [subMode, setSubMode] = useState<"NONE" | "REJECT" | "DUPLICATE">("NONE");
  const [note, setNote] = useState("");
  const [duplicateId, setDuplicateId] = useState("");
  const [loadWarning, setLoadWarning] = useState<string | null>(null);
  const running = useRef(false);
  const loadSeq = useRef(0);

  const loadDetail = useCallback(async () => {
    const seq = ++loadSeq.current;
    if (!incidentId || !isValidIncidentUuid(incidentId)) {
      setIncident(null);
      setReporter(null);
      setLogs([]);
      setCandidates([]);
      setLinkedOriginal(null);
      setReporterLoadError(false);
      setLogsLoadError(false);
      setLoadWarning(null);
      setLoadFailed(false);
      setLoading(false);
      return;
    }

    setLoading(true);
    setLoadFailed(false);
    try {
      const { data, error } = await supabaseBrowserClient
        .from("incident_reports")
        .select(INCIDENT_SELECT_COLUMNS)
        .eq("id", incidentId)
        .maybeSingle();

      if (seq !== loadSeq.current) return;
      if (error) {
        const code =
          typeof error === "object" && error !== null && "code" in error
            ? String((error as { code: unknown }).code)
            : "";
        if (code === "22P02") {
          setIncident(null);
          return;
        }
        throw error;
      }
      if (!data) {
        setIncident(null);
        return;
      }

      const record = data as IncidentRecord;

      const [profileRes, logRes, candidateRes, origRes] = await Promise.all([
        supabaseBrowserClient
          .from("profiles")
          .select("id, display_name, email, student_id")
          .eq("id", record.reporter_id)
          .maybeSingle(),
        supabaseBrowserClient
          .from("incident_status_logs")
          .select("id, from_status, to_status, note, created_at")
          .eq("incident_id", record.id)
          .order("created_at", { ascending: false }),
        record.status === "SUBMITTED"
          ? fetchAllRows<DuplicateCandidate>(async (from, to) => {
              const { data: openRows, error: openErr } =
                await supabaseBrowserClient
                  .from("incident_reports")
                  .select("id, code, campus, room_code, title, status")
                  .neq("id", record.id)
                  .in("status", INCIDENT_OPEN_STATUSES)
                  .order("created_at", { ascending: false })
                  .order("id", { ascending: true })
                  .range(from, to);
              return {
                data: (openRows as DuplicateCandidate[] | null) ?? null,
                error: openErr,
              };
            })
          : Promise.resolve({ data: [], error: null }),
        record.duplicate_of_id
          ? supabaseBrowserClient
              .from("incident_reports")
              .select("id, code, title")
              .eq("id", record.duplicate_of_id)
              .maybeSingle()
          : Promise.resolve({ data: null, error: null }),
      ]);

      if (seq !== loadSeq.current) return;
      // Commit primary and secondary data together so navigating never flashes stale details.
      setIncident(record);
      setReporter(
        profileRes.error
          ? null
          : ((profileRes.data as ReporterProfile | null) ?? null)
      );
      setLogs(
        logRes.error
          ? []
          : ((logRes.data as IncidentLogEntry[] | null) ?? [])
      );
      setCandidates(candidateRes.error ? [] : (candidateRes.data ?? []));
      setLinkedOriginal(
        origRes.error
          ? null
          : ((origRes.data as { id: string; code: string; title: string } | null) ??
              null)
      );
      setReporterLoadError(Boolean(profileRes.error));
      setLogsLoadError(Boolean(logRes.error));

      const partialErrors: string[] = [];
      if (profileRes.error) partialErrors.push("thông tin người báo cáo");
      if (logRes.error) partialErrors.push("lịch sử trạng thái");
      if (candidateRes.error) partialErrors.push("danh sách phiếu gộp trùng");
      if (origRes.error) partialErrors.push("thông tin phiếu gốc");
      if (partialErrors.length > 0) {
        setLoadWarning(`Không tải được ${partialErrors.join(", ")}. Hãy bấm Làm mới để thử lại.`);
      } else {
        setLoadWarning(null);
      }
    } catch {
      if (seq !== loadSeq.current) return;
      setLoadFailed(true);
      setLoadWarning("Không tải được chi tiết sự cố. Vui lòng thử lại.");
    } finally {
      if (seq === loadSeq.current) {
        setLoading(false);
      }
    }
  }, [incidentId]);

  useEffect(() => {
    setIncident(null);
    setReporter(null);
    setLogs([]);
    setCandidates([]);
    setLinkedOriginal(null);
    setReporterLoadError(false);
    setLogsLoadError(false);
    setSubMode("NONE");
    setNote("");
    setDuplicateId("");
    setNotice(null);
    setLoadWarning(null);
    void loadDetail();
  }, [loadDetail]);

  const sortedCandidates = useMemo(() => {
    if (!incident) return candidates;
    return [...candidates].sort((a, b) => {
      const aSameRoom =
        a.campus === incident.campus && a.room_code === incident.room_code ? 1 : 0;
      const bSameRoom =
        b.campus === incident.campus && b.room_code === incident.room_code ? 1 : 0;
      if (aSameRoom !== bSameRoom) return bSameRoom - aSameRoom;
      const aSameCampus = a.campus === incident.campus ? 1 : 0;
      const bSameCampus = b.campus === incident.campus ? 1 : 0;
      return bSameCampus - aSameCampus;
    });
  }, [candidates, incident]);

  const imageUrls = useMemo(
    () =>
      incident
        ? resolveIncidentImageUrls(
            supabaseBrowserClient.storage,
            incident.image_paths
          )
        : [],
    [incident]
  );

  const resolutionImageUrls = useMemo(
    () =>
      incident
        ? resolveIncidentImageUrls(
            supabaseBrowserClient.storage,
            incident.resolution_image_paths
          )
        : [],
    [incident]
  );

  async function transition(
    targetStatus:
      | "ACKNOWLEDGED"
      | "IN_PROGRESS"
      | "RESOLVED"
      | "REJECTED"
      | "DUPLICATE"
  ) {
    if (!incident || running.current || loading) return;
    const cleanNote = note.trim();

    if (
      (targetStatus === "RESOLVED" ||
        targetStatus === "REJECTED" ||
        targetStatus === "DUPLICATE") &&
      !cleanNote
    ) {
      setNotice({
        kind: "error",
        text: "Vui lòng chọn gợi ý nhanh hoặc nhập ghi chú xử lý.",
      });
      return;
    }

    if (targetStatus === "DUPLICATE" && !duplicateId.trim()) {
      setNotice({
        kind: "error",
        text: "Vui lòng chọn phiếu gốc bị trùng.",
      });
      return;
    }

    running.current = true;
    setBusy(true);
    setNotice(null);
    try {
      const { error } = await supabaseBrowserClient.rpc(
        "transition_incident_report",
        {
          p_incident_id: incident.id,
          p_expected_version: incident.row_version,
          p_target_status: targetStatus,
          p_note: cleanNote || null,
          p_duplicate_of_id:
            targetStatus === "DUPLICATE" ? duplicateId.trim() : null,
        }
      );

      if (error) {
        if (isIncidentConflictError(error)) {
          await loadDetail();
        }
        setNotice({ kind: "error", text: describeIncidentAdminError(error) });
        return;
      }

      setSubMode("NONE");
      setNote("");
      setDuplicateId("");
      await loadDetail();
      setNotice({
        kind: "success",
        text: `Đã chuyển trạng thái sang "${getIncidentStatusMeta(targetStatus).label}".`,
      });
    } catch {
      setNotice({
        kind: "error",
        text: "Không thể kết nối để cập nhật trạng thái. Vui lòng thử lại.",
      });
    } finally {
      running.current = false;
      setBusy(false);
    }
  }

  if (loading && !incident) {
    return (
      <div
        role="status"
        className="bg-white rounded-xl p-12 text-center text-xs text-slate-500 shadow-subtle"
      >
        Đang tải chi tiết báo cáo sự cố…
      </div>
    );
  }

  if (!incident) {
    return (
      <div className="max-w-2xl mx-auto bg-white rounded-xl p-10 text-center shadow-subtle space-y-3">
        <Wrench
          className="w-8 h-8 text-slate-400 stroke-[1.5] mx-auto"
          aria-hidden="true"
        />
        <h1 className="text-base font-bold text-slate-900">
          {loadFailed
            ? "Không tải được chi tiết sự cố"
            : "Không tìm thấy báo cáo sự cố"}
        </h1>
        <p className="text-xs text-slate-500">
          {loadFailed
            ? "Vui lòng kiểm tra kết nối mạng và thử tải lại."
            : "Phiếu không tồn tại hoặc bạn không có quyền truy cập."}
        </p>
        <div className="flex items-center justify-center gap-2 pt-1">
          {loadFailed && (
            <button
              type="button"
              onClick={() => void loadDetail()}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-slate-900 text-white text-xs font-semibold transition active:scale-[0.98]"
            >
              <RefreshCw className="w-3.5 h-3.5 stroke-[1.5]" aria-hidden="true" />
              <span>Thử lại</span>
            </button>
          )}
          <Link
            href="/admin/incidents"
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-800 text-xs font-semibold transition active:scale-[0.98]"
          >
            <ArrowLeft className="w-3.5 h-3.5 stroke-[1.5]" aria-hidden="true" />
            <span>Về danh sách sự cố</span>
          </Link>
        </div>
      </div>
    );
  }

  const sevMeta = getIncidentSeverityMeta(incident.severity);
  const statusMeta = getIncidentStatusMeta(incident.status);
  const reporterLabel = reporterLoadError
    ? "Không tải được thông tin người báo cáo"
    : reporter
    ? [reporter.display_name, reporter.student_id]
        .filter(Boolean)
        .join(" · ") ||
      reporter.email ||
      "Người dùng đã xác thực"
    : "Người dùng đã xác thực";

  return (
    <div className="space-y-5">
      {/* Top Bar */}
      <div className="flex items-center justify-between gap-3">
        <Link
          href="/admin/incidents"
          className="inline-flex items-center gap-1.5 py-1.5 text-xs font-semibold text-slate-600 hover:text-slate-900 transition"
        >
          <ArrowLeft className="w-3.5 h-3.5 stroke-[1.75]" aria-hidden="true" />
          <span>Quay lại danh sách sự cố</span>
        </Link>

        <button
          type="button"
          onClick={() => void loadDetail()}
          disabled={busy || loading}
          className="inline-flex items-center gap-1.5 rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-1.5 text-xs font-semibold text-slate-700 shadow-subtle transition active:scale-[0.98] disabled:opacity-50"
        >
          <RefreshCw
            className={`w-3.5 h-3.5 stroke-[1.5] ${loading ? "animate-spin" : ""}`}
            aria-hidden="true"
          />
          <span>Làm mới</span>
        </button>
      </div>

      {/* Feedback Banner */}
      {loadWarning && (
        <div role="alert" className="rounded-xl p-3.5 flex items-center gap-2.5 text-xs bg-red-50 text-red-800">
          <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0" aria-hidden="true" />
          <span className="leading-relaxed flex-1">{loadWarning}</span>
        </div>
      )}
      {notice && (
        <div
          role={notice.kind === "error" ? "alert" : "status"}
          className={`rounded-xl p-3.5 flex items-center gap-2.5 text-xs ${
            notice.kind === "success"
              ? "bg-emerald-50 text-emerald-900"
              : "bg-red-50 text-red-800"
          }`}
        >
          {notice.kind === "success" ? (
            <CheckCircle2 className="w-4 h-4 text-emerald-700 stroke-[1.75] shrink-0" aria-hidden="true" />
          ) : (
            <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0" aria-hidden="true" />
          )}
          <span className="leading-relaxed flex-1">{notice.text}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="px-2.5 py-1.5 rounded-lg text-[11px] font-semibold hover:bg-black/5 transition"
          >
            Đóng
          </button>
        </div>
      )}

      {/* Main 2-Column Layout */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left Column: Details & Inline Photos (7 cols) */}
        <div className="lg:col-span-7 min-w-0 space-y-5">
          {/* Core Report Card */}
          <section
            aria-label="Thông tin sự cố"
            className="bg-white rounded-xl p-5 sm:p-6 shadow-subtle space-y-4"
          >
            <div className="flex flex-wrap items-center gap-2">
              <span className="px-2.5 py-1 rounded bg-[#F1F5F9] text-slate-800 text-xs font-bold tabular-nums">
                {incident.code}
              </span>
              <span
                className={`px-2.5 py-1 rounded text-xs font-semibold ${sevMeta.badgeClass}`}
              >
                Mức độ: {sevMeta.label}
              </span>
              <span
                className={`px-2.5 py-1 rounded text-xs font-semibold ${statusMeta.badgeClass}`}
              >
                {statusMeta.label}
              </span>
              <span className="px-2.5 py-1 rounded bg-[#F8FAFC] text-slate-700 text-xs font-medium">
                {getIncidentCategoryLabel(incident.category)}
              </span>
            </div>

            <h1 className="text-lg sm:text-xl font-bold text-slate-900 tracking-tight leading-snug break-words">
              {incident.title}
            </h1>

            <dl className="grid grid-cols-1 sm:grid-cols-3 gap-3 bg-[#F8FAFC] rounded-lg p-3.5 text-xs">
              <div className="min-w-0">
                <dt className="text-slate-500 font-medium">Vị trí</dt>
                <dd className="mt-0.5 font-semibold text-slate-900 tabular-nums">
                  {incident.campus} · Phòng {incident.room_code}
                </dd>
                {incident.location_detail && (
                  <dd className="text-[11px] text-slate-600 mt-0.5 break-words">
                    {incident.location_detail}
                  </dd>
                )}
              </div>

              <div className="min-w-0">
                <dt className="text-slate-500 font-medium">Người báo cáo</dt>
                <dd className="mt-0.5 font-semibold text-slate-900 break-words">
                  {reporterLabel}
                </dd>
                {reporter?.email && reporter.display_name && (
                  <dd className="text-[11px] text-slate-600 break-all">
                    {reporter.email}
                  </dd>
                )}
                {incident.is_anonymous_public && (
                  <dd className="text-[11px] text-slate-500 mt-0.5">
                    Ẩn danh trên bảng tin công khai
                  </dd>
                )}
              </div>

              <div className="min-w-0">
                <dt className="text-slate-500 font-medium">Thời gian gửi</dt>
                <dd className="mt-0.5 font-semibold text-slate-900 tabular-nums">
                  {formatIncidentDateTime(incident.created_at)}
                </dd>
                {incident.resolved_at && (
                  <dd className="text-[11px] text-emerald-700 tabular-nums mt-0.5">
                    Xong: {formatIncidentDateTime(incident.resolved_at)}
                  </dd>
                )}
              </div>
            </dl>

            <div className="space-y-1.5">
              <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Mô tả chi tiết
              </h2>
              <p className="text-sm text-slate-700 whitespace-pre-wrap leading-relaxed break-words">
                {incident.description}
              </p>
            </div>

            {incident.resolution_note && (
              <div className="rounded-lg bg-emerald-50 p-3.5 text-xs text-emerald-900 space-y-1">
                <div className="font-semibold">Kết quả khắc phục</div>
                <p className="whitespace-pre-wrap leading-relaxed break-words">
                  {incident.resolution_note}
                </p>
              </div>
            )}

            {incident.rejection_reason && (
              <div className="rounded-lg bg-red-50 p-3.5 text-xs text-red-900 space-y-1">
                <div className="font-semibold">
                  {incident.status === "DUPLICATE"
                    ? "Ghi chú gộp trùng"
                    : "Lý do từ chối"}
                </div>
                <p className="whitespace-pre-wrap leading-relaxed break-words">
                  {incident.rejection_reason}
                </p>
                {linkedOriginal && (
                  <Link
                    href={`/admin/incidents/${linkedOriginal.id}`}
                    className="inline-flex items-center gap-1 font-semibold underline pt-1"
                  >
                    <span>
                      Xem phiếu gốc {linkedOriginal.code}: {linkedOriginal.title}
                    </span>
                  </Link>
                )}
              </div>
            )}
          </section>

          {/* Inline Photos Card — rendered directly on the page */}
          <section
            aria-label="Ảnh hiện trạng"
            className="bg-white rounded-xl p-5 sm:p-6 shadow-subtle space-y-3"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-sm font-bold text-slate-900 tabular-nums">
                Ảnh hiện trạng ({imageUrls.length})
              </h2>
              {imageUrls.length > 0 && (
                <span className="text-[11px] text-slate-500">
                  Nhấn vào ảnh để mở kích thước gốc
                </span>
              )}
            </div>

            {imageUrls.length === 0 ? (
              <div className="rounded-lg bg-[#F8FAFC] p-6 text-center text-xs text-slate-500">
                Người gửi không đính kèm ảnh hiện trạng.
              </div>
            ) : (
              <div
                className={`grid gap-3 ${
                  imageUrls.length > 1 ? "grid-cols-1 sm:grid-cols-2" : "grid-cols-1"
                }`}
              >
                {imageUrls.map((url, idx) => (
                  <SafeIncidentPhoto
                    key={`${url}-${idx}`}
                    src={url}
                    alt={`Ảnh hiện trạng ${incident.code} #${idx + 1}`}
                    index={idx}
                  />
                ))}
              </div>
            )}

            {resolutionImageUrls.length > 0 && (
              <div className="pt-3 space-y-2">
                <h3 className="text-xs font-semibold text-slate-700 tabular-nums">
                  Ảnh nghiệm thu ({resolutionImageUrls.length})
                </h3>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  {resolutionImageUrls.map((url, idx) => (
                    <SafeIncidentPhoto
                      key={`${url}-${idx}`}
                      src={url}
                      alt={`Ảnh nghiệm thu ${incident.code} #${idx + 1}`}
                      index={idx}
                    />
                  ))}
                </div>
              </div>
            )}
          </section>
        </div>

        {/* Right Column: Minimum-Click Operations & History (5 cols) */}
        <div className="lg:col-span-5 min-w-0 space-y-5">
          {/* Fast Action Card */}
          <section
            aria-label="Xử lý sự cố"
            className="bg-white rounded-xl p-5 sm:p-6 shadow-subtle space-y-4"
          >
            <h2 className="text-sm font-bold text-slate-900">Thao tác xử lý</h2>

            {/* Case 1: SUBMITTED -> 1-click Acknowledge, or inline Reject / Duplicate */}
            {incident.status === "SUBMITTED" && (
              <div className="space-y-3">
                <button
                  type="button"
                  disabled={busy || loading}
                  onClick={() => void transition("ACKNOWLEDGED")}
                  className="w-full rounded-lg bg-slate-900 hover:bg-slate-800 px-4 py-2.5 text-sm font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
                >
                  {busy ? "Đang cập nhật…" : "Tiếp nhận xử lý ngay"}
                </button>

                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    disabled={busy || loading}
                    aria-expanded={subMode === "REJECT"}
                    onClick={() => {
                      setSubMode(subMode === "REJECT" ? "NONE" : "REJECT");
                      setNote("");
                      setNotice(null);
                    }}
                    className={`rounded-lg px-3 py-2 text-xs font-semibold transition active:scale-[0.98] ${
                      subMode === "REJECT"
                        ? "bg-red-700 text-white"
                        : "bg-red-50 hover:bg-red-100 text-red-700"
                    }`}
                  >
                    Từ chối phiếu
                  </button>

                  <button
                    type="button"
                    disabled={busy || loading}
                    aria-expanded={subMode === "DUPLICATE"}
                    onClick={() => {
                      setSubMode(subMode === "DUPLICATE" ? "NONE" : "DUPLICATE");
                      setNote("");
                      setDuplicateId("");
                      setNotice(null);
                    }}
                    className={`rounded-lg px-3 py-2 text-xs font-semibold transition active:scale-[0.98] ${
                      subMode === "DUPLICATE"
                        ? "bg-slate-800 text-white"
                        : "bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700"
                    }`}
                  >
                    Gộp phiếu trùng
                  </button>
                </div>

                {subMode === "REJECT" && (
                  <div className="rounded-lg bg-[#F8FAFC] p-3.5 space-y-3">
                    <div className="space-y-1.5">
                      <span className="text-[11px] font-semibold text-slate-600">
                        Chọn nhanh lý do từ chối:
                      </span>
                      <div className="flex flex-wrap gap-1.5">
                        {INCIDENT_REJECTION_PRESETS.map((preset) => (
                          <button
                            key={preset}
                            type="button"
                            onClick={() => setNote(preset)}
                            className={`text-left px-2.5 py-1.5 rounded-lg text-[11px] font-medium transition active:scale-[0.98] ${
                              note === preset
                                ? "bg-slate-900 text-white"
                                : "bg-white text-slate-700 hover:bg-[#F1F5F9] shadow-subtle"
                            }`}
                          >
                            {preset}
                          </button>
                        ))}
                      </div>
                    </div>

                    <textarea
                      aria-label="Lý do từ chối"
                      rows={2}
                      maxLength={1000}
                      value={note}
                      onChange={(e) => setNote(e.target.value)}
                      placeholder="Hoặc nhập lý do cụ thể..."
                      className="w-full rounded-lg bg-white p-2.5 text-xs text-slate-900 placeholder:text-slate-500 shadow-subtle focus:outline-none focus:ring-1 focus:ring-slate-900"
                    />

                    <button
                      type="button"
                      disabled={busy || loading || !note.trim()}
                      onClick={() => void transition("REJECTED")}
                      className="w-full rounded-lg bg-red-700 hover:bg-red-800 px-3 py-2 text-xs font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
                    >
                      {busy ? "Đang gửi…" : "Xác nhận từ chối"}
                    </button>
                  </div>
                )}

                {subMode === "DUPLICATE" && (
                  <div className="rounded-lg bg-[#F8FAFC] p-3.5 space-y-3">
                    <label className="block text-xs font-medium text-slate-700">
                      Chọn phiếu gốc đang mở (ưu tiên cùng phòng):
                      <select
                        value={duplicateId}
                        onChange={(e) => {
                          const pickedId = e.target.value;
                          setDuplicateId(pickedId);
                          const match = sortedCandidates.find(
                            (c) => c.id === pickedId
                          );
                          if (
                            match &&
                            (!note.trim() ||
                              note.startsWith("Gộp trùng với phiếu "))
                          ) {
                            setNote(`Gộp trùng với phiếu ${match.code}.`);
                          }
                        }}
                        className="mt-1.5 w-full max-w-full rounded-lg bg-white px-3 py-2 text-xs text-slate-900 shadow-subtle focus:outline-none focus:ring-1 focus:ring-slate-900"
                      >
                        <option value="">-- Chọn phiếu gốc --</option>
                        {sortedCandidates.map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.code} · {c.campus} · {c.room_code} [
                            {getIncidentStatusMeta(c.status).label}] — {c.title}
                          </option>
                        ))}
                      </select>
                    </label>

                    <input
                      type="text"
                      aria-label="Ghi chú gộp trùng"
                      maxLength={1000}
                      value={note}
                      onChange={(e) => setNote(e.target.value)}
                      placeholder="Ghi chú gộp trùng..."
                      className="w-full rounded-lg bg-white px-3 py-2 text-xs text-slate-900 placeholder:text-slate-500 shadow-subtle focus:outline-none focus:ring-1 focus:ring-slate-900"
                    />

                    <button
                      type="button"
                      disabled={busy || loading || !duplicateId || !note.trim()}
                      onClick={() => void transition("DUPLICATE")}
                      className="w-full rounded-lg bg-slate-900 hover:bg-slate-800 px-3 py-2 text-xs font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
                    >
                      {busy ? "Đang gộp…" : "Xác nhận gộp trùng"}
                    </button>
                  </div>
                )}
              </div>
            )}

            {/* Case 2: ACKNOWLEDGED or REOPENED -> 1-click Start Processing */}
            {(incident.status === "ACKNOWLEDGED" ||
              incident.status === "REOPENED") && (
              <div className="space-y-2.5">
                <p className="text-xs text-slate-600 leading-relaxed">
                  Phiếu đã được tiếp nhận. Nhấn nút dưới đây ngay khi bắt đầu kiểm tra / sửa chữa tại hiện trường.
                </p>
                <button
                  type="button"
                  disabled={busy || loading}
                  onClick={() => void transition("IN_PROGRESS")}
                  className="w-full rounded-lg bg-slate-900 hover:bg-slate-800 px-4 py-2.5 text-sm font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
                >
                  {busy ? "Đang cập nhật…" : "Bắt đầu xử lý"}
                </button>
              </div>
            )}

            {/* Case 3: IN_PROGRESS -> Pre-opened Resolution with 1-click presets */}
            {incident.status === "IN_PROGRESS" && (
              <div className="space-y-3">
                <div className="space-y-1.5">
                  <span className="text-xs font-medium text-slate-600">
                    Chọn nhanh kết quả khắc phục:
                  </span>
                  <div className="flex flex-wrap gap-1.5">
                    {INCIDENT_RESOLUTION_PRESETS.map((preset) => (
                      <button
                        key={preset}
                        type="button"
                        onClick={() => setNote(preset)}
                        className={`text-left px-2.5 py-1.5 rounded-lg text-[11px] font-medium transition active:scale-[0.98] ${
                          note === preset
                            ? "bg-slate-900 text-white"
                            : "bg-[#F1F5F9] text-slate-700 hover:bg-[#E2E8F0]"
                        }`}
                      >
                        {preset}
                      </button>
                    ))}
                  </div>
                </div>

                <textarea
                  aria-label="Ghi chú khắc phục"
                  rows={3}
                  maxLength={1000}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="Nhập kết quả xử lý để thông báo cho người gửi..."
                  className="w-full rounded-lg bg-[#F1F5F9] p-3 text-xs text-slate-900 placeholder:text-slate-500 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
                />

                <button
                  type="button"
                  disabled={busy || loading || !note.trim()}
                  onClick={() => void transition("RESOLVED")}
                  className="w-full rounded-lg bg-slate-900 hover:bg-slate-800 px-4 py-2.5 text-sm font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
                >
                  {busy ? "Đang hoàn tất…" : "Hoàn tất khắc phục"}
                </button>
              </div>
            )}

            {/* Case 4: Terminal or awaiting reporter close */}
            {!["SUBMITTED", "ACKNOWLEDGED", "REOPENED", "IN_PROGRESS"].includes(
              incident.status
            ) && (
              <p className="text-xs text-slate-600 bg-[#F8FAFC] rounded-lg p-3.5 leading-relaxed">
                {incident.status === "RESOLVED"
                  ? "Sự cố đã được đánh dấu khắc phục và gửi thông báo cho người báo cáo xác nhận đóng phiếu."
                  : `Phiếu đang ở trạng thái "${statusMeta.label}", không cần thêm thao tác từ quản trị viên.`}
              </p>
            )}
          </section>

          {/* Timeline History Card */}
          <section
            aria-label="Lịch sử xử lý"
            className="bg-white rounded-xl p-5 sm:p-6 shadow-subtle space-y-3"
          >
            <h2 className="text-sm font-bold text-slate-900">Lịch sử trạng thái</h2>

            {logsLoadError ? (
              <p role="alert" className="text-xs text-red-700">
                Không tải được lịch sử trạng thái. Hãy bấm Làm mới để thử lại.
              </p>
            ) : logs.length === 0 ? (
              <p className="text-xs text-slate-500">Chưa có lịch sử ghi nhận.</p>
            ) : (
              <ul className="space-y-2.5">
                {logs.map((entry) => {
                  const toMeta = getIncidentStatusMeta(entry.to_status);
                  const fromMeta =
                    entry.from_status && entry.from_status !== entry.to_status
                      ? getIncidentStatusMeta(entry.from_status)
                      : null;
                  return (
                    <li
                      key={entry.id}
                      className="rounded-lg bg-[#F8FAFC] p-3 text-xs space-y-1"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex flex-wrap items-center gap-1.5">
                          {fromMeta && (
                            <>
                              <span className="text-[11px] font-medium text-slate-500">
                                {fromMeta.label}
                              </span>
                              <span className="text-[11px] text-slate-500" aria-hidden="true">
                                →
                              </span>
                            </>
                          )}
                          <span
                            className={`px-2 py-0.5 rounded text-[10px] font-semibold ${toMeta.badgeClass}`}
                          >
                            {toMeta.label}
                          </span>
                        </div>
                        <time
                          dateTime={entry.created_at}
                          className="text-[11px] text-slate-500 tabular-nums"
                        >
                          {formatIncidentDateTime(entry.created_at)}
                        </time>
                      </div>
                      {entry.note && (
                        <p className="text-slate-700 whitespace-pre-wrap break-words pt-0.5">
                          {entry.note}
                        </p>
                      )}
                    </li>
                  );
                })}
              </ul>
            )}
          </section>
        </div>
      </div>
    </div>
  );
}

export default function AdminIncidentDetailPage() {
  return (
    <AdminLayout>
      <IncidentDetailContent />
    </AdminLayout>
  );
}
