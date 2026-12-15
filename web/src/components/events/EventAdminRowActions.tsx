"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import {
  AlertTriangle,
  Ban,
  Download,
  MoreHorizontal,
  Pencil,
  QrCode,
  Users,
  X,
  type LucideIcon,
} from "lucide-react";
import {
  getEventRowActionPlan,
  type AdminEventStatus,
  type EventUtilityActionId,
} from "@/utils/eventAdmin";
import {
  focusInitialModalElement,
  restoreFocus,
  trapModalFocusKeyDown,
} from "@/utils/modalFocus";

interface EventActionTarget {
  id: string;
  title: string;
  status: string;
}

interface EventAdminRowActionsProps {
  event: EventActionTarget;
  busy: boolean;
  onStatusChange: (eventId: string, status: AdminEventStatus) => void;
  onRequestCancel: () => void;
  onOpenRoster: () => void;
  onOpenEdit: () => void;
  onOpenQr: () => void;
  onExportCsv: () => void;
}

const PRIMARY_TONE_CLASS: Record<string, string> = {
  primary: "bg-uth-navy hover:bg-uth-navy-dark text-white",
  neutral: "bg-slate-900 hover:bg-slate-800 text-white",
};

const UTILITY_META: Record<
  EventUtilityActionId,
  {
    inlineLabel: string;
    menuLabel: string;
    Icon: LucideIcon;
  }
> = {
  qr: {
    inlineLabel: "QR",
    menuLabel: "Mã QR điểm danh",
    Icon: QrCode,
  },
  roster: {
    inlineLabel: "Danh sách",
    menuLabel: "Danh sách đăng ký",
    Icon: Users,
  },
  edit: {
    inlineLabel: "Sửa",
    menuLabel: "Sửa sự kiện",
    Icon: Pencil,
  },
  csv: {
    inlineLabel: "CSV",
    menuLabel: "Xuất CSV điểm danh",
    Icon: Download,
  },
};

interface MenuPosition {
  top?: number;
  bottom?: number;
  right: number;
}

export const EventAdminRowActions: React.FC<EventAdminRowActionsProps> = ({
  event,
  busy,
  onStatusChange,
  onRequestCancel,
  onOpenRoster,
  onOpenEdit,
  onOpenQr,
  onExportCsv,
}) => {
  const plan = getEventRowActionPlan(event.status);
  const hasMenu = plan.menuUtilities.length > 0 || plan.cancelAction !== null;

  const [menuOpen, setMenuOpen] = useState(false);
  const [menuPosition, setMenuPosition] = useState<MenuPosition | null>(null);
  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const menuRef = useRef<HTMLDivElement | null>(null);

  const closeMenu = useCallback((shouldRestoreFocus = false) => {
    setMenuOpen(false);
    setMenuPosition(null);
    if (shouldRestoreFocus) {
      restoreFocus(triggerRef.current);
    }
  }, []);

  const toggleMenu = () => {
    if (menuOpen) {
      closeMenu(false);
      return;
    }
    const trigger = triggerRef.current;
    if (trigger && typeof window !== "undefined") {
      const rect = trigger.getBoundingClientRect();
      const estimatedMenuHeight =
        plan.menuUtilities.length * 36 + (plan.cancelAction ? 48 : 0) + 16;
      const spaceBelow = window.innerHeight - rect.bottom;
      const openUpward =
        spaceBelow < estimatedMenuHeight && rect.top > estimatedMenuHeight;
      const right = Math.max(12, window.innerWidth - rect.right);

      setMenuPosition(
        openUpward
          ? { bottom: window.innerHeight - rect.top + 6, right }
          : { top: rect.bottom + 6, right }
      );
    }
    setMenuOpen(true);
  };

  useEffect(() => {
    if (!menuOpen) return;

    const handlePointerDown = (e: MouseEvent) => {
      const target = e.target as Node | null;
      if (
        menuRef.current?.contains(target) ||
        triggerRef.current?.contains(target)
      ) {
        return;
      }
      closeMenu(false);
    };

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        e.preventDefault();
        closeMenu(true);
      }
    };

    const handleViewportChange = () => closeMenu(false);

    document.addEventListener("mousedown", handlePointerDown);
    document.addEventListener("keydown", handleKeyDown);
    window.addEventListener("scroll", handleViewportChange, true);
    window.addEventListener("resize", handleViewportChange);

    return () => {
      document.removeEventListener("mousedown", handlePointerDown);
      document.removeEventListener("keydown", handleKeyDown);
      window.removeEventListener("scroll", handleViewportChange, true);
      window.removeEventListener("resize", handleViewportChange);
    };
  }, [menuOpen, closeMenu]);

  const runUtility = (utilityId: EventUtilityActionId) => {
    closeMenu(false);
    switch (utilityId) {
      case "qr":
        onOpenQr();
        break;
      case "roster":
        onOpenRoster();
        break;
      case "edit":
        onOpenEdit();
        break;
      case "csv":
        onExportCsv();
        break;
    }
  };

  const menuNode =
    menuOpen && menuPosition && typeof document !== "undefined"
      ? createPortal(
          <div
            ref={menuRef}
            role="menu"
            aria-label={`Thao tác sự kiện ${event.title}`}
            style={{
              position: "fixed",
              top: menuPosition.top,
              bottom: menuPosition.bottom,
              right: menuPosition.right,
            }}
            className="z-50 w-52 rounded-xl bg-white p-1.5 shadow-ambient ring-1 ring-slate-200/80"
          >
            {plan.menuUtilities.map((utilityId) => {
              const { menuLabel, Icon } = UTILITY_META[utilityId];
              return (
                <button
                  key={utilityId}
                  type="button"
                  role="menuitem"
                  disabled={busy}
                  onClick={() => runUtility(utilityId)}
                  className="flex w-full items-center gap-2 rounded-lg px-2.5 py-2 text-left text-xs font-medium text-slate-700 hover:bg-[#F1F5F9] hover:text-slate-900 transition disabled:opacity-50"
                >
                  <Icon
                    className="w-3.5 h-3.5 stroke-[1.75] text-slate-500 shrink-0"
                    aria-hidden={true}
                  />
                  <span>{menuLabel}</span>
                </button>
              );
            })}

            {plan.cancelAction && (
              <>
                {plan.menuUtilities.length > 0 && (
                  <div
                    role="separator"
                    className="my-1 h-px bg-slate-100"
                  />
                )}
                <button
                  type="button"
                  role="menuitem"
                  disabled={busy}
                  onClick={() => {
                    closeMenu(false);
                    onRequestCancel();
                  }}
                  className="flex w-full items-center gap-2 rounded-lg px-2.5 py-2 text-left text-xs font-semibold text-red-700 hover:bg-red-50 transition disabled:opacity-50"
                >
                  <Ban
                    className="w-3.5 h-3.5 stroke-[1.75] text-red-600 shrink-0"
                    aria-hidden={true}
                  />
                  <span>Hủy sự kiện</span>
                </button>
              </>
            )}
          </div>,
          document.body
        )
      : null;

  return (
    <div className="inline-flex items-center justify-end gap-1.5">
      {plan.primaryAction && (
        <button
          type="button"
          onClick={() => onStatusChange(event.id, plan.primaryAction!.status)}
          disabled={busy}
          className={`inline-flex items-center justify-center whitespace-nowrap px-3 py-1.5 rounded-lg text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50 ${
            PRIMARY_TONE_CLASS[plan.primaryAction.tone] ??
            PRIMARY_TONE_CLASS.neutral
          }`}
        >
          {plan.primaryAction.label}
        </button>
      )}

      {plan.inlineUtilities.map((utilityId) => {
        const { inlineLabel, Icon } = UTILITY_META[utilityId];
        return (
          <button
            key={utilityId}
            type="button"
            onClick={() => runUtility(utilityId)}
            disabled={busy}
            className="inline-flex items-center justify-center gap-1 whitespace-nowrap px-2.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
          >
            <Icon className="w-3.5 h-3.5 stroke-[1.75]" aria-hidden={true} />
            <span>{inlineLabel}</span>
          </button>
        );
      })}

      {hasMenu && (
        <button
          ref={triggerRef}
          type="button"
          onClick={toggleMenu}
          disabled={busy}
          aria-haspopup="menu"
          aria-expanded={menuOpen}
          aria-label={`Thêm thao tác cho ${event.title}`}
          title="Thêm thao tác"
          className={`inline-flex items-center justify-center p-1.5 rounded-lg transition active:scale-[0.98] disabled:opacity-50 ${
            menuOpen
              ? "bg-slate-900 text-white"
              : "bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700"
          }`}
        >
          <MoreHorizontal className="w-4 h-4 stroke-[1.75]" aria-hidden="true" />
        </button>
      )}

      {menuNode}
    </div>
  );
};

interface EventCancelConfirmModalProps {
  event: { id: string; title: string };
  busy: boolean;
  onConfirm: () => void;
  onClose: () => void;
}

export const EventCancelConfirmModal: React.FC<EventCancelConfirmModalProps> = ({
  event,
  busy,
  onConfirm,
  onClose,
}) => {
  const dialogRef = useRef<HTMLDivElement | null>(null);
  const keepButtonRef = useRef<HTMLButtonElement | null>(null);
  const triggerRef = useRef<HTMLElement | null>(null);

  useEffect(() => {
    triggerRef.current = document.activeElement as HTMLElement | null;
    focusInitialModalElement(dialogRef.current, keepButtonRef.current);
    return () => restoreFocus(triggerRef.current);
  }, []);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 backdrop-blur-sm p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="cancel-event-title"
      aria-describedby="cancel-event-desc"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget && !busy) onClose();
      }}
    >
      <div
        ref={dialogRef}
        tabIndex={-1}
        onKeyDown={(e) => {
          if (busy && e.key === "Escape") return;
          trapModalFocusKeyDown(
            e,
            dialogRef.current,
            document.activeElement,
            onClose
          );
        }}
        className="w-full max-w-md bg-white rounded-2xl shadow-ambient p-5 sm:p-6 outline-none"
      >
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-start gap-3 min-w-0">
            <div className="w-9 h-9 rounded-xl bg-red-50 text-red-600 flex items-center justify-center shrink-0">
              <AlertTriangle className="w-4 h-4 stroke-[1.75]" aria-hidden="true" />
            </div>
            <div className="min-w-0">
              <h2
                id="cancel-event-title"
                className="text-sm font-bold text-slate-900 tracking-tight"
              >
                Xác nhận hủy sự kiện
              </h2>
              <p
                id="cancel-event-desc"
                className="text-xs text-slate-600 mt-1 leading-relaxed"
              >
                Bạn sắp hủy sự kiện{" "}
                <span className="font-semibold text-slate-900 break-words">
                  &ldquo;{event.title}&rdquo;
                </span>
                . Sau khi hủy, sự kiện sẽ đóng đăng ký, không thể mở QR điểm danh
                hoặc chỉnh sửa lại.
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            disabled={busy}
            aria-label="Đóng hộp thoại"
            className="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-[#F1F5F9] transition disabled:opacity-50"
          >
            <X className="w-4 h-4 stroke-[1.75]" aria-hidden="true" />
          </button>
        </div>

        <div className="mt-5 flex items-center justify-end gap-2">
          <button
            ref={keepButtonRef}
            type="button"
            onClick={onClose}
            disabled={busy}
            className="px-3.5 py-2 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-xs font-semibold text-slate-700 transition active:scale-[0.98] disabled:opacity-50"
          >
            Giữ lại
          </button>
          <button
            type="button"
            onClick={onConfirm}
            disabled={busy}
            className="px-3.5 py-2 rounded-lg bg-red-600 hover:bg-red-700 text-xs font-semibold text-white transition active:scale-[0.98] disabled:opacity-50"
          >
            {busy ? "Đang hủy..." : "Xác nhận hủy"}
          </button>
        </div>
      </div>
    </div>
  );
};
