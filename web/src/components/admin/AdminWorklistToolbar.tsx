import type { ReactNode } from "react";

interface AdminWorklistToolbarProps {
  searchLabel: string;
  searchValue: string;
  onSearchChange: (value: string) => void;
  searchPlaceholder?: string;
  filters?: ReactNode;
}

export function AdminWorklistToolbar({ searchLabel, searchValue, onSearchChange, searchPlaceholder, filters }: AdminWorklistToolbarProps) {
  return (
    <div className="mb-5 flex flex-wrap items-end gap-3">
      <label className="min-w-52 flex-1 text-sm font-medium text-slate-700">
        <span className="mb-1 block">{searchLabel}</span>
        <input type="search" value={searchValue} onChange={(event) => onSearchChange(event.target.value)} placeholder={searchPlaceholder} className="min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-900 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-uth-navy" />
      </label>
      {filters && <div className="flex flex-wrap items-end gap-3">{filters}</div>}
    </div>
  );
}
