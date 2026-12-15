export interface EventRegistrationRow {
  user_id: string;
  student_id?: string | null;
  display_name?: string | null;
  email?: string | null;
  registered_at?: string | null;
}

export interface EventAttendanceRow {
  user_id: string;
  checked_in_at?: string | null;
  checked_in_by?: string | null;
}

export interface EventRosterEntry {
  userId: string;
  studentId: string;
  displayName: string;
  email: string;
  registered: boolean;
  registeredAt: string | null;
  checkedIn: boolean;
  checkedInAt: string | null;
  checkedInByLabel: string;
}

export type EventRosterTab = "registered" | "checked_in" | "not_checked_in";

export interface EventRosterSummary {
  totalRegistered: number;
  totalCheckedIn: number;
  totalNotCheckedIn: number;
  checkInRate: number;
}

export const SELF_CHECK_IN_LABEL = "Tự điểm danh";
export const ORGANIZER_CHECK_IN_LABEL = "Ban tổ chức";

function resolveCheckerLabel(
  userId: string,
  checkedInBy: string | null | undefined,
  checkerNames: Record<string, string>
): string {
  if (!checkedInBy || checkedInBy === userId) return SELF_CHECK_IN_LABEL;
  return checkerNames[checkedInBy] || ORGANIZER_CHECK_IN_LABEL;
}

export function mergeEventRoster(
  registrations: EventRegistrationRow[],
  attendance: EventAttendanceRow[],
  checkerNames: Record<string, string> = {}
): EventRosterEntry[] {
  const attendanceByUser = new Map(attendance.map((row) => [row.user_id, row]));
  const entries: EventRosterEntry[] = [];
  const seen = new Set<string>();

  for (const reg of registrations) {
    seen.add(reg.user_id);
    const att = attendanceByUser.get(reg.user_id);
    entries.push({
      userId: reg.user_id,
      studentId: reg.student_id || "",
      displayName: reg.display_name || "",
      email: reg.email || "",
      registered: true,
      registeredAt: reg.registered_at || null,
      checkedIn: Boolean(att),
      checkedInAt: att?.checked_in_at || null,
      checkedInByLabel: att
        ? resolveCheckerLabel(reg.user_id, att.checked_in_by, checkerNames)
        : "",
    });
  }

  // Điểm danh không có dòng đăng ký (khách vãng lai): vẫn hiện trong danh sách đã quét.
  for (const att of attendance) {
    if (seen.has(att.user_id)) continue;
    entries.push({
      userId: att.user_id,
      studentId: "",
      displayName: "",
      email: "",
      registered: false,
      registeredAt: null,
      checkedIn: true,
      checkedInAt: att.checked_in_at || null,
      checkedInByLabel: resolveCheckerLabel(
        att.user_id,
        att.checked_in_by,
        checkerNames
      ),
    });
  }

  return entries;
}

function timeOf(value: string | null): number {
  if (!value) return 0;
  const ms = new Date(value).getTime();
  return Number.isNaN(ms) ? 0 : ms;
}

export function filterEventRoster(
  entries: EventRosterEntry[],
  tab: EventRosterTab,
  search: string
): EventRosterEntry[] {
  const term = search.trim().toLowerCase();
  const filtered = entries.filter((entry) => {
    if (tab === "registered" && !entry.registered) return false;
    if (tab === "checked_in" && !entry.checkedIn) return false;
    if (tab === "not_checked_in" && !(entry.registered && !entry.checkedIn)) {
      return false;
    }
    if (!term) return true;
    return [entry.studentId, entry.displayName, entry.email].some((field) =>
      field.toLowerCase().includes(term)
    );
  });

  return filtered.sort((a, b) =>
    tab === "checked_in"
      ? timeOf(b.checkedInAt) - timeOf(a.checkedInAt)
      : timeOf(b.registeredAt) - timeOf(a.registeredAt)
  );
}

export function summarizeEventRoster(
  entries: EventRosterEntry[]
): EventRosterSummary {
  const registered = entries.filter((entry) => entry.registered);
  const totalRegistered = registered.length;
  const totalCheckedIn = entries.filter((entry) => entry.checkedIn).length;
  const registeredCheckedIn = registered.filter(
    (entry) => entry.checkedIn
  ).length;
  const totalNotCheckedIn = totalRegistered - registeredCheckedIn;
  const checkInRate =
    totalRegistered === 0
      ? 0
      : Math.round((registeredCheckedIn / totalRegistered) * 100);
  return { totalRegistered, totalCheckedIn, totalNotCheckedIn, checkInRate };
}
