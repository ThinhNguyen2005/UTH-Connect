import Link from "next/link";
import type { OperationsQueue, OperationsTimestampResult } from "@/utils/operationsDashboard";
import { formatBusinessTimestamp } from "@/utils/operationsDateRange";

interface OperationsWorkQueueProps {
  queues: OperationsQueue[] | null;
  oldestPendingAt: OperationsTimestampResult | null;
}

export function OperationsWorkQueue({ queues, oldestPendingAt }: OperationsWorkQueueProps) {
  const notes = Array.from(new Set((queues ?? []).map((queue) => queue.note).filter(Boolean)));

  return (
    <section aria-labelledby="operations-queue-heading" className="rounded-xl bg-white p-4 shadow-subtle sm:p-5">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 id="operations-queue-heading" className="text-base font-semibold text-slate-900">Việc cần xử lý</h2>
        <span className="text-sm text-slate-600">Số lượng hiện tại</span>
      </div>
      <ul className="mt-3 divide-y divide-slate-200">
        {queues?.map((queue) => (
          <li key={queue.id} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-3 py-3">
            <div className="min-w-0">
              <h3 className="text-sm font-medium text-slate-900">{queue.label}</h3>
              <p className="mt-0.5 text-sm text-slate-600">
                {queue.status === "available" && queue.count === 0
                  ? "Không có mục đang chờ."
                  : queue.status === "available"
                    ? queue.note ?? "Mục cần xem trong danh sách."
                    : "Không tải được số lượng. Thử tải lại."}
              </p>
              {queue.id === "verification" && oldestPendingAt?.status === "available" && oldestPendingAt.value && (
                <p className="mt-1 text-sm text-slate-600">
                  Yêu cầu đang chờ lâu nhất từ {formatBusinessTimestamp(oldestPendingAt.value) ?? "thời điểm không hợp lệ"} (UTC+7).
                </p>
              )}
              {queue.id === "verification" && oldestPendingAt?.status === "error" && (
                <p className="mt-1 text-sm text-slate-600">Không tải được thời điểm yêu cầu chờ lâu nhất.</p>
              )}
            </div>
            <div className="flex items-center gap-3">
              <span className="min-w-8 text-right text-base font-semibold tabular-nums text-slate-900" aria-label={queue.count === null ? "Số lượng chưa khả dụng" : `${queue.count} mục`}>
                {queue.status === "available" && queue.count !== null ? queue.count.toLocaleString("vi-VN") : "—"}
              </span>
              <Link
                href={queue.href}
                aria-label={`Mở danh sách quản lý ${queue.label}`}
                className="inline-flex min-h-11 items-center rounded-md px-2 text-sm font-semibold text-slate-900 underline-offset-4 hover:underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700"
              >
                Mở danh sách
              </Link>
            </div>
          </li>
        )) ?? (
          ["Xác thực MSSV", "Báo cáo sự cố", "Kiểm duyệt tin trọ", "Tin trọ bị báo cáo"].map((label) => (
            <li key={label} className="flex min-h-16 items-center justify-between border-t border-slate-200 py-3 first:border-t-0">
              <span className="text-sm font-medium text-slate-700">{label}</span>
              <span aria-label="Đang tải" className="inline-block h-5 w-8 rounded bg-slate-100" />
            </li>
          ))
        )}
      </ul>
      {notes.length > 0 && <p className="mt-2 text-sm leading-5 text-slate-600">{notes[0]}</p>}
    </section>
  );
}
