"use client";

import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  CheckCircle2,
  ExternalLink,
  FilePlus2,
  Loader2,
  Pencil,
  RefreshCw,
  Search,
  X,
  XCircle,
} from "lucide-react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { getErrorMessage } from "@/utils/errorMessage";
import {
  focusInitialModalElement,
  restoreFocus,
  trapModalFocusKeyDown,
} from "@/utils/modalFocus";
import {
  ALL_FACETS,
  buildKnowledgeSlugId,
  COHORT_LABELS,
  computeTextSha256Hex,
  extractLocalRegulationPassages,
  FACET_LABELS,
  foldKnowledgeVietnamese,
  isPassageActiveWithinFreshnessWindow,
  PROCEDURE_LABELS,
  shouldFallbackToLocalDrafter,
  toEditKnowledgePassageRpcArgs,
  toSaveKnowledgeDraftRpcArgs,
  validateDocumentDraftForm,
  validateSinglePassageEdit,
  type KnowledgeCohortScope,
  type KnowledgeFacet,
  type KnowledgeGapRow,
  type KnowledgeGapStatus,
  type KnowledgePassageRow,
  type KnowledgeProcedureOrTopic,
} from "@/utils/uthKnowledgeAdmin";

type WorkspaceTab = "gaps" | "drafts" | "corpus";
type ModalMode = "ai_draft" | "edit_passage" | null;

const TAB_ORDER: readonly WorkspaceTab[] = ["gaps", "drafts", "corpus"];

function formatDateVn(iso: string | null | undefined): string {
  if (!iso) return "—";
  const parsed = Date.parse(iso);
  if (!Number.isFinite(parsed)) return "—";
  return new Intl.DateTimeFormat("vi-VN", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  }).format(new Date(parsed));
}

export default function AdminKnowledgePage() {
  const [activeTab, setActiveTab] = useState<WorkspaceTab>("gaps");
  const [gaps, setGaps] = useState<KnowledgeGapRow[]>([]);
  const [passages, setPassages] = useState<KnowledgePassageRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyKey, setBusyKey] = useState<string | null>(null);

  const [gapStatusFilter, setGapStatusFilter] = useState<"ALL" | KnowledgeGapStatus>("OPEN");
  const [corpusStatusFilter, setCorpusStatusFilter] = useState<"APPROVED" | "WITHDRAWN" | "ALL">("APPROVED");
  const [searchQuery, setSearchQuery] = useState("");

  const [modalMode, setModalMode] = useState<ModalMode>(null);
  const [modalError, setModalError] = useState<string | null>(null);
  const [modalSubmitting, setModalSubmitting] = useState(false);

  const [draftTitle, setDraftTitle] = useState("");
  const [draftUrl, setDraftUrl] = useState("https://daotao.ut.edu.vn/");
  const [draftVersion, setDraftVersion] = useState("");
  const [draftCohort, setDraftCohort] = useState<KnowledgeCohortScope>("ALL_ACTIVE");
  const [draftRawText, setDraftRawText] = useState("");
  const [linkedGap, setLinkedGap] = useState<KnowledgeGapRow | null>(null);

  const [editingPassage, setEditingPassage] = useState<KnowledgePassageRow | null>(null);
  const [editSection, setEditSection] = useState("");
  const [editExcerpt, setEditExcerpt] = useState("");
  const [editProcedure, setEditProcedure] = useState<KnowledgeProcedureOrTopic>("ACADEMIC_REGULATION_PHASE2");
  const [editCohort, setEditCohort] = useState<KnowledgeCohortScope>("ALL_ACTIVE");
  const [editFacets, setEditFacets] = useState<KnowledgeFacet[]>(["GENERAL"]);
  const [editKeywords, setEditKeywords] = useState("");

  const requestSeqRef = useRef(0);
  const dialogRef = useRef<HTMLDialogElement>(null);
  const closeDialogBtnRef = useRef<HTMLButtonElement>(null);
  const lastTriggerRef = useRef<HTMLElement | null>(null);
  const tabRefs = useRef<Record<WorkspaceTab, HTMLButtonElement | null>>({
    gaps: null,
    drafts: null,
    corpus: null,
  });

  const loadWorkspace = useCallback(async () => {
    const seq = ++requestSeqRef.current;
    setLoading(true);
    setError(null);
    try {
      const [gapsRes, passagesRes] = await Promise.all([
        supabaseBrowserClient.rpc("admin_list_uth_knowledge_gaps", { p_status: null }),
        supabaseBrowserClient.rpc("admin_list_uth_knowledge_passages", { p_review_status: null }),
      ]);
      if (seq !== requestSeqRef.current) return;
      if (gapsRes.error) throw gapsRes.error;
      if (passagesRes.error) throw passagesRes.error;
      setGaps(Array.isArray(gapsRes.data) ? (gapsRes.data as KnowledgeGapRow[]) : []);
      setPassages(Array.isArray(passagesRes.data) ? (passagesRes.data as KnowledgePassageRow[]) : []);
    } catch (err: unknown) {
      if (seq !== requestSeqRef.current) return;
      setError(getErrorMessage(err, "Không thể tải dữ liệu quản trị tri thức UTH Buddy."));
    } finally {
      if (seq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    void loadWorkspace();
  }, [loadWorkspace]);

  const closeModal = useCallback((shouldRestoreFocus = true) => {
    const dialog = dialogRef.current;
    if (dialog?.open && typeof dialog.close === "function") {
      dialog.close();
    }
    setModalMode(null);
    setModalError(null);
    setLinkedGap(null);
    setEditingPassage(null);
    if (shouldRestoreFocus) {
      restoreFocus(lastTriggerRef.current);
    }
  }, []);

  useEffect(() => {
    if (!modalMode) return;
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (!dialog.open && typeof dialog.showModal === "function") {
      dialog.showModal();
    }
    focusInitialModalElement(dialog, closeDialogBtnRef.current);
  }, [modalMode]);

  const openNewDraftModal = (trigger: HTMLElement | null, gap?: KnowledgeGapRow) => {
    lastTriggerRef.current = trigger;
    setLinkedGap(gap ?? null);
    setDraftTitle("");
    setDraftUrl("https://daotao.ut.edu.vn/");
    setDraftVersion("");
    setDraftCohort(gap?.detected_cohort ?? "ALL_ACTIVE");
    setDraftRawText("");
    setModalError(null);
    setModalMode("ai_draft");
  };

  const openEditPassageModal = (trigger: HTMLElement | null, row: KnowledgePassageRow) => {
    lastTriggerRef.current = trigger;
    setEditingPassage(row);
    setEditSection(row.section);
    setEditExcerpt(row.excerpt);
    setEditProcedure(row.procedure_or_topic);
    setEditCohort(row.passage_cohort_scope ?? row.cohort_scope);
    setEditFacets(row.covered_facets.length > 0 ? row.covered_facets : ["GENERAL"]);
    setEditKeywords(row.search_keywords);
    setModalError(null);
    setModalMode("edit_passage");
  };

  const handleTabKeyDown = (event: React.KeyboardEvent, current: WorkspaceTab) => {
    const idx = TAB_ORDER.indexOf(current);
    let nextIdx = -1;
    if (event.key === "ArrowRight") nextIdx = (idx + 1) % TAB_ORDER.length;
    else if (event.key === "ArrowLeft") nextIdx = (idx - 1 + TAB_ORDER.length) % TAB_ORDER.length;
    else if (event.key === "Home") nextIdx = 0;
    else if (event.key === "End") nextIdx = TAB_ORDER.length - 1;
    if (nextIdx >= 0) {
      event.preventDefault();
      const target = TAB_ORDER[nextIdx];
      setActiveTab(target);
      tabRefs.current[target]?.focus();
    }
  };

  const handleGapStatus = async (fingerprint: string, nextStatus: KnowledgeGapStatus) => {
    if (busyKey !== null) return;
    setBusyKey(`gap:${fingerprint}`);
    setError(null);
    setNotice(null);
    try {
      const { error: rpcErr } = await supabaseBrowserClient.rpc("admin_set_uth_knowledge_gap_status", {
        p_fingerprint: fingerprint,
        p_status: nextStatus,
      });
      if (rpcErr) throw rpcErr;
      setNotice(
        nextStatus === "DISMISSED"
          ? "Đã đánh dấu bỏ qua câu hỏi thiếu nguồn."
          : "Đã cập nhật trạng thái lỗ hổng kiến thức.",
      );
      await loadWorkspace();
    } catch (err: unknown) {
      setError(getErrorMessage(err, "Không thể cập nhật trạng thái câu hỏi."));
    } finally {
      setBusyKey(null);
    }
  };

  const handleReviewPassage = async (
    row: KnowledgePassageRow,
    decision: "APPROVED" | "WITHDRAWN",
  ) => {
    if (busyKey !== null) return;
    setBusyKey(`passage:${row.passage_id}`);
    setError(null);
    setNotice(null);
    try {
      let embeddedNote = "";
      const edgeRes = await supabaseBrowserClient.functions.invoke("student-assistant-drafter", {
        body: {
          action: "review",
          passageId: row.passage_id,
          decision,
        },
      });

      if (edgeRes.error) {
        if (!shouldFallbackToLocalDrafter(edgeRes.error)) {
          throw edgeRes.error;
        }
        const { error: rpcErr } = await supabaseBrowserClient.rpc("admin_review_uth_knowledge_passage", {
          p_passage_id: row.passage_id,
          p_decision: decision,
          p_resolve_gap_fingerprint: null,
        });
        if (rpcErr) throw rpcErr;
      } else if (edgeRes.data && typeof edgeRes.data === "object") {
        const hasEmbedding = (edgeRes.data as { hasEmbedding?: boolean }).hasEmbedding === true;
        if (decision === "APPROVED" && hasEmbedding) {
          embeddedNote = " (đã đồng bộ vector ngữ nghĩa Viettel AI)";
        }
      }

      setNotice(
        decision === "APPROVED"
          ? `Đã phê duyệt đoạn trích "${row.section}" vào kho UTH Buddy${embeddedNote}.`
          : `Đã thu hồi đoạn trích "${row.section}" khỏi luồng trả lời sinh viên.`,
      );
      await loadWorkspace();
    } catch (err: unknown) {
      setError(getErrorMessage(err, "Không thể cập nhật trạng thái kiểm duyệt đoạn trích."));
    } finally {
      setBusyKey(null);
    }
  };

  const switchToDraftsTabSafely = () => {
    closeModal(false);
    setActiveTab("drafts");
    setTimeout(() => {
      tabRefs.current.drafts?.focus();
    }, 0);
  };

  const handleSubmitAiDraft = async (event: React.FormEvent) => {
    event.preventDefault();
    if (modalSubmitting) return;
    const validationErr = validateDocumentDraftForm({
      title: draftTitle,
      sourceUrl: draftUrl,
      version: draftVersion,
      cohortScope: draftCohort,
      rawText: draftRawText,
    });
    if (validationErr) {
      setModalError(validationErr);
      return;
    }

    setModalSubmitting(true);
    setModalError(null);
    setNotice(null);
    try {
      const edgeRes = await supabaseBrowserClient.functions.invoke("student-assistant-drafter", {
        body: {
          action: "draft",
          title: draftTitle.trim(),
          sourceUrl: draftUrl.trim(),
          version: draftVersion.trim(),
          defaultCohortScope: draftCohort,
          rawText: draftRawText.trim(),
          gapFingerprint: linkedGap?.fingerprint ?? null,
          targetQuestion: linkedGap?.sample_query ?? null,
        },
      });

      if (!edgeRes.error && edgeRes.data && typeof edgeRes.data === "object") {
        const payload = edgeRes.data as {
          usedGroq?: boolean;
          embeddedCount?: number;
          passages?: unknown[];
        };
        const count = Array.isArray(payload.passages) ? payload.passages.length : 0;
        const sourceLabel = payload.usedGroq ? "Groq AI nguyên văn" : "bộ tách Điều/Khoản máy chủ";
        const vecLabel =
          typeof payload.embeddedCount === "number" && payload.embeddedCount > 0
            ? `, đã nhúng sẵn ${payload.embeddedCount} vector`
            : "";
        switchToDraftsTabSafely();
        setNotice(`Đã lưu ${count} đoạn trích vào Hàng đợi nháp (${sourceLabel}${vecLabel}). Vui lòng kiểm tra và bấm Phê duyệt.`);
        await loadWorkspace();
        return;
      }

      if (edgeRes.error && !shouldFallbackToLocalDrafter(edgeRes.error)) {
        throw edgeRes.error;
      }

      const sha = await computeTextSha256Hex(draftRawText);
      const docId = buildKnowledgeSlugId("src", draftTitle, sha.slice(0, 8));
      const localPassages = extractLocalRegulationPassages({
        documentId: docId,
        title: draftTitle,
        rawText: draftRawText,
        cohortScope: draftCohort,
        sha256: sha,
        targetQuestion: linkedGap?.sample_query,
      });
      if (localPassages.length === 0) {
        setModalError("Không tìm thấy đoạn văn bản nguyên văn hợp lệ (25–300 ký tự, không chứa link/SĐT/email).");
        return;
      }

      const rpcArgs = toSaveKnowledgeDraftRpcArgs({
        documentId: docId,
        title: draftTitle,
        sourceUrl: draftUrl,
        version: draftVersion,
        sourceSha256: sha,
        cohortScope: draftCohort,
        passages: localPassages,
        gapFingerprint: linkedGap?.fingerprint ?? null,
      });
      const { error: rpcErr } = await supabaseBrowserClient.rpc("admin_save_uth_knowledge_draft", rpcArgs);
      if (rpcErr) throw rpcErr;

      switchToDraftsTabSafely();
      setNotice(
        `Đã tách theo cấu trúc Điều/Khoản cục bộ và lưu ${localPassages.length} đoạn vào Hàng đợi nháp. Vui lòng kiểm tra trước khi Phê duyệt.`,
      );
      await loadWorkspace();
    } catch (err: unknown) {
      setModalError(getErrorMessage(err, "Không thể tạo bản nháp quy chế."));
    } finally {
      setModalSubmitting(false);
    }
  };

  const handleSubmitPassageEdit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!editingPassage || modalSubmitting) return;
    const validationErr = validateSinglePassageEdit({
      section: editSection,
      excerpt: editExcerpt,
      procedureOrTopic: editProcedure,
      cohortScope: editCohort,
      coveredFacets: editFacets,
      searchKeywords: editKeywords,
    });
    if (validationErr) {
      setModalError(validationErr);
      return;
    }

    setModalSubmitting(true);
    setModalError(null);
    try {
      const rpcArgs = toEditKnowledgePassageRpcArgs(editingPassage.passage_id, {
        section: editSection,
        excerpt: editExcerpt,
        procedureOrTopic: editProcedure,
        cohortScope: editCohort,
        coveredFacets: editFacets,
        searchKeywords: editKeywords,
      });
      const { error: rpcErr } = await supabaseBrowserClient.rpc(
        "admin_edit_uth_knowledge_passage_draft",
        rpcArgs,
      );
      if (rpcErr) throw rpcErr;

      switchToDraftsTabSafely();
      setNotice(`Đã lưu chỉnh sửa "${editSection.trim()}" về trạng thái Nháp chờ phê duyệt lại.`);
      await loadWorkspace();
    } catch (err: unknown) {
      setModalError(getErrorMessage(err, "Không thể lưu chỉnh sửa đoạn trích."));
    } finally {
      setModalSubmitting(false);
    }
  };

  const openGapCount = useMemo(() => gaps.filter((g) => g.status === "OPEN").length, [gaps]);
  const draftPassages = useMemo(() => passages.filter((p) => p.review_status === "DRAFT"), [passages]);
  const approvedCount = useMemo(() => passages.filter((p) => p.review_status === "APPROVED").length, [passages]);
  const normalizedSearch = useMemo(() => foldKnowledgeVietnamese(searchQuery), [searchQuery]);

  const visibleGaps = useMemo(() => {
    return gaps.filter((g) => {
      if (gapStatusFilter !== "ALL" && g.status !== gapStatusFilter) return false;
      if (!normalizedSearch) return true;
      return foldKnowledgeVietnamese(`${g.sample_query} ${g.fingerprint}`).includes(normalizedSearch);
    });
  }, [gaps, gapStatusFilter, normalizedSearch]);

  const visibleDrafts = useMemo(() => {
    if (!normalizedSearch) return draftPassages;
    return draftPassages.filter((p) =>
      foldKnowledgeVietnamese(`${p.document_title} ${p.section} ${p.excerpt} ${p.search_keywords}`).includes(
        normalizedSearch,
      ),
    );
  }, [draftPassages, normalizedSearch]);

  const visibleCorpus = useMemo(() => {
    return passages.filter((p) => {
      if (p.review_status === "DRAFT") return false;
      if (corpusStatusFilter !== "ALL" && p.review_status !== corpusStatusFilter) return false;
      if (!normalizedSearch) return true;
      return foldKnowledgeVietnamese(`${p.document_title} ${p.section} ${p.excerpt} ${p.version}`).includes(
        normalizedSearch,
      );
    });
  }, [passages, corpusStatusFilter, normalizedSearch]);

  const toggleEditFacet = (facet: KnowledgeFacet) => {
    setEditFacets((prev) =>
      prev.includes(facet) ? prev.filter((item) => item !== facet) : [...prev, facet],
    );
  };

  const parentDocRestrictedCohort =
    editingPassage && editingPassage.document_cohort_scope !== "ALL_ACTIVE"
      ? editingPassage.document_cohort_scope
      : null;

  return (
    <AdminLayout>
      <div className="space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div>
            <h1 className="admin-heading text-2xl font-bold text-slate-900 tracking-tight">
              Tri thức UTH Buddy
            </h1>
            <p className="mt-1 text-sm text-slate-600">
              Theo dõi câu hỏi quy chế chưa có nguồn, bóc tách văn bản chính thức vào hàng đợi nháp và phê duyệt 1 chạm.
            </p>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => void loadWorkspace()}
              disabled={loading || busyKey !== null}
              className="inline-flex items-center gap-1.5 px-3.5 py-2.5 min-h-[44px] rounded-lg border border-slate-200 bg-white text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 transition"
            >
              <RefreshCw aria-hidden="true" className={`w-4 h-4 stroke-[1.5] ${loading ? "animate-spin" : ""}`} />
              <span>Làm mới</span>
            </button>
            <button
              type="button"
              disabled={busyKey !== null}
              onClick={(e) => openNewDraftModal(e.currentTarget)}
              className="inline-flex items-center gap-1.5 px-4 py-2.5 min-h-[44px] rounded-lg bg-slate-900 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50 transition"
            >
              <FilePlus2 aria-hidden="true" className="w-4 h-4 stroke-[1.5]" />
              <span>Soạn nháp quy chế</span>
            </button>
          </div>
        </div>

        {error && (
          <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
            {error}
          </div>
        )}
        {notice && (
          <div role="status" className="rounded-lg border border-teal-200 bg-teal-50 px-4 py-3 text-sm text-teal-900">
            {notice}
          </div>
        )}

        <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-3 border-b border-slate-200 pb-3">
          <div role="tablist" aria-label="Phân khu tri thức UTH Buddy" className="flex flex-wrap items-center gap-1.5">
            <button
              ref={(el) => {
                tabRefs.current.gaps = el;
              }}
              id="tab-gaps"
              type="button"
              role="tab"
              tabIndex={activeTab === "gaps" ? 0 : -1}
              aria-selected={activeTab === "gaps"}
              aria-controls="panel-gaps"
              onKeyDown={(e) => handleTabKeyDown(e, "gaps")}
              onClick={() => setActiveTab("gaps")}
              className={`inline-flex items-center gap-2 px-3.5 py-2 min-h-[44px] rounded-lg text-sm font-medium transition ${
                activeTab === "gaps"
                  ? "bg-teal-50 text-teal-900 ring-1 ring-inset ring-teal-200"
                  : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
              }`}
            >
              <span>Lỗ hổng kiến thức</span>
              <span className="px-2 py-0.5 rounded bg-white text-xs font-semibold tabular-nums text-slate-700 ring-1 ring-inset ring-slate-200">
                {openGapCount}
              </span>
            </button>

            <button
              ref={(el) => {
                tabRefs.current.drafts = el;
              }}
              id="tab-drafts"
              type="button"
              role="tab"
              tabIndex={activeTab === "drafts" ? 0 : -1}
              aria-selected={activeTab === "drafts"}
              aria-controls="panel-drafts"
              onKeyDown={(e) => handleTabKeyDown(e, "drafts")}
              onClick={() => setActiveTab("drafts")}
              className={`inline-flex items-center gap-2 px-3.5 py-2 min-h-[44px] rounded-lg text-sm font-medium transition ${
                activeTab === "drafts"
                  ? "bg-teal-50 text-teal-900 ring-1 ring-inset ring-teal-200"
                  : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
              }`}
            >
              <span>Hàng đợi nháp</span>
              <span className="px-2 py-0.5 rounded bg-white text-xs font-semibold tabular-nums text-slate-700 ring-1 ring-inset ring-slate-200">
                {draftPassages.length}
              </span>
            </button>

            <button
              ref={(el) => {
                tabRefs.current.corpus = el;
              }}
              id="tab-corpus"
              type="button"
              role="tab"
              tabIndex={activeTab === "corpus" ? 0 : -1}
              aria-selected={activeTab === "corpus"}
              aria-controls="panel-corpus"
              onKeyDown={(e) => handleTabKeyDown(e, "corpus")}
              onClick={() => setActiveTab("corpus")}
              className={`inline-flex items-center gap-2 px-3.5 py-2 min-h-[44px] rounded-lg text-sm font-medium transition ${
                activeTab === "corpus"
                  ? "bg-teal-50 text-teal-900 ring-1 ring-inset ring-teal-200"
                  : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
              }`}
            >
              <span>Kho đã duyệt</span>
              <span className="px-2 py-0.5 rounded bg-white text-xs font-semibold tabular-nums text-slate-700 ring-1 ring-inset ring-slate-200">
                {approvedCount}
              </span>
            </button>
          </div>

          <div className="relative w-full md:w-72">
            <Search aria-hidden="true" className="w-4 h-4 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Lọc theo câu hỏi, điều khoản..."
              aria-label="Lọc danh sách tri thức"
              className="w-full min-h-[44px] pl-9 pr-3 py-2 rounded-lg border border-slate-300 bg-white text-sm text-slate-900 placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-teal-700"
            />
          </div>
        </div>

        {activeTab === "gaps" && (
          <section
            id="panel-gaps"
            role="tabpanel"
            aria-labelledby="tab-gaps"
            className="space-y-3"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className="text-xs text-slate-600">
                Chỉ ghi nhận câu hỏi quy chế đã ẩn danh PII khi trợ lý trả lời thiếu căn cứ. Dữ liệu chat của sinh viên không bao giờ tự động đưa vào kho trả lời.
              </p>
              <div className="flex flex-wrap items-center gap-1.5">
                {(["OPEN", "RESOLVED", "DISMISSED", "ALL"] as const).map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => setGapStatusFilter(st)}
                    className={`px-3 py-2 min-h-[44px] rounded-lg text-xs font-medium transition ${
                      gapStatusFilter === st
                        ? "bg-slate-900 text-white"
                        : "bg-white text-slate-700 border border-slate-200 hover:bg-slate-50"
                    }`}
                  >
                    {st === "OPEN"
                      ? "Đang mở"
                      : st === "RESOLVED"
                        ? "Đã bổ sung"
                        : st === "DISMISSED"
                          ? "Đã bỏ qua"
                          : "Tất cả"}
                  </button>
                ))}
              </div>
            </div>

            {loading ? (
              <div className="rounded-xl bg-white p-8 text-sm text-slate-600 border border-slate-200">
                Đang tải danh sách câu hỏi thiếu nguồn...
              </div>
            ) : visibleGaps.length === 0 ? (
              <div className="rounded-xl bg-white p-8 text-sm text-slate-600 border border-slate-200">
                Chưa có câu hỏi thiếu nguồn nào trong bộ lọc này.
              </div>
            ) : (
              <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white">
                <table className="w-full text-left border-collapse">
                  <thead>
                    <tr className="border-b border-slate-200 bg-slate-50 text-xs font-semibold text-slate-700">
                      <th className="py-3 px-4">Câu hỏi mẫu (đã lọc PII)</th>
                      <th className="py-3 px-3">Khóa</th>
                      <th className="py-3 px-3 text-right">Lượt gặp</th>
                      <th className="py-3 px-3">Gần nhất</th>
                      <th className="py-3 px-3">Trạng thái</th>
                      <th className="py-3 px-4 text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200 text-sm">
                    {visibleGaps.map((gap) => {
                      const isRowLocked = busyKey !== null;
                      return (
                        <tr key={gap.fingerprint} className="hover:bg-slate-50/80">
                          <td className="py-3.5 px-4 max-w-md">
                            <div className="font-medium text-slate-900">{gap.sample_query}</div>
                            <div className="mt-0.5 text-xs text-slate-500">
                              Nhóm khóa mục: {gap.fingerprint}
                            </div>
                          </td>
                          <td className="py-3.5 px-3 whitespace-nowrap text-xs font-medium text-slate-700">
                            {COHORT_LABELS[gap.detected_cohort]}
                          </td>
                          <td className="py-3.5 px-3 whitespace-nowrap text-right font-semibold tabular-nums text-slate-900">
                            {gap.hit_count}
                          </td>
                          <td className="py-3.5 px-3 whitespace-nowrap text-xs tabular-nums text-slate-600">
                            {formatDateVn(gap.last_seen_at)}
                          </td>
                          <td className="py-3.5 px-3 whitespace-nowrap">
                            <span
                              className={`inline-flex px-2 py-0.5 rounded text-xs font-medium ${
                                gap.status === "OPEN"
                                  ? "bg-amber-50 text-amber-800"
                                  : gap.status === "RESOLVED"
                                    ? "bg-emerald-50 text-emerald-800"
                                    : "bg-slate-100 text-slate-700"
                              }`}
                            >
                              {gap.status === "OPEN"
                                ? "Cần bổ sung"
                                : gap.status === "RESOLVED"
                                  ? "Đã bổ sung"
                                  : "Đã bỏ qua"}
                            </span>
                          </td>
                          <td className="py-3.5 px-4 whitespace-nowrap text-right">
                            <div className="inline-flex items-center justify-end gap-2">
                              {gap.status !== "RESOLVED" && (
                                <button
                                  type="button"
                                  disabled={isRowLocked}
                                  onClick={(e) => openNewDraftModal(e.currentTarget, gap)}
                                  className="px-3 py-2 min-h-[44px] rounded-lg bg-slate-900 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50 transition"
                                >
                                  Soạn nháp bổ sung
                                </button>
                              )}
                              {gap.status === "OPEN" ? (
                                <button
                                  type="button"
                                  disabled={isRowLocked}
                                  onClick={() => void handleGapStatus(gap.fingerprint, "DISMISSED")}
                                  className="px-3 py-2 min-h-[44px] rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 transition"
                                >
                                  Bỏ qua
                                </button>
                              ) : (
                                <button
                                  type="button"
                                  disabled={isRowLocked}
                                  onClick={() => void handleGapStatus(gap.fingerprint, "OPEN")}
                                  className="px-3 py-2 min-h-[44px] rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 transition"
                                >
                                  Mở lại
                                </button>
                              )}
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        )}

        {activeTab === "drafts" && (
          <section
            id="panel-drafts"
            role="tabpanel"
            aria-labelledby="tab-drafts"
            className="space-y-3"
          >
            <p className="text-xs text-slate-600">
              Các đoạn trích ở trạng thái Nháp hoàn toàn ẩn với sinh viên. Hãy đối chiếu nguyên văn và từ khóa chỉ mục với văn bản gốc trước khi bấm Phê duyệt.
            </p>
            {loading ? (
              <div className="rounded-xl bg-white p-8 text-sm text-slate-600 border border-slate-200">
                Đang tải hàng đợi bản nháp...
              </div>
            ) : visibleDrafts.length === 0 ? (
              <div className="rounded-xl bg-white p-8 text-sm text-slate-600 border border-slate-200">
                Không có đoạn trích nào đang chờ phê duyệt. Bấm &ldquo;Soạn nháp quy chế&rdquo; để bóc tách văn bản mới.
              </div>
            ) : (
              <div className="space-y-3">
                {visibleDrafts.map((row) => {
                  const isThisRowBusy = busyKey === `passage:${row.passage_id}`;
                  const isAnyBusy = busyKey !== null;
                  return (
                    <article
                      key={row.passage_id}
                      className="rounded-xl border border-slate-200 bg-white p-4 sm:p-5 space-y-3"
                    >
                      <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-2">
                        <div className="space-y-1">
                          <div className="flex flex-wrap items-center gap-2 text-xs">
                            <span className="px-2 py-0.5 rounded bg-amber-50 text-amber-800 font-semibold">
                              Bản nháp (DRAFT)
                            </span>
                            <span className="px-2 py-0.5 rounded bg-slate-100 text-slate-700 font-medium">
                              {COHORT_LABELS[row.cohort_scope]}
                            </span>
                            <span className="px-2 py-0.5 rounded bg-slate-100 text-slate-700 font-medium">
                              {PROCEDURE_LABELS[row.procedure_or_topic]}
                            </span>
                            <span className="text-slate-600">
                              {row.has_embedding ? "Đã nhúng vector ngữ nghĩa" : "Chỉ mục từ khóa FTS (tự nhúng khi duyệt)"}
                            </span>
                          </div>
                          <h2 className="text-base font-semibold text-slate-900">
                            {row.document_title} · <span className="text-slate-700">{row.section}</span>
                          </h2>
                          <div className="flex flex-wrap items-center gap-3 text-xs text-slate-600">
                            <span>Phiên bản: {row.version}</span>
                            <a
                              href={row.source_url}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="inline-flex items-center gap-1 text-teal-800 hover:underline font-medium"
                            >
                              <span>Đối chiếu văn bản gốc</span>
                              <ExternalLink aria-hidden="true" className="w-3.5 h-3.5" />
                            </a>
                          </div>
                        </div>

                        <div className="flex flex-wrap items-center gap-2 shrink-0">
                          <button
                            type="button"
                            disabled={isAnyBusy}
                            onClick={() => void handleReviewPassage(row, "APPROVED")}
                            className="inline-flex items-center gap-1.5 px-3.5 py-2 min-h-[44px] rounded-lg bg-teal-800 text-xs font-semibold text-white hover:bg-teal-900 disabled:opacity-50 transition"
                          >
                            {isThisRowBusy ? (
                              <Loader2 aria-hidden="true" className="w-4 h-4 animate-spin" />
                            ) : (
                              <CheckCircle2 aria-hidden="true" className="w-4 h-4 stroke-[1.75]" />
                            )}
                            <span>Phê duyệt</span>
                          </button>
                          <button
                            type="button"
                            disabled={isAnyBusy}
                            onClick={(e) => openEditPassageModal(e.currentTarget, row)}
                            className="inline-flex items-center gap-1.5 px-3 py-2 min-h-[44px] rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 transition"
                          >
                            <Pencil aria-hidden="true" className="w-3.5 h-3.5" />
                            <span>Chỉnh sửa</span>
                          </button>
                          <button
                            type="button"
                            disabled={isAnyBusy}
                            onClick={() => void handleReviewPassage(row, "WITHDRAWN")}
                            className="inline-flex items-center gap-1.5 px-3 py-2 min-h-[44px] rounded-lg border border-red-200 bg-white text-xs font-medium text-red-700 hover:bg-red-50 disabled:opacity-50 transition"
                          >
                            <XCircle aria-hidden="true" className="w-3.5 h-3.5" />
                            <span>Thu hồi</span>
                          </button>
                        </div>
                      </div>

                      <blockquote className="rounded-lg bg-slate-50 border-l-4 border-teal-700 px-4 py-3 text-sm text-slate-900 leading-relaxed">
                        {row.excerpt}
                      </blockquote>

                      <div className="space-y-1 text-xs text-slate-600">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div>
                            Khía cạnh: {row.covered_facets.map((f) => FACET_LABELS[f] ?? f).join(", ")}
                          </div>
                          <div className="tabular-nums">{row.excerpt.length}/300 ký tự</div>
                        </div>
                        {row.search_keywords && (
                          <div className="text-slate-500">
                            Từ khóa chỉ mục FTS: <span className="font-mono">{row.search_keywords}</span>
                          </div>
                        )}
                      </div>
                    </article>
                  );
                })}
              </div>
            )}
          </section>
        )}

        {activeTab === "corpus" && (
          <section
            id="panel-corpus"
            role="tabpanel"
            aria-labelledby="tab-corpus"
            className="space-y-3"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className="text-xs text-slate-600">
                Các đoạn trích Đã duyệt có hiệu lực trong vòng 90 ngày kể từ lần xác minh gần nhất trên UTH Buddy.
              </p>
              <div className="flex flex-wrap items-center gap-1.5">
                {(["APPROVED", "WITHDRAWN", "ALL"] as const).map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => setCorpusStatusFilter(st)}
                    className={`px-3 py-2 min-h-[44px] rounded-lg text-xs font-medium transition ${
                      corpusStatusFilter === st
                        ? "bg-slate-900 text-white"
                        : "bg-white text-slate-700 border border-slate-200 hover:bg-slate-50"
                    }`}
                  >
                    {st === "APPROVED" ? "Đang duyệt" : st === "WITHDRAWN" ? "Đã thu hồi" : "Tất cả"}
                  </button>
                ))}
              </div>
            </div>

            {loading ? (
              <div className="rounded-xl bg-white p-8 text-sm text-slate-600 border border-slate-200">
                Đang tải kho tri thức...
              </div>
            ) : visibleCorpus.length === 0 ? (
              <div className="rounded-xl bg-white p-8 text-sm text-slate-600 border border-slate-200">
                Không có đoạn trích nào khớp bộ lọc.
              </div>
            ) : (
              <div className="space-y-3">
                {visibleCorpus.map((row) => {
                  const isAnyBusy = busyKey !== null;
                  const isLiveActive = isPassageActiveWithinFreshnessWindow(row);
                  return (
                    <article
                      key={row.passage_id}
                      className="rounded-xl border border-slate-200 bg-white p-4 sm:p-5 space-y-2.5"
                    >
                      <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-2">
                        <div className="space-y-1">
                          <div className="flex flex-wrap items-center gap-2 text-xs">
                            <span
                              className={`px-2 py-0.5 rounded font-semibold ${
                                row.review_status !== "APPROVED"
                                  ? "bg-slate-100 text-slate-700"
                                  : isLiveActive
                                    ? "bg-emerald-50 text-emerald-800"
                                    : "bg-amber-50 text-amber-800"
                              }`}
                            >
                              {row.review_status !== "APPROVED"
                                ? "Đã thu hồi"
                                : isLiveActive
                                  ? "Đang áp dụng"
                                  : "Quá hạn 90 ngày — Cần làm mới xác minh"}
                            </span>
                            <span className="px-2 py-0.5 rounded bg-slate-100 text-slate-700 font-medium">
                              {COHORT_LABELS[row.cohort_scope]}
                            </span>
                            <span className="text-slate-600 tabular-nums">
                              Xác minh: {formatDateVn(row.verified_at)}
                            </span>
                            <span className="text-slate-600">
                              {row.has_embedding ? "Hybrid Vector + FTS" : "FTS + Trigram"}
                            </span>
                          </div>
                          <h2 className="text-sm font-semibold text-slate-900">
                            {row.document_title} · <span className="text-slate-700">{row.section}</span>
                          </h2>
                        </div>

                        <div className="flex flex-wrap items-center gap-2 shrink-0">
                          <button
                            type="button"
                            disabled={isAnyBusy}
                            onClick={() => void handleReviewPassage(row, "APPROVED")}
                            className="px-3 py-2 min-h-[44px] rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 transition"
                          >
                            {row.review_status === "APPROVED" ? "Làm mới xác minh" : "Khôi phục duyệt"}
                          </button>
                          <button
                            type="button"
                            disabled={isAnyBusy}
                            onClick={(e) => openEditPassageModal(e.currentTarget, row)}
                            className="px-3 py-2 min-h-[44px] rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 transition"
                          >
                            Sửa sang nháp
                          </button>
                          {row.review_status === "APPROVED" && (
                            <button
                              type="button"
                              disabled={isAnyBusy}
                              onClick={() => void handleReviewPassage(row, "WITHDRAWN")}
                              className="px-3 py-2 min-h-[44px] rounded-lg border border-red-200 bg-white text-xs font-medium text-red-700 hover:bg-red-50 disabled:opacity-50 transition"
                            >
                              Thu hồi
                            </button>
                          )}
                        </div>
                      </div>

                      <p className="text-sm text-slate-800 leading-relaxed">{row.excerpt}</p>
                    </article>
                  );
                })}
              </div>
            )}
          </section>
        )}

        {modalMode && (
          <dialog
            ref={dialogRef}
            aria-modal="true"
            aria-label={modalMode === "ai_draft" ? "Soạn nháp quy chế từ văn bản gốc" : "Chỉnh sửa đoạn trích nháp"}
            onCancel={(e) => {
              e.preventDefault();
              if (!modalSubmitting) closeModal(true);
            }}
            onKeyDown={(e) => {
              if (!dialogRef.current || modalSubmitting) return;
              trapModalFocusKeyDown(
                e,
                dialogRef.current,
                typeof document !== "undefined" ? (document.activeElement as HTMLElement | null) : null,
                () => closeModal(true),
              );
            }}
            onClick={(e) => {
              if (e.target === e.currentTarget && !modalSubmitting) closeModal(true);
            }}
            className="w-[calc(100%-1.5rem)] max-w-2xl rounded-2xl bg-white p-0 shadow-ambient backdrop:bg-slate-900/40"
          >
            <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4">
              <div>
                <h2 className="text-base font-bold text-slate-900">
                  {modalMode === "ai_draft" ? "Bóc tách văn bản chính thức vào hàng đợi nháp" : "Chỉnh sửa đoạn trích quy chế"}
                </h2>
                {linkedGap && modalMode === "ai_draft" && (
                  <p className="mt-0.5 text-xs text-teal-800">
                    Đang bổ sung nguồn cho câu hỏi: &ldquo;{linkedGap.sample_query}&rdquo;
                  </p>
                )}
              </div>
              <button
                ref={closeDialogBtnRef}
                type="button"
                disabled={modalSubmitting}
                aria-label="Đóng hộp thoại"
                onClick={() => closeModal(true)}
                className="flex h-11 w-11 items-center justify-center rounded-lg text-slate-600 hover:bg-slate-100 disabled:opacity-50"
              >
                <X aria-hidden="true" className="w-5 h-5" />
              </button>
            </div>

            {modalMode === "ai_draft" ? (
              <form onSubmit={(e) => void handleSubmitAiDraft(e)} className="p-5 space-y-4">
                {modalError && (
                  <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
                    {modalError}
                  </div>
                )}

                <div>
                  <label htmlFor="draft-title" className="block text-xs font-semibold text-slate-800 mb-1">
                    Tiêu đề văn bản chính thức
                  </label>
                  <input
                    id="draft-title"
                    type="text"
                    required
                    maxLength={160}
                    value={draftTitle}
                    onChange={(e) => setDraftTitle(e.target.value)}
                    placeholder="VD: Thông báo quy định tổ chức và thu học phí học kỳ hè 2026"
                    className="w-full min-h-[44px] px-3 py-2 rounded-lg border border-slate-300 text-sm text-slate-900 placeholder:text-slate-500"
                  />
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label htmlFor="draft-url" className="block text-xs font-semibold text-slate-800 mb-1">
                      URL gốc trên daotao.ut.edu.vn
                    </label>
                    <input
                      id="draft-url"
                      type="url"
                      required
                      value={draftUrl}
                      onChange={(e) => setDraftUrl(e.target.value)}
                      placeholder="https://daotao.ut.edu.vn/..."
                      className="w-full min-h-[44px] px-3 py-2 rounded-lg border border-slate-300 text-sm text-slate-900 placeholder:text-slate-500"
                    />
                  </div>
                  <div className="grid grid-cols-2 gap-2">
                    <div>
                      <label htmlFor="draft-version" className="block text-xs font-semibold text-slate-800 mb-1">
                        Số hiệu / Phiên bản
                      </label>
                      <input
                        id="draft-version"
                        type="text"
                        required
                        maxLength={40}
                        value={draftVersion}
                        onChange={(e) => setDraftVersion(e.target.value)}
                        placeholder="TB-512/2026"
                        className="w-full min-h-[44px] px-3 py-2 rounded-lg border border-slate-300 text-sm text-slate-900 placeholder:text-slate-500"
                      />
                    </div>
                    <div>
                      <label htmlFor="draft-cohort" className="block text-xs font-semibold text-slate-800 mb-1">
                        Khóa áp dụng
                      </label>
                      <select
                        id="draft-cohort"
                        value={draftCohort}
                        onChange={(e) => setDraftCohort(e.target.value as KnowledgeCohortScope)}
                        className="w-full min-h-[44px] px-2.5 py-2 rounded-lg border border-slate-300 bg-white text-sm text-slate-900"
                      >
                        <option value="ALL_ACTIVE">Toàn khóa</option>
                        <option value="K2021_K2025">K2021–K2025</option>
                        <option value="K2026_PLUS">K2026+</option>
                      </select>
                    </div>
                  </div>
                </div>

                <div>
                  <div className="flex items-center justify-between mb-1">
                    <label htmlFor="draft-raw-text" className="text-xs font-semibold text-slate-800">
                      Nội dung văn bản gốc (AI chỉ được phép cắt nguyên văn từ nội dung này)
                    </label>
                    <span className="text-xs tabular-nums text-slate-600">{draftRawText.trim().length}/12000</span>
                  </div>
                  <textarea
                    id="draft-raw-text"
                    rows={7}
                    required
                    maxLength={12000}
                    value={draftRawText}
                    onChange={(e) => setDraftRawText(e.target.value)}
                    placeholder="Dán nội dung Điều / Khoản từ PDF hoặc thông báo chính thức của trường..."
                    className="w-full p-3 rounded-lg border border-slate-300 text-sm text-slate-900 placeholder:text-slate-500"
                  />
                </div>

                <div className="flex items-center justify-end gap-2 pt-2 border-t border-slate-200">
                  <button
                    type="button"
                    disabled={modalSubmitting}
                    onClick={() => closeModal(true)}
                    className="px-4 py-2.5 min-h-[44px] rounded-lg border border-slate-200 bg-white text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    Hủy
                  </button>
                  <button
                    type="submit"
                    disabled={modalSubmitting}
                    className="inline-flex items-center gap-2 px-4 py-2.5 min-h-[44px] rounded-lg bg-slate-900 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
                  >
                    {modalSubmitting && <Loader2 aria-hidden="true" className="w-4 h-4 animate-spin" />}
                    <span>Bóc tách vào Hàng đợi nháp</span>
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={(e) => void handleSubmitPassageEdit(e)} className="p-5 space-y-4">
                {modalError && (
                  <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
                    {modalError}
                  </div>
                )}

                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                  <div>
                    <label htmlFor="edit-section" className="block text-xs font-semibold text-slate-800 mb-1">
                      Điều / Khoản (tối đa 80 ký tự)
                    </label>
                    <input
                      id="edit-section"
                      type="text"
                      required
                      maxLength={80}
                      value={editSection}
                      onChange={(e) => setEditSection(e.target.value)}
                      className="w-full min-h-[44px] px-3 py-2 rounded-lg border border-slate-300 text-sm text-slate-900"
                    />
                  </div>
                  <div>
                    <label htmlFor="edit-procedure" className="block text-xs font-semibold text-slate-800 mb-1">
                      Nhóm nghiệp vụ
                    </label>
                    <select
                      id="edit-procedure"
                      value={editProcedure}
                      onChange={(e) => setEditProcedure(e.target.value as KnowledgeProcedureOrTopic)}
                      className="w-full min-h-[44px] px-2.5 py-2 rounded-lg border border-slate-300 bg-white text-sm text-slate-900"
                    >
                      {Object.entries(PROCEDURE_LABELS).map(([key, label]) => (
                        <option key={key} value={key}>
                          {label}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label htmlFor="edit-cohort" className="block text-xs font-semibold text-slate-800 mb-1">
                      Khóa áp dụng của đoạn này
                    </label>
                    <select
                      id="edit-cohort"
                      value={editCohort}
                      onChange={(e) => setEditCohort(e.target.value as KnowledgeCohortScope)}
                      className="w-full min-h-[44px] px-2.5 py-2 rounded-lg border border-slate-300 bg-white text-sm text-slate-900"
                    >
                      <option value="ALL_ACTIVE">
                        {parentDocRestrictedCohort
                          ? `Theo văn bản gốc (${COHORT_LABELS[parentDocRestrictedCohort]})`
                          : "Toàn khóa (theo văn bản)"}
                      </option>
                      <option value="K2021_K2025">Chỉ K2021–K2025</option>
                      <option value="K2026_PLUS">Chỉ K2026+</option>
                    </select>
                  </div>
                </div>

                <div>
                  <div className="flex items-center justify-between mb-1">
                    <label htmlFor="edit-excerpt" className="text-xs font-semibold text-slate-800">
                      Đoạn trích nguyên văn (tối đa 300 ký tự)
                    </label>
                    <span className="text-xs tabular-nums text-slate-600">{editExcerpt.trim().length}/300</span>
                  </div>
                  <textarea
                    id="edit-excerpt"
                    rows={4}
                    required
                    maxLength={300}
                    value={editExcerpt}
                    onChange={(e) => setEditExcerpt(e.target.value)}
                    className="w-full p-3 rounded-lg border border-slate-300 text-sm text-slate-900"
                  />
                </div>

                <div>
                  <span className="block text-xs font-semibold text-slate-800 mb-1.5">
                    Khía cạnh được phép trả lời (Facet Guard)
                  </span>
                  <div className="flex flex-wrap gap-2">
                    {ALL_FACETS.map((facet) => {
                      const active = editFacets.includes(facet);
                      return (
                        <button
                          key={facet}
                          type="button"
                          onClick={() => toggleEditFacet(facet)}
                          aria-pressed={active}
                          className={`px-3 py-2 min-h-[44px] rounded-lg text-xs font-medium transition ${
                            active
                              ? "bg-teal-800 text-white"
                              : "border border-slate-200 bg-white text-slate-700 hover:bg-slate-50"
                          }`}
                        >
                          {FACET_LABELS[facet]}
                        </button>
                      );
                    })}
                  </div>
                </div>

                <div>
                  <label htmlFor="edit-keywords" className="block text-xs font-semibold text-slate-800 mb-1">
                    Từ khóa bổ trợ tìm kiếm (không dấu, tối đa 400 ký tự)
                  </label>
                  <input
                    id="edit-keywords"
                    type="text"
                    maxLength={400}
                    value={editKeywords}
                    onChange={(e) => setEditKeywords(e.target.value)}
                    className="w-full min-h-[44px] px-3 py-2 rounded-lg border border-slate-300 text-sm text-slate-900"
                  />
                </div>

                <div className="flex items-center justify-end gap-2 pt-2 border-t border-slate-200">
                  <button
                    type="button"
                    disabled={modalSubmitting}
                    onClick={() => closeModal(true)}
                    className="px-4 py-2.5 min-h-[44px] rounded-lg border border-slate-200 bg-white text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    Hủy
                  </button>
                  <button
                    type="submit"
                    disabled={modalSubmitting}
                    className="inline-flex items-center gap-2 px-4 py-2.5 min-h-[44px] rounded-lg bg-slate-900 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
                  >
                    {modalSubmitting && <Loader2 aria-hidden="true" className="w-4 h-4 animate-spin" />}
                    <span>Lưu bản nháp</span>
                  </button>
                </div>
              </form>
            )}
          </dialog>
        )}
      </div>
    </AdminLayout>
  );
}
