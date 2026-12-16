"use client";

import React from "react";

interface AdminPaginationProps {
  ariaLabel: string;
  page: number;
  pageSize: number;
  totalCount: number;
  disabled?: boolean;
  onPageChange: (nextPage: number) => void;
}

export const AdminPagination: React.FC<AdminPaginationProps> = ({
  ariaLabel,
  page,
  pageSize,
  totalCount,
  disabled = false,
  onPageChange,
}) => {
  if (pageSize <= 0 || (totalCount <= pageSize && page <= 0)) return null;
  const totalPages = Math.max(1, Math.ceil(totalCount / pageSize));
  const hasPrev = page > 0;
  const hasNext = (page + 1) * pageSize < totalCount;

  return (
    <nav
      aria-label={ariaLabel}
      className="flex items-center justify-end gap-3 mb-4 text-sm"
    >
      <button
        type="button"
        disabled={!hasPrev || disabled}
        onClick={() => onPageChange(page - 1)}
        className="rounded-lg bg-white hover:bg-slate-100 px-3 py-2 transition disabled:opacity-50"
      >
        Trước
      </button>
      <span className="tabular-nums text-slate-600">
        Trang {page + 1} / {totalPages}
      </span>
      <button
        type="button"
        disabled={!hasNext || disabled}
        onClick={() => onPageChange(page + 1)}
        className="rounded-lg bg-white hover:bg-slate-100 px-3 py-2 transition disabled:opacity-50"
      >
        Tiếp
      </button>
    </nav>
  );
};
