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
  const verificationAvailable = eligible !== null && verified !== null;
  const verificationRate = verificationAvailable && eligible > 0
    ? Math.min(100, Math.round((verified / eligible) * 100))
    : null;

  return (
    <section aria-labelledby="operations-account-analytics-heading" className="rounded-xl bg-white p-4 shadow-subtle sm:p-5">
      <div>
        <h2 id="operations-account-analytics-heading" className="text-base font-semibold text-slate-900">Tài khoản và xác thực</h2>
        <p className="mt-1 text-sm text-slate-600">Phân bố vai trò và trạng thái MSSV hiện tại.</p>
      </div>

      <section aria-labelledby="operations-role-heading" className="mt-5">
        <div className="flex items-baseline justify-between gap-3">
          <h3 id="operations-role-heading" className="text-sm font-semibold text-slate-900">Cơ cấu tài khoản</h3>
          <span className="text-sm tabular-nums text-slate-600">Tổng {renderCount(totalAccounts)}</span>
        </div>
        <ul className="mt-3 space-y-3">
          {ROLE_ROWS.map(([label, key]) => {
            const result = roleDistribution?.[key] ?? null;
            const count = result?.status === "available" ? result.value : null;
            const width = count !== null && roleTotal !== null && roleTotal > 0
              ? `${Math.min(100, (count / roleTotal) * 100)}%`
              : "0%";
            return (
              <li key={key}>
                <div className="mb-1 flex items-center justify-between gap-3 text-sm">
                  <span className="text-slate-700">{label}</span>
                  <span className="font-medium tabular-nums text-slate-900">
                    {renderCount(result)}
                    {count !== null && roleTotal !== null && <span className="font-normal text-slate-600"> / {roleTotal.toLocaleString("vi-VN")}</span>}
                  </span>
                </div>
                <div aria-hidden="true" className="h-2 overflow-hidden rounded-sm bg-slate-100">
                  <div className="h-full bg-slate-700" style={{ width }} />
                </div>
              </li>
            );
          })}
        </ul>
      </section>

      <section aria-labelledby="operations-verification-heading" className="mt-6 border-t border-slate-200 pt-4">
        <div className="flex flex-wrap items-baseline justify-between gap-3">
          <h3 id="operations-verification-heading" className="text-sm font-semibold text-slate-900">Xác thực mã số sinh viên</h3>
          {verificationRate !== null && <span className="text-sm font-semibold tabular-nums text-slate-900">{verificationRate}%</span>}
        </div>
        {verificationAvailable && eligible > 0 ? (
          <>
            <div className="mt-3 h-2 overflow-hidden rounded-sm bg-slate-100" role="img" aria-label={`${verified.toLocaleString("vi-VN")} trên ${eligible.toLocaleString("vi-VN")} hồ sơ sinh viên đã xác thực MSSV`}>
              <div className="h-full bg-slate-700" style={{ width: `${Math.min(100, (verified / eligible) * 100)}%` }} />
            </div>
            <p className="mt-2 text-sm text-slate-700">{verified.toLocaleString("vi-VN")} đã xác thực / {eligible.toLocaleString("vi-VN")} hồ sơ sinh viên</p>
          </>
        ) : verificationAvailable ? (
          <p className="mt-2 text-sm text-slate-600">Chưa có hồ sơ sinh viên trong tổng hiện tại.</p>
        ) : (
          <p className="mt-2 text-sm text-slate-600">Không tải được số liệu xác thực.</p>
        )}
        <p className="mt-2 text-sm leading-5 text-slate-600">Tỷ lệ là trạng thái hiện tại, không phải tiến trình lịch sử.</p>
      </section>
    </section>
  );
}
