import type { ReactNode } from "react";
import { Info } from "lucide-react";

export function OperationsMetricInfo({
  label,
  iconOnly = false,
  children,
}: {
  label: string;
  iconOnly?: boolean;
  children: ReactNode;
}) {
  return (
    <details>
      <summary aria-label={`Chi tiết số liệu: ${label}`} className={`inline-flex min-h-11 cursor-pointer list-none items-center justify-center rounded-md text-sm font-medium text-slate-700 hover:bg-slate-50 hover:text-slate-900 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-700 lg:min-h-8 ${iconOnly ? "w-11 lg:w-8" : "px-2 underline underline-offset-4"} [&::-webkit-details-marker]:hidden`}>
        {iconOnly ? <Info aria-hidden="true" className="h-4 w-4" /> : "Chi tiết"}
      </summary>
      <div className="mt-2 rounded-md bg-slate-50 p-3 text-sm leading-5 text-slate-700">
        {children}
      </div>
    </details>
  );
}
