import type { OperationsMetricResult, OperationsTimestampResult } from "@/utils/operationsDashboard";

interface OperationsAccountAnalyticsProps {
  totalAccounts: OperationsMetricResult | null;
  roleDistribution: {
    student: OperationsMetricResult;
    organizer: OperationsMetricResult;
    lecturer: OperationsMetricResult;
    admin: OperationsMetricResult;
  } | null;
  accountVerification: {
    eligibleStudents: OperationsMetricResult;
    verifiedStudents: OperationsMetricResult;
    oldestPendingAt: OperationsTimestampResult;
  } | null;
}

const ROLE_ROWS = [
  ["Sinh viên", "student"],
  ["Ban tổ chức", "organizer"],
  ["Giảng viên", "lecturer"],
  ["Quản trị viên", "admin"],
] as const;

function renderCount(result: OperationsMetricResult | null): string {
  return result?.status === "available" ? result.value.toLocaleString("vi-VN") : "—";
}

export function OperationsAccountAnalytics({
  totalAccounts,
  roleDistribution,
  accountVerification,
}: OperationsAccountAnalyticsProps) {
  const eligible = accountVerification?.eligibleStudents.status === "available"
    ? accountVerification.eligibleStudents.value
    : null;
  const verified = accountVerification?.verifiedStudents.status === "available"
    ? accountVerification.verifiedStudents.value
    : null;
  const roleTotal = totalAccounts?.status === "available" ? totalAccounts.value : null;
  const colors = ["#0f766e", "#6366f1", "#e59b19", "#be185d"];
  let cumulative = 0;
  const arcs = ROLE_ROWS.map(([, key], i) => {
    const result = roleDistribution?.[key];
    if (!roleTotal || result?.status !== "available") return null;
    const start = cumulative;
    cumulative += result.value;
    return `${colors[i]} ${start / roleTotal * 100}% ${cumulative / roleTotal * 100}%`;
  });
  const complete = arcs.every(Boolean) && cumulative === roleTotal;
  const verificationAvailable = eligible !== null && verified !== null && verified <= eligible;
  const verificationRate = verificationAvailable && eligible > 0
    ? Math.min(100, Math.round((verified / eligible) * 100))
    : null;

  return (
    <section aria-labelledby="operations-account-analytics-heading" className="rounded-2xl border border-slate-200 bg-white p-4 shadow-subtle sm:p-5">
      <div>
        <h2 id="operations-account-analytics-heading" className="text-lg font-bold text-slate-900">Tài khoản và xác thực</h2>
      </div>

      <section aria-labelledby="operations-role-heading" className="mt-5">
        <div className="flex items-baseline justify-between gap-3">
          <h3 id="operations-role-heading" className="text-sm font-semibold text-slate-900">Cơ cấu tài khoản</h3>
          <span className="text-sm tabular-nums text-slate-600">Tổng {renderCount(totalAccounts)}</span>
        </div>
        <div className="mt-5 flex flex-wrap items-center justify-around gap-6">
          {complete && (
            <div aria-hidden="true" className="grid h-36 w-36 place-items-center rounded-full" style={{ background: `conic-gradient(${arcs.join(",")})` }}>
              <span className="grid h-24 w-24 place-items-center rounded-full bg-white text-2xl font-bold">{renderCount(totalAccounts)}</span>
            </div>
          )}
          <ul className="min-w-[10rem] flex-1 space-y-3">
            {ROLE_ROWS.map(([label, key], i) => (
              <li key={key} className="flex items-center gap-2 text-sm">
                <span className="h-3 w-3 rounded-full" style={{ background: colors[i] }} />
                {label}
                <strong className="ml-auto tabular-nums">{renderCount(roleDistribution?.[key] ?? null)}</strong>
              </li>
            ))}
          </ul>
        </div>
      </section>

      <section aria-labelledby="operations-verification-heading" className="mt-6 border-t border-slate-200 pt-4">
        <div className="flex flex-wrap items-baseline justify-between gap-3">
          <h3 id="operations-verification-heading" className="text-sm font-semibold text-slate-900">Xác thực mã số sinh viên</h3>
        </div>
        {verificationRate !== null && eligible !== null && verified !== null ? (
          <div className="mt-3 flex items-center gap-5">
            <div className="grid h-20 w-20 shrink-0 place-items-center rounded-full"
              style={{ background: `conic-gradient(#0f766e ${verificationRate}%, #e2e8f0 0)` }}>
              <strong className="grid h-16 w-16 place-items-center rounded-full bg-white text-teal-800">{verificationRate}%</strong>
            </div>
            <p className="text-sm text-slate-700">{verified.toLocaleString("vi-VN")} đã xác thực / {eligible.toLocaleString("vi-VN")} hồ sơ sinh viên</p>
          </div>
        ) : verificationAvailable ? (
          <p className="mt-2 text-sm text-slate-600">Chưa có hồ sơ sinh viên trong tổng hiện tại.</p>
        ) : (
          <p className="mt-2 text-sm text-slate-600">Không tải được số liệu xác thực.</p>
        )}

      </section>
    </section>
  );
}
