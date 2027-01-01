import type { AdminRide, RideParticipant } from "@/types/rideShare";
import {
  canModerateRide, formatRideTripSummary, formatVietnamTimestamp,
  rideParticipants, roleLabel, rideStatusOptions,
} from "@/utils/rideShareAdmin";
import type { RideTab } from "./RideTabs";

type Props = {
  kind: Extract<RideTab, "posts" | "matches">;
  rows: AdminRide[];
  onSelect: (ride: AdminRide) => void;
};

function Person({ person }: { person: RideParticipant | null }) {
  if (!person) return <>—</>;
  return (
    <div className="min-w-0 break-words">
      <div className="font-medium text-slate-900">{person.display_name || "Chưa có tên"}</div>
      {person.student_id && <div className="text-xs text-slate-600">{person.student_id}</div>}
      <div className="break-all text-xs text-slate-500">{person.email}</div>
    </div>
  );
}

function badge(status: string) {
  if (status === "OPEN" || status === "CONFIRMED") return "bg-teal-50 text-teal-800";
  if (status === "PENDING") return "bg-amber-50 text-amber-800";
  if (status === "MATCHED" || status === "COMPLETED") return "bg-blue-50 text-blue-800";
  return "bg-slate-100 text-slate-600";
}

export function RideTable({ kind, rows, onSelect }: Props) {
  const posts = kind === "posts";
  const labels: Record<string, string> = rideStatusOptions(kind);
  const headings = ["Hành trình", ...(posts ? ["Người đăng"] : ["Tài xế", "Người đi nhờ"]), "Số chỗ", "Trạng thái", "Thao tác"];
  return (
    <div className="md:overflow-x-auto md:rounded-xl md:border md:border-slate-200 md:bg-white">
      <table className="block w-full border-collapse text-left text-sm md:table md:min-w-[850px]">
        <caption className="sr-only">{posts ? "Danh sách chuyến xe" : "Danh sách lượt ghép"}</caption>
        <thead className="hidden md:table-header-group">
          <tr>{headings.map((title) => <th key={title} scope="col" className="whitespace-nowrap px-4 py-3">{title}</th>)}</tr>
        </thead>
        <tbody className="block space-y-3 md:table-row-group md:space-y-0">
          {rows.map((row) => {
            const [driver, passenger] = rideParticipants(row);
            const cells = [
              <div key="route">
                <div className="font-medium text-slate-900">{formatRideTripSummary(row).replace(" -> ", " → ")}</div>
                <div className="mt-1 text-xs tabular-nums text-slate-600">{formatVietnamTimestamp(row.departure_at)}</div>
              </div>,
              ...(posts ? [
                <div key="author"><Person person={row.author} /><span className="text-xs text-slate-600">{roleLabel(row.role)}</span></div>,
              ] : [<Person key="driver" person={driver} />, <Person key="passenger" person={passenger} />]),
              <span key="seats" className="whitespace-nowrap tabular-nums">
                {posts ? `${row.seats_filled}/${row.seats_total} đã ghép` : row.seats_requested}
              </span>,
              <span key="status" className={`whitespace-nowrap rounded px-2 py-1 text-xs font-medium ${badge(row.status)}`}>
                {labels[row.status] ?? row.status}
              </span>,
              canModerateRide(kind, row.status) ? (
                <button key="action" type="button" onClick={() => onSelect(row)}
                  className="min-h-10 whitespace-nowrap rounded-lg border border-red-200 px-3 py-2 text-sm font-medium text-red-700 hover:bg-red-50">
                  {posts ? "Đóng chuyến" : "Hủy ghép"}
                </button>
              ) : "—",
            ];
            return (
              <tr key={row.id} className="block rounded-xl border border-slate-200 bg-white p-4 md:table-row md:border-0 md:border-t md:hover:bg-slate-50">
                {cells.map((cell, index) => (
                  <td key={headings[index]} className="flex items-start justify-between gap-3 py-2 text-right md:table-cell md:max-w-60 md:px-4 md:py-3 md:text-left">
                    <span className="shrink-0 text-xs text-slate-500 md:hidden">{headings[index]}</span>
                    {cell}
                  </td>
                ))}
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
