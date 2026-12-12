import Link from "next/link";
import type { OperationsMetricResult } from "@/utils/operationsDashboard";

interface OperationsMetricCardProps {
  label: string;
  description: string;
  href: string;
  metric: OperationsMetricResult | null;
}

export function OperationsMetricCard({
  label,
  description,
  href,
  metric,
}: OperationsMetricCardProps) {
  const value = metric?.status === "available" ? metric.value.toLocaleString("vi-VN") : null;

  return (
    <article className="min-w-0 rounded-xl bg-white p-4 shadow-subtle sm:p-5">
      <h2 className="text-sm font-medium text-slate-600">{label}</h2>
      {value === null ? (
        <p
          aria-label={metric ? "Không tải được số liệu" : "Đang tải số liệu"}
          className="mt-3 text-2xl font-semibold leading-none text-slate-500"
        >
          {metric ? "—" : <span aria-hidden="true" className="inline-block h-7 w-12 rounded bg-slate-100" />}
        </p>
      ) : (
        <p className="mt-3 text-2xl font-semibold leading-none tabular-nums text-slate-900">{value}</p>
      )}
      <p className="mt-2 min-h-10 text-sm leading-5 text-slate-600">{value === null && metric ? "Không tải được số liệu. Thử tải lại." : description}</p>
      <Link
        href={href}
        className="mt-3 inline-flex min-h-11 items-center gap-1 rounded-md text-sm font-semibold text-slate-900 underline-offset-4 hover:underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700"
      >
        <span aria-label={`Mở trang quản lý ${label}`}>Mở trang quản lý</span> <span aria-hidden="true">→</span>
      </Link>
    </article>
  );
}
