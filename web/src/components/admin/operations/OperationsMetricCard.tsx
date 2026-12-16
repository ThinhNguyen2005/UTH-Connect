import Link from "next/link";
import type { OperationsMetricResult } from "@/utils/operationsDashboard";
import { OperationsMetricInfo } from "./OperationsMetricInfo";

interface OperationsMetricCardProps {
  icon?: React.ReactNode;
  label: string;
  description: string;
  href: string;
  actionLabel: string;
  metric: OperationsMetricResult | null;
}

export function OperationsMetricCard({
  icon,
  label,
  description,
  href,
  actionLabel,
  metric,
}: OperationsMetricCardProps) {
  const value = metric?.status === "available" ? metric.value.toLocaleString("vi-VN") : null;

  return (
    <article className="min-w-0 rounded-2xl border border-slate-200 bg-white p-3 shadow-subtle sm:p-5">
      <div className="flex flex-wrap min-h-11 items-center justify-between gap-1 lg:min-h-8">
        {icon}
        <h3 className="min-w-0 flex-1 text-sm font-medium leading-5 text-slate-700">{label}</h3>
        <OperationsMetricInfo label={label} iconOnly>
          {description}
        </OperationsMetricInfo>
      </div>
      {value === null ? (
        <p
          aria-label={metric ? "Không tải được số liệu" : "Đang tải số liệu"}
          className="mt-1 text-4xl font-semibold leading-9 tabular-nums text-slate-500"
        >
          {metric ? "—" : <span aria-hidden="true" className="inline-block h-8 w-12 rounded bg-slate-100" />}
        </p>
      ) : (
        <p className="mt-1 text-4xl font-semibold leading-9 tabular-nums text-slate-900">{value}</p>
      )}
      {value === null && metric && <p role="status" className="text-sm text-slate-600">Không tải được số liệu.</p>}
      <Link
        href={href}
        className="mt-1 inline-flex min-h-11 max-w-full items-center gap-1 rounded-md text-sm font-semibold text-teal-800 underline-offset-4 hover:underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 lg:min-h-8 xl:mt-0"
      >
        {actionLabel} ↗
      </Link>
    </article>
  );
}
