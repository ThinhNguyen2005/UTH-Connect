"use client";

import Link from "next/link";
import { MoreHorizontal } from "lucide-react";
import { createPortal } from "react-dom";
import { useEffect, useRef, useState } from "react";

interface AdminRowAction {
  label: string;
  href?: string;
  onClick?: (trigger: HTMLElement) => void;
  disabled?: boolean;
  destructive?: boolean;
  tone?: "accept" | "progress" | "resolve" | "detail";
}

interface AdminRowActionsProps {
  label: string;
  primary?: AdminRowAction;
  actions: AdminRowAction[];
  busy?: boolean;
}

export function AdminRowActions({ label, primary, actions, busy = false }: AdminRowActionsProps) {
  const [open, setOpen] = useState(false);
  const [position, setPosition] = useState({ top: 0, right: 0 });
  const triggerRef = useRef<HTMLButtonElement>(null);
  const menuRef = useRef<HTMLDivElement>(null);
  const closeMenu = (restoreFocus = false) => {
    setOpen(false);
    if (restoreFocus) triggerRef.current?.focus();
  };

  useEffect(() => {
    if (!open) return;
    menuRef.current?.querySelector<HTMLElement>("a, button")?.focus();
    const onOtherMenu = (event: Event) => { if (event.target !== triggerRef.current) closeMenu(); };
    const onPointerDown = (event: MouseEvent) => {
      if (!menuRef.current?.contains(event.target as Node) && !triggerRef.current?.contains(event.target as Node)) closeMenu();
    };
    const onFocusIn = (event: FocusEvent) => {
      if (!menuRef.current?.contains(event.target as Node) && !triggerRef.current?.contains(event.target as Node)) closeMenu();
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") { event.preventDefault(); closeMenu(true); }
    };
    const onViewportChange = () => closeMenu();
    document.addEventListener("mousedown", onPointerDown);
    document.addEventListener("focusin", onFocusIn);
    document.addEventListener("keydown", onKeyDown);
    document.addEventListener("admin-row-menu-open", onOtherMenu);
    window.addEventListener("scroll", onViewportChange, true);
    window.addEventListener("resize", onViewportChange);
    return () => {
      document.removeEventListener("mousedown", onPointerDown);
      document.removeEventListener("focusin", onFocusIn);
      document.removeEventListener("keydown", onKeyDown);
      document.removeEventListener("admin-row-menu-open", onOtherMenu);
      window.removeEventListener("scroll", onViewportChange, true);
      window.removeEventListener("resize", onViewportChange);
    };
  }, [open]);

  const renderAction = (action: AdminRowAction, inMenu: boolean) => {
    const toneClass = {
      accept: "bg-violet-800 text-white hover:bg-violet-900",
      progress: "bg-cyan-800 text-white hover:bg-cyan-900",
      resolve: "bg-emerald-800 text-white hover:bg-emerald-900",
      detail: "border border-slate-400 bg-white text-slate-900 hover:bg-slate-100",
    }[action.tone ?? "detail"];
    const className = inMenu
      ? `flex min-h-11 w-full items-center rounded-lg px-3 py-2 text-left text-sm hover:bg-slate-100 focus-visible:outline focus-visible:outline-2 focus-visible:outline-uth-navy ${action.destructive ? "text-red-700" : "text-slate-800"}`
      : `inline-flex min-h-11 items-center justify-center rounded-lg px-3 text-sm font-semibold focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-uth-navy ${toneClass}`;
    const disabled = busy || action.disabled;
    if (action.href && !disabled) return <Link key={action.label} href={action.href} onClick={() => closeMenu()} className={className}>{action.label}</Link>;
    return <button key={action.label} type="button" disabled={disabled} onClick={(event) => { closeMenu(); action.onClick?.(inMenu ? triggerRef.current ?? event.currentTarget : event.currentTarget); }} className={`${className} disabled:opacity-50`}>{action.label}</button>;
  };

  return <div className="flex items-center justify-end gap-2">
    {primary && renderAction(primary, false)}
    {actions.length > 0 && <button ref={triggerRef} type="button" disabled={busy} aria-label={`Thêm thao tác cho ${label}`} aria-expanded={open} onClick={() => {
      if (open) { closeMenu(); return; }
      const rect = triggerRef.current?.getBoundingClientRect();
      if (rect) setPosition({ top: Math.max(8, Math.min(rect.bottom + 4, window.innerHeight - 48 * actions.length - 12)), right: Math.max(8, window.innerWidth - rect.right) });
      triggerRef.current?.dispatchEvent(new Event("admin-row-menu-open", { bubbles: true }));
      setOpen(true);
    }} className="flex min-h-11 min-w-11 items-center justify-center rounded-lg border border-slate-300 bg-white text-slate-700 hover:bg-slate-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-uth-navy disabled:opacity-50"><MoreHorizontal size={18} aria-hidden="true" /></button>}
    {open && typeof document !== "undefined" && createPortal(<div ref={menuRef} style={{ position: "fixed", ...position }} className="z-50 min-w-44 rounded-lg border border-slate-200 bg-white p-1 shadow-lg" aria-label={`Thao tác cho ${label}`}>{actions.map((action) => renderAction(action, true))}</div>, document.body)}
  </div>;
}
