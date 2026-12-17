export interface AttendanceRegistration {
  user_id: string;
  student_id?: string | null;
  display_name?: string | null;
  email?: string | null;
}

export interface AttendanceRecord {
  user_id: string;
  checked_in_at?: string | null;
  checked_in_by?: string | null;
}

export interface AttendanceCsvInput {
  eventTitle: string;
  exportedAt: string;
  registrations: AttendanceRegistration[];
  attendance: AttendanceRecord[];
}

export function escapeCsvCell(
  value: string | number | null | undefined
): string {
  if (value === null || value === undefined) return '""';
  const str = String(value);
  const safe = /^[\s\u0000-\u001f]*[=+\-@]/.test(str) ? `'${str}` : str;
  return `"${safe.replace(/"/g, '""')}"`;
}

export function buildAttendanceCsv(input: AttendanceCsvInput): string {
  const attendanceByUser = new Map(
    input.attendance.map((record) => [record.user_id, record])
  );

  const rows: (string | number | null | undefined)[][] = [
    ["Sự kiện", input.eventTitle],
    ["Thời gian xuất báo cáo", input.exportedAt],
    [],
    [
      "MSSV",
      "Họ và tên",
      "Email",
      "Trạng thái điểm danh",
      "Thời gian điểm danh",
      "Người điểm danh",
    ],
  ];

  input.registrations.forEach((registration) => {
    const attendance = attendanceByUser.get(registration.user_id);
    const checkedInAt = attendance?.checked_in_at
      ? new Date(attendance.checked_in_at).toLocaleString("vi-VN", {
          timeZone: "Asia/Ho_Chi_Minh",
        })
      : "";

    rows.push([
      registration.student_id || "",
      registration.display_name || "",
      registration.email || "",
      attendance ? "Đã điểm danh" : "Chưa điểm danh",
      checkedInAt,
      attendance?.checked_in_by || "",
    ]);
  });

  return rows.map((row) => row.map(escapeCsvCell).join(",")).join("\r\n");
}
