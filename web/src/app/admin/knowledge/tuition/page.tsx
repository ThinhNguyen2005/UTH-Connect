"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { ArrowLeft, ExternalLink, RefreshCw } from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { getErrorMessage } from "@/utils/errorMessage";
import { isValidOfficialDaotaoUrl } from "@/utils/uthKnowledgeAdmin";
import { fetchAllRows } from "@/utils/supabasePaged";
import {
  formatTuitionCohort,
  getTuitionAdminError,
  groupTuitionRates,
  MAX_TUITION_JSON_LENGTH,
  parseTuitionDraft,
  toTuitionImportRpcArgs,
  toTuitionReviewRpcArgs,
  TUITION_LANGUAGE_LABELS,
  TUITION_PROGRAM_LABELS,
  TUITION_STATUS_LABELS,
  type TuitionDraft,
  type TuitionMutationResult,
  type TuitionRate,
  type TuitionRateRow,
  type TuitionSource,
  type TuitionSourceGroup,
} from "@/utils/uthTuitionAdmin";

const SECONDARY_BUTTON = "inline-flex items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 min-h-[44px] text-sm font-medium text-slate-800 hover:bg-slate-50 disabled:opacity-50";
const PRIMARY_BUTTON = "inline-flex items-center justify-center gap-2 rounded-lg bg-teal-800 px-4 py-2.5 min-h-[44px] text-sm font-medium text-white hover:bg-teal-900 disabled:opacity-50";

function SourceMetadata({ source }: { source: TuitionSource }) {
  return (
    <div className="space-y-2">
      <h3 className="font-semibold text-slate-900">{source.title}</h3>
      <dl className="grid gap-x-6 gap-y-2 text-sm text-slate-700 sm:grid-cols-2">
        <div>
          <dt className="font-medium">Mã nguồn</dt>
          <dd className="break-all">{source.id}</dd>
        </div>
        <div>
          <dt className="font-medium">Số hiệu / phiên bản</dt>
          <dd>{source.revision}</dd>
        </div>
        <div>
          <dt className="font-medium">Ngày văn bản</dt>
          <dd>{source.source_date}</dd>
        </div>
        <div>
          <dt className="font-medium">Tài liệu gốc</dt>
          <dd>
            {isValidOfficialDaotaoUrl(source.source_url) ? (
              <a className="inline-flex min-h-[44px] items-center gap-1 text-teal-800 font-medium underline" href={source.source_url} target="_blank" rel="noopener noreferrer">
                Mở nguồn chính thức <ExternalLink aria-hidden="true" className="w-4 h-4" />
              </a>
            ) : <span>URL nguồn không hợp lệ</span>}
          </dd>
        </div>
        <div className="sm:col-span-2">
          <dt className="font-medium">SHA-256 (tệp gốc)</dt>
          <dd className="break-all font-mono text-xs">{source.source_sha256}</dd>
        </div>
      </dl>
    </div>
  );
}

function RatesTable({ rates }: { rates: TuitionRate[] }) {
  return (
    <div className="overflow-x-auto rounded-lg border border-slate-200">
      <table className="w-full text-sm text-left text-slate-700">
        <caption className="sr-only">Đơn giá học phí đại học theo năm học và khóa</caption>
        <thead className="bg-slate-50 text-xs font-semibold">
          <tr className="border-b border-slate-200">
            <th scope="col" className="px-3 py-3 whitespace-nowrap">Năm học</th>
            <th scope="col" className="px-3 py-3 whitespace-nowrap">Khóa</th>
            <th scope="col" className="px-3 py-3">Chương trình</th>
            <th scope="col" className="px-3 py-3">Ngôn ngữ học phần</th>
            <th scope="col" className="px-3 py-3 text-right whitespace-nowrap">VNĐ/tín chỉ</th>
            <th scope="col" className="px-3 py-3">Vị trí nguồn</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-200">
          {rates.map((rate) => (
            <tr key={rate.id}>
              <td className="px-3 py-3 whitespace-nowrap">{rate.academic_year_start}–{rate.academic_year_start + 1}</td>
              <td className="px-3 py-3 whitespace-nowrap">{formatTuitionCohort(rate)}</td>
              <td className="px-3 py-3">{TUITION_PROGRAM_LABELS[rate.program]}</td>
              <td className="px-3 py-3">{TUITION_LANGUAGE_LABELS[rate.module_language]}</td>
              <td className="px-3 py-3 text-right tabular-nums font-semibold text-slate-900">{new Intl.NumberFormat("vi-VN").format(rate.amount_vnd)}</td>
              <td className="px-3 py-3">{rate.section}, tr. {rate.source_page}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

type ReviewIntent = { sourceId: string; decision: "APPROVED" | "WITHDRAWN" };

function SourceCard({
  group, busy, intent, checked, onIntent, onCheck, onConfirm,
}: {
  group: TuitionSourceGroup;
  busy: boolean;
  intent: ReviewIntent | null;
  checked: boolean;
  onIntent: (intent: ReviewIntent | null) => void;
  onCheck: (checked: boolean) => void;
  onConfirm: () => void;
}) {
  const selected = intent?.sourceId === group.source.id;
  const canApprove = group.reviewStatus === "DRAFT";
  const canWithdraw = group.reviewStatus !== "WITHDRAWN";
  const statusStyle = group.reviewStatus === "DRAFT" ? "bg-amber-50 text-amber-900" :
    group.reviewStatus === "APPROVED" ? "bg-emerald-50 text-emerald-900" : "bg-slate-100 text-slate-800";
  return (
    <article className="space-y-4 rounded-xl border border-slate-200 bg-white p-4 sm:p-5">
      <div className="flex flex-wrap items-center gap-2 text-xs">
        <span className={`rounded px-2 py-1 font-semibold ${statusStyle}`}>{TUITION_STATUS_LABELS[group.reviewStatus]}</span>
        <span className="text-slate-600">{group.rates.length} dòng · Đại học</span>
        {group.reviewedAt && <span className="text-slate-600">Duyệt/thu hồi: {group.reviewedAt.slice(0, 10)}</span>}
      </div>
      <SourceMetadata source={group.source} />
      <RatesTable rates={group.rates} />
      {selected && intent ? (
        <fieldset className="space-y-3 rounded-lg border border-slate-300 bg-slate-50 p-4">
          <legend className="px-1 text-sm font-semibold text-slate-900">
            {intent.decision === "APPROVED" ? "Xác nhận duyệt toàn bộ nguồn" : "Xác nhận thu hồi nguồn"}
          </legend>
          <label className="flex min-h-[44px] items-start gap-3 text-sm text-slate-800">
            <input type="checkbox" checked={checked} disabled={busy} onChange={(event) => onCheck(event.target.checked)} className="mt-1 h-5 w-5 shrink-0 accent-teal-800" />
            {intent.decision === "APPROVED"
              ? "Tôi đã đối chiếu đúng tệp gốc, SHA-256, năm học, phạm vi khóa, chương trình, ngôn ngữ và từng đơn giá. Sau duyệt, Buddy được phép dùng toàn bộ nguồn này."
              : "Tôi hiểu sau thu hồi, toàn bộ đơn giá từ nguồn này không còn được Buddy dùng để trả lời."}
          </label>
          <div className="flex flex-wrap gap-2">
            <button type="button" disabled={busy || !checked} onClick={onConfirm} className={PRIMARY_BUTTON}>
              {intent.decision === "APPROVED" ? "Duyệt và công bố" : "Xác nhận thu hồi"}
            </button>
            <button type="button" disabled={busy} onClick={() => onIntent(null)} className={SECONDARY_BUTTON}>Hủy</button>
          </div>
        </fieldset>
      ) : (
        <div className="flex flex-wrap gap-2">
          {canApprove && <button type="button" disabled={busy} onClick={() => onIntent({ sourceId: group.source.id, decision: "APPROVED" })} className={PRIMARY_BUTTON}>Duyệt nguồn</button>}
          {canWithdraw && <button type="button" disabled={busy} onClick={() => onIntent({ sourceId: group.source.id, decision: "WITHDRAWN" })} className={SECONDARY_BUTTON}>Thu hồi nguồn</button>}
        </div>
      )}
    </article>
  );
}

function firstMutationResult(data: unknown): TuitionMutationResult {
  if (!Array.isArray(data) || data.length !== 1) throw new Error("Phản hồi không hợp lệ; hãy làm mới để kiểm tra trạng thái thật.");
  const row = data[0] as TuitionMutationResult;
  if (!row || typeof row.source_id !== "string" || !Object.hasOwn(TUITION_STATUS_LABELS, row.review_status) || !Number.isInteger(row.rate_count)) {
    throw new Error("Phản hồi không hợp lệ; hãy làm mới để kiểm tra trạng thái thật.");
  }
  return row;
}

export default function TuitionKnowledgePage() {
  const [raw, setRaw] = useState("");
  const [preview, setPreview] = useState<TuitionDraft | null>(null);
  const [groups, setGroups] = useState<TuitionSourceGroup[]>([]);
  const [loading, setLoading] = useState(true);
  const [action, setAction] = useState<"import" | "review" | null>(null);
  const [fileLoading, setFileLoading] = useState(false);
  const [listError, setListError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [reviewIntent, setReviewIntent] = useState<ReviewIntent | null>(null);
  const [reviewChecked, setReviewChecked] = useState(false);
  const busyRef = useRef(false);
  const listSeq = useRef(0);
  const fileSeq = useRef(0);
  const fileInputRef = useRef<HTMLInputElement>(null);
  const mounted = useRef(false);
  const busy = action !== null || fileLoading;

  const loadRates = useCallback(async () => {
    const seq = ++listSeq.current;
    setLoading(true);
    setListError(null);
    setReviewIntent(null);
    setReviewChecked(false);
    try {
      const { data, error: rpcError } = await fetchAllRows<TuitionRateRow>(async (from, to) => {
        if (seq !== listSeq.current) return { data: null, error: new Error("Danh sách đã thay đổi.") };
        const result = await supabaseBrowserClient.rpc("admin_list_uth_tuition_rates")
          .order("source_id").order("rate_id").range(from, to);
        if (!result.error && !Array.isArray(result.data)) {
          return { data: null, error: new Error("Phản hồi danh sách không hợp lệ.") };
        }
        return { data: result.data as TuitionRateRow[] | null, error: result.error };
      });
      if (seq !== listSeq.current) return;
      if (rpcError) throw rpcError;
      setGroups(groupTuitionRates(data));
    } catch (err) {
      if (seq === listSeq.current) setListError(getTuitionAdminError(err, "Không thể tải biểu học phí. Vui lòng thử lại."));
    } finally {
      if (seq === listSeq.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    mounted.current = true;
    void loadRates();
    return () => {
      mounted.current = false;
      listSeq.current += 1;
      fileSeq.current += 1;
    };
  }, [loadRates]);

  function replaceRaw(text: string) {
    setRaw(text);
    setPreview(null);
    setError(null);
    setNotice(null);
  }

  async function readFile(file: File | undefined) {
    if (!file || busyRef.current) return;
    replaceRaw("");
    if (!file.name.toLowerCase().endsWith(".json") || file.size > MAX_TUITION_JSON_LENGTH) {
      setError("Chỉ chọn tệp .json không quá 128 KiB.");
      return;
    }
    const seq = ++fileSeq.current;
    setFileLoading(true);
    try {
      const content = await file.text();
      if (seq === fileSeq.current) replaceRaw(content);
    } catch {
      if (seq === fileSeq.current) setError("Không đọc được tệp JSON.");
    } finally {
      if (seq === fileSeq.current) setFileLoading(false);
    }
  }

  function showPreview(event: React.FormEvent) {
    event.preventDefault();
    if (busy || busyRef.current) return;
    setError(null);
    setNotice(null);
    try {
      setPreview(parseTuitionDraft(raw));
    } catch (err) {
      setPreview(null);
      setError(getErrorMessage(err, "Dữ liệu nhập chưa hợp lệ."));
    }
  }

  async function saveDraft() {
    if (!preview || busy || busyRef.current) return;
    busyRef.current = true;
    setAction("import");
    setError(null);
    setNotice(null);
    try {
      const { data, error: rpcError } = await supabaseBrowserClient.rpc("admin_import_uth_tuition_draft", toTuitionImportRpcArgs(preview));
      if (rpcError) throw rpcError;
      const result = firstMutationResult(data);
      if (!mounted.current) return;
      setRaw("");
      setPreview(null);
      if (fileInputRef.current) fileInputRef.current.value = "";
      setNotice(result.review_status === "DRAFT"
        ? `Đã lưu ${result.rate_count} dòng dưới dạng bản nháp; Buddy chưa sử dụng nguồn này.`
        : `Nguồn đã tồn tại: ${TUITION_STATUS_LABELS[result.review_status]}, ${result.rate_count} dòng. Không thay đổi dữ liệu.`);
      await loadRates();
    } catch (err) {
      if (mounted.current) setError(getTuitionAdminError(err, "Chưa xác nhận được bản nháp. Hãy làm mới trước khi thử lại."));
    } finally {
      busyRef.current = false;
      if (mounted.current) setAction(null);
    }
  }

  function chooseReview(intent: ReviewIntent | null) {
    setReviewIntent(intent);
    setReviewChecked(false);
  }

  async function confirmReview() {
    if (!reviewIntent || !reviewChecked || busy || busyRef.current || loading || listError) return;
    busyRef.current = true;
    setAction("review");
    setError(null);
    setNotice(null);
    try {
      const { data, error: rpcError } = await supabaseBrowserClient.rpc("admin_review_uth_tuition_source", toTuitionReviewRpcArgs(reviewIntent.sourceId, reviewIntent.decision));
      if (rpcError) throw rpcError;
      const result = firstMutationResult(data);
      if (!mounted.current) return;
      setNotice(`${TUITION_STATUS_LABELS[result.review_status]} nguồn ${result.source_id} (${result.rate_count} dòng).`);
      await loadRates();
    } catch (err) {
      if (mounted.current) {
        setError(getTuitionAdminError(err, "Chưa xác nhận được trạng thái nguồn. Hãy làm mới trước khi thử lại."));
        setReviewChecked(false);
      }
    } finally {
      busyRef.current = false;
      if (mounted.current) setAction(null);
    }
  }

  return (
    <AdminLayout>
      <div className="space-y-6">
        <header className="space-y-2">
          <Link href="/admin/knowledge" className="inline-flex min-h-[44px] items-center gap-2 text-sm font-medium text-teal-800">
            <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Tri thức UTH Buddy
          </Link>
          <h1 className="admin-heading text-2xl font-bold text-slate-900">Biểu học phí theo tín chỉ</h1>
          <p className="text-sm text-slate-600">Nhập bảng giá đại học từ văn bản chính thức, kiểm tra từng phạm vi và duyệt độc lập. Không nhập học phí vào các đoạn trích quy chế chung.</p>
        </header>

        {error && <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">{error}</div>}
        {notice && <div role="status" className="rounded-lg border border-teal-200 bg-teal-50 px-4 py-3 text-sm text-teal-900">{notice}</div>}

        <section aria-labelledby="tuition-import" className="space-y-4 rounded-xl border border-slate-200 bg-white p-4 sm:p-5">
          <h2 id="tuition-import" className="text-lg font-semibold text-slate-900">1. Nhập bản nháp</h2>
          <p className="text-sm text-slate-600">Chọn tệp JSON theo mẫu biểu học phí đã chuẩn bị hoặc dán nội dung. Tệp chỉ đọc tại trình duyệt cho đến khi bạn bấm lưu bản nháp.</p>
          <form onSubmit={showPreview} className="space-y-3">
            <label className="block text-sm font-medium text-slate-800">
              Tệp biểu học phí (.json)
              <input type="file" accept=".json,application/json" ref={fileInputRef} disabled={busy} onChange={(event) => void readFile(event.target.files?.[0])}
                className="mt-1 block w-full min-h-[44px] rounded-lg border border-slate-300 px-2 py-2 text-sm file:mr-3 file:rounded file:border-0 file:bg-slate-100 file:px-3 file:py-1.5 file:text-slate-800 disabled:opacity-50" />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Nội dung JSON
              <textarea rows={8} value={raw} maxLength={MAX_TUITION_JSON_LENGTH} disabled={busy}
                onChange={(event) => {
                  replaceRaw(event.target.value);
                  if (fileInputRef.current) fileInputRef.current.value = "";
                }}
                className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 font-mono text-sm"
                placeholder={'{"source":{"id":"…","title":"…","source_url":"…","revision":"…","source_date":"…","source_sha256":"…"},"rates":[…]}'}
              />
            </label>
            <button type="submit" disabled={busy || !raw.trim()} className={SECONDARY_BUTTON}>{fileLoading ? "Đang đọc tệp..." : "Kiểm tra dữ liệu và xem trước"}</button>
          </form>
          <details className="rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
            <summary className="flex min-h-[44px] cursor-pointer items-center font-medium">Các trường trong mẫu JSON</summary>
            <p>Nguồn gồm id, title, source_url, revision, source_date (YYYY-MM-DD), source_sha256 (SHA-256 của tệp gốc).</p>
            <p className="mt-2">Mỗi dòng gồm id, academic_year_start, cohort_min, cohort_max (biên có thể null, không đồng thời null), program (STANDARD, ADVANCED, ENGLISH), module_language (NOT_APPLICABLE, VI, EN), level (UNDERGRADUATE), amount_vnd, source_page và section.</p>
            <p className="mt-2">Đơn giá là số nguyên 1–100.000.000 VNĐ/tín chỉ; mục nguồn tối đa 64 ký tự. Nguồn không chứa trạng thái APPROVED; chỉ quản trị viên duyệt nguồn đã lưu được công bố.</p>
          </details>
          {preview && (
            <div className="space-y-3 rounded-lg border border-teal-200 bg-teal-50/30 p-4">
              <h3 className="font-semibold text-slate-900">Xem trước {preview.rates.length} dòng — chưa lưu</h3>
              <SourceMetadata source={preview.source} />
              <RatesTable rates={preview.rates} />
              <p className="text-sm text-slate-700">Kiểm tra cấu trúc đã đạt; chưa xác minh nội dung văn bản. Lưu chỉ tạo bản nháp, không công bố.</p>
              <button type="button" disabled={busy} onClick={() => void saveDraft()} className={PRIMARY_BUTTON}>{action === "import" ? "Đang lưu..." : "Lưu bản nháp"}</button>
            </div>
          )}
        </section>

        <section aria-labelledby="tuition-review" aria-busy={loading} className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 id="tuition-review" className="text-lg font-semibold text-slate-900">2. Đối chiếu và duyệt nguồn</h2>
              <p className="text-sm text-slate-600">Duyệt toàn bộ biểu giá theo nguồn. Dùng mã nguồn và mã dòng mới khi chỉnh sửa; thu hồi phiên bản sai trước khi duyệt nguồn thay thế.</p>
            </div>
            <button type="button" disabled={busy || loading} onClick={() => void loadRates()} className={SECONDARY_BUTTON}>
              <RefreshCw aria-hidden="true" className={`h-4 w-4 ${loading ? "animate-spin motion-reduce:animate-none" : ""}`} /> Làm mới
            </button>
          </div>
          {listError && <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">{listError} Hãy làm mới trước khi duyệt.</div>}
          {loading && <p role="status" className="rounded-lg border border-slate-200 bg-white p-4 text-sm text-slate-700">Đang tải danh sách biểu học phí...</p>}
          {!loading && !listError && groups.length === 0 && <p className="rounded-lg border border-slate-200 bg-white p-4 text-sm text-slate-700">Chưa có nguồn biểu học phí. Nhập tệp JSON ở bước 1 để bắt đầu.</p>}
          {!loading && !listError && groups.map((group) => (
            <SourceCard key={group.source.id} group={group} busy={busy} intent={reviewIntent} checked={reviewChecked}
              onIntent={chooseReview} onCheck={setReviewChecked} onConfirm={() => void confirmReview()} />
          ))}
        </section>
      </div>
    </AdminLayout>
  );
}
