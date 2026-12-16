import type { OperationsCapacityEvent, OperationsCapacityResult } from "@/utils/operationsDashboard";
import { formatBusinessTimestamp } from "@/utils/operationsDateRange";
import { getEventCapacityState, rankEventCapacities } from "@/utils/operationsEventCapacity";
import { OperationsMetricInfo } from "./OperationsMetricInfo";

interface OperationsEventCapacityListProps {
  result: OperationsCapacityResult | null;
}

function formatCount(value: number): string {
  return value.toLocaleString("vi-VN");
}

function CapacityEventRow({ event, rank }: { event: OperationsCapacityEvent; rank: number }) {
  const state = getEventCapacityState(event);
  const startAt = formatBusinessTimestamp(event.startAt);
  const title = event.title.trim() || "Sự kiện chưa có tên";

  return (
    <li className="border-t border-slate-200 py-3 first:border-t-0">
      <div className="flex min-w-0 flex-col items-start gap-y-1 sm:flex-row sm:justify-between sm:gap-x-4">
        <div className="flex min-w-0 flex-1 items-start gap-2">
          <span aria-label={`Hạng ${rank}`} className="shrink-0 text-sm font-semibold tabular-nums text-slate-600">{rank}.</span>
          <h3 className="min-w-0 flex-1 break-words text-sm font-semibold text-slate-900">{title}</h3>
        </div>
        <p className="min-w-0 max-w-full break-words text-sm tabular-nums text-slate-600 sm:text-right">
          {startAt ? `Bắt đầu ${startAt} (UTC+7)` : "Thời gian bắt đầu chưa xác định"}
        </p>
      </div>

      {state.kind === "finite" ? (
        <div className="mt-3">
          <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 text-sm">
            <p className="text-slate-700">
              {formatCount(state.registered)} / {formatCount(state.capacity)} chỗ đã đăng ký
            </p>
            <p className={state.remainingPlaces < 0 ? "font-semibold text-amber-800" : "text-slate-700"}>
              {state.remainingPlaces < 0
                ? `Vượt công suất ${formatCount(Math.abs(state.remainingPlaces))} chỗ`
                : state.remainingPlaces === 0
                  ? "Đã đủ chỗ"
                  : `Còn ${formatCount(state.remainingPlaces)} chỗ`}
            </p>
          </div>
          <div
            aria-hidden="true"
            className="mt-2 h-2 overflow-hidden rounded-sm bg-slate-100"
          >
            <div
              className={`h-full ${state.remainingPlaces < 0 ? "bg-amber-700" : "bg-slate-700"}`}
              style={{ width: `${Math.min(100, state.occupancyPercent)}%` }}
            />
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Mức đăng ký: {state.occupancyPercent.toLocaleString("vi-VN", { maximumFractionDigits: 1 })}%
            {state.remainingPlaces < 0 && " · Thanh hiển thị dừng ở 100%; số chỗ vượt mức được ghi rõ phía trên."}
          </p>
        </div>
      ) : state.kind === "unlimited" ? (
        <p className="mt-2 text-sm text-slate-700">
          {state.registered === null
            ? "Sức chứa không giới hạn · Số đăng ký chưa khả dụng."
            : `${formatCount(state.registered)} đã đăng ký · Không giới hạn chỗ`}
        </p>
      ) : (
        <p className="mt-2 text-sm text-slate-600">
          {state.registered === null
            ? "Số đăng ký hoặc sức chứa chưa khả dụng."
            : `${formatCount(state.registered)} đã đăng ký · Sức chứa chưa xác định.`}
        </p>
      )}
    </li>
  );
}

export function OperationsEventCapacityList({ result }: OperationsEventCapacityListProps) {
  const events = result?.status === "available" ? rankEventCapacities(result.events) : [];

  const ranked = events.filter(e => e.registered !== null)
    .sort((a, b) => (b.registered ?? 0) - (a.registered ?? 0));
  const peak = Math.max(1, ranked[0]?.registered ?? 0);
  return (
    <section aria-labelledby="operations-capacity-heading" className="rounded-xl border border-slate-200 bg-white p-4 shadow-subtle sm:p-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="operations-capacity-heading" className="text-lg font-bold text-slate-900">Sức chứa sự kiện</h2>
        <OperationsMetricInfo label="sức chứa sự kiện">
          Hiển thị tối đa 8 sự kiện đã xuất bản sắp diễn ra gần nhất. Sự kiện không giới hạn chỗ hoặc chưa xác định sức chứa được xếp sau sự kiện có sức chứa cụ thể.
        </OperationsMetricInfo>
      </div>

      {result === null ? (
        <p role="status" className="mt-4 text-sm text-slate-600">Đang tải sức chứa sự kiện…</p>
      ) : result.status === "error" ? (
        <p role="status" className="mt-4 text-sm text-slate-600">Không tải được sức chứa sự kiện. Hãy thử làm mới.</p>
      ) : events.length === 0 ? (
        <p className="mt-4 text-sm text-slate-600">Chưa có sự kiện đã xuất bản sắp diễn ra.</p>
      ) : (
        <>
        {ranked.length > 0 && (
          <div className="my-4 border-y border-slate-200 py-4">
            <h3 className="mb-3 text-sm font-semibold text-slate-900">Lượt đăng ký · sự kiện sắp diễn ra</h3>
            {ranked.map((event, index) => (
              <div key={index} className="my-2.5 grid items-center gap-2 text-sm sm:grid-cols-[minmax(0,2fr)_3fr]">
                <span className="break-words text-slate-800">{index + 1}. {event.title || "Sự kiện chưa có tên"}</span>
                <div className="flex items-center gap-3">
                  <div className="flex-1 overflow-hidden rounded-sm bg-slate-100">
                    <div className="h-2.5 bg-teal-700" style={{ width: (event.registered ?? 0) / peak * 100 + "%" }} />
                  </div>
                  <strong className="min-w-8 text-right tabular-nums text-slate-900">{formatCount(event.registered ?? 0)}</strong>
                </div>
              </div>
            ))}
          </div>
        )}
        <details>
        <summary className="cursor-pointer py-3 font-semibold text-teal-800">Xem chi tiết theo tỷ lệ lấp đầy</summary>
        <ol className="mt-2">
          {events.map((event, index) => (
            <CapacityEventRow key={`${event.startAt}:${event.title}:${index}`} event={event} rank={index + 1} />
          ))}
        </ol>
        </details>
        </>
      )}
    </section>
  );
}
