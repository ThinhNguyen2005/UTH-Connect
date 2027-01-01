import type { KeyboardEvent } from "react";

const tabs = [
  ["posts", "Chuyến xe"],
  ["matches", "Lượt ghép"],
  ["live", "Đang đi"],
  ["history", "Lịch sử"],
  ["cases", "Sự cố chuyến đi"],
  ["reports", "Báo cáo vi phạm"],
] as const;

export type RideTab = typeof tabs[number][0];

export function RideTabs({ active, onChange }: { active: RideTab; onChange: (tab: RideTab) => void }) {
  function navigate(event: KeyboardEvent<HTMLButtonElement>, index: number) {
    let next: number;
    switch (event.key) {
      case "ArrowLeft": next = (index + tabs.length - 1) % tabs.length; break;
      case "ArrowRight": next = (index + 1) % tabs.length; break;
      case "Home": next = 0; break;
      case "End": next = tabs.length - 1; break;
      default: return;
    }
    event.preventDefault();
    const id = tabs[next][0];
    onChange(id);
    document.getElementById("tab-" + id)?.focus();
  }

  return (
    <div role="tablist" aria-label="Quản lý ghép xe" className="inline-flex flex-wrap max-w-full gap-1 rounded-xl bg-slate-100 p-1">
      {tabs.map(([id, label], index) => (
        <button key={id} type="button" id={"tab-" + id} role="tab" aria-controls={"panel-" + id}
          aria-selected={active === id} tabIndex={active === id ? 0 : -1}
          onClick={() => onChange(id)} onKeyDown={(event) => navigate(event, index)}
          className={`rounded-lg px-2 py-2.5 text-sm font-semibold transition focus-visible:ring-2 focus-visible:ring-slate-700 sm:px-4 ${
            active === id ? "bg-white text-slate-900 shadow-sm" : "text-slate-600 hover:bg-slate-200"
          }`}>
          {label}
        </button>
      ))}
    </div>
  );
}
