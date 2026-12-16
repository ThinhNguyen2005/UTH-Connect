import Link from "next/link";
import type { OperationsQueue, OperationsTimestampResult } from "@/utils/operationsDashboard";
import { formatBusinessTimestamp } from "@/utils/operationsDateRange";

interface OperationsWorkQueueProps {
  queues: OperationsQueue[] | null;
  oldestPendingAt: OperationsTimestampResult | null;
  loadFailed: boolean;
}

export function OperationsWorkQueue({ queues, oldestPendingAt, loadFailed }: OperationsWorkQueueProps) {
  const actionableQueues = queues?.filter((queue) => queue.status === "error" || (queue.count !== null && queue.count > 0));
  const clearQueues = queues?.filter((queue) => queue.status === "available" && queue.count === 0);

  const actionLabel = (id: OperationsQueue["id"]) => {
    switch (id) {
      case "verification": return "Duyệt yêu cầu";
      case "incidents": return "Xử lý sự cố";
      case "housing-moderation": return "Kiểm duyệt";
      case "housing-reports": return "Xem báo cáo";
    }
  };

  return (
    <section aria-labelledby="operations-queue-heading" className="rounded-2xl border border-slate-200 bg-white p-4 shadow-subtle sm:p-5">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 id="operations-queue-heading" className="text-lg font-bold text-slate-900">Việc cần xử lý</h2>
        <span className="text-sm text-slate-600">Hiện tại</span>
      </div>
      <ul className="mt-3 divide-y divide-slate-200">
        {actionableQueues?.map((queue) => (
          <li key={queue.id} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-3 py-5">
            <div className="min-w-0">
              <h3 className="text-sm font-medium text-slate-900">{queue.label}</h3>
              {queue.status === "error" && <p role="status" className="mt-0.5 text-sm text-slate-600">Không tải được số lượng.</p>}
              {queue.id === "verification" && oldestPendingAt?.status === "available" && oldestPendingAt.value && (
                <p className="mt-1 text-sm text-slate-600">
                  Chờ lâu nhất từ {formatBusinessTimestamp(oldestPendingAt.value) ?? "thời điểm không hợp lệ"} (UTC+7).
                </p>
              )}
              {queue.id === "verification" && oldestPendingAt?.status === "error" && (
                <p className="mt-1 text-sm text-slate-600">Thời gian chờ chưa khả dụng.</p>
              )}
            </div>
            <div className="flex items-center gap-3">
              <span className={`min-w-8 rounded-full px-3 py-1 text-center font-bold tabular-nums ${queue.count === null ? "bg-slate-100" : queue.id === "incidents" || queue.id === "housing-reports" ? "bg-rose-100 text-rose-800" : "bg-amber-100 text-amber-900"}`} aria-label={queue.count === null ? "Số lượng chưa khả dụng" : `${queue.count} mục`}>
                {queue.status === "available" && queue.count !== null ? queue.count.toLocaleString("vi-VN") : "—"}
              </span>
              <Link
                href={queue.href}
                aria-label={`${actionLabel(queue.id)}: ${queue.label}`}
                className="inline-flex min-h-11 items-center rounded-md px-2 text-sm font-semibold text-slate-900 underline-offset-4 hover:underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700"
              >
                {actionLabel(queue.id)}
              </Link>
            </div>
          </li>
        )) ?? (loadFailed ? (
          <li role="status" className="border-t border-slate-200 py-3 text-sm text-slate-600">Không tải được danh sách. Hãy thử làm mới.</li>
        ) : (
          ["Xác thực MSSV", "Báo cáo sự cố", "Kiểm duyệt tin trọ", "Tin trọ bị báo cáo"].map((label) => (
            <li key={label} className="flex min-h-16 items-center justify-between border-t border-slate-200 py-3 first:border-t-0">
              <span className="text-sm font-medium text-slate-700">{label}</span>
              <span aria-label="Đang tải" className="inline-block h-5 w-8 rounded bg-slate-100" />
            </li>
          ))
        ))}
      </ul>
      {clearQueues && clearQueues.length > 0 && (
        <div className="mt-3 flex flex-wrap items-center gap-x-2 gap-y-1 border-t border-slate-200 pt-3 text-sm">
          <span className="text-slate-600">Không có mục đang chờ:</span>
          {clearQueues.map((queue, index) => (
            <span key={queue.id} className="text-slate-700">
              {index > 0 && <span aria-hidden="true"> · </span>}
              <Link href={queue.href} className="underline underline-offset-2 hover:text-slate-900 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700">
                {queue.label}
              </Link>
            </span>
          ))}
        </div>
      )}
    </section>
  );
}
