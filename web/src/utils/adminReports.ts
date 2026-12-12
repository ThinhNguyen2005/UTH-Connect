import type { SupabaseClient } from "@supabase/supabase-js";
import { escapeCsvCell, type AttendanceRecord, type AttendanceRegistration } from "./attendanceCsv";
import type { BookListingItem } from "@/types/books";
import type { HousingModerationItem } from "@/types/housing";
import { fetchAllRows } from "./supabasePaged";

type ReportClient = Pick<SupabaseClient, "from">;
export interface ReportDownload { filename: string; csv: string; message: string }
export interface EventItem {
  id: string;
  title: string;
  campus: string | null;
  location: string | null;
  start_at: string;
  end_at: string;
  current_registered: number;
  max_participants: number;
  points: number;
  status: string;
  organizer_name: string | null;
}

interface ProfileReportRow {
  id: string;
  email: string | null;
  display_name: string | null;
  role: string;
  student_id: string | null;
  student_id_verified: boolean;
  class_name: string | null;
  faculty: string | null;
  created_at: string;
}

export async function loadReportEvents(client: ReportClient): Promise<EventItem[]> {
  const { data, error } = await fetchAllRows<EventItem>(async (from, to) => {
    const { data: rows, error: queryError } = await client.from("events")
      .select("id, title, campus, location, start_at, end_at, current_registered, max_participants, points, status, organizer_name")
      .order("start_at", { ascending: false }).order("id", { ascending: true })
      .range(from, to).returns<EventItem[]>();
    return { data: rows, error: queryError };
  });
  if (error) throw error;
  return data;
}


export function serializeCsv(rows: (string | number | null | undefined)[][]): string {
  return rows.map(row => row.map(escapeCsvCell).join(",")).join("\r\n");
}

// 1. Xuất danh sách điểm danh sự kiện
export async function buildAttendanceReport(client: ReportClient, selectedEventId: string, events: EventItem[]): Promise<ReportDownload> {
  if (!selectedEventId) throw new Error("Select an event before exporting");

  const event = events.find((e) => e.id === selectedEventId);
  const eventTitle = event?.title || "Sự kiện";

  const [registrationResult, attendanceResult] = await Promise.all([
    fetchAllRows<AttendanceRegistration>(async (from, to) => {
      const { data, error } = await client
        .from("registrations")
        .select("user_id, student_id, display_name, email, status, registered_at")
        .eq("event_id", selectedEventId).order("user_id", { ascending: true })
        .range(from, to).returns<AttendanceRegistration[]>();
      return { data, error };
    }),
    fetchAllRows<AttendanceRecord>(async (from, to) => {
      const { data, error } = await client
        .from("attendance")
        .select("user_id, status, checked_in_at, checked_in_by")
        .eq("event_id", selectedEventId).order("user_id", { ascending: true })
        .range(from, to).returns<AttendanceRecord[]>();
      return { data, error };
    }),
  ]);
  if (registrationResult.error) throw registrationResult.error;
  if (attendanceResult.error) throw attendanceResult.error;
  const regs = registrationResult.data;
  const atts = attendanceResult.data;

  const attMap = new Map((atts || []).map((a) => [a.user_id, a]));
  const nowStr = new Date().toLocaleString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" });

  const rows: (string | number | null | undefined)[][] = [
    ["Sự kiện", eventTitle],
    ["Thời gian xuất báo cáo", `${nowStr} Asia/Ho_Chi_Minh`],
    [],
    ["MSSV", "Họ và tên", "Email", "Trạng thái điểm danh", "Thời gian điểm danh", "Người điểm danh"],
  ];

  (regs || []).forEach((reg) => {
    const att = attMap.get(reg.user_id);
    const isCheckedIn = Boolean(att);
    const checkedInTime = att?.checked_in_at
      ? new Date(att.checked_in_at).toLocaleString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })
      : "";

    rows.push([
      reg.student_id || "",
      reg.display_name || "",
      reg.email || "",
      isCheckedIn ? "Đã điểm danh" : "Chưa điểm danh",
      checkedInTime,
      att?.checked_in_by || "",
    ]);
  });

  return { filename: `attendance-${selectedEventId}.csv`, csv: serializeCsv(rows), message: `Đã xuất thành công ${regs?.length || 0} sinh viên trong danh sách điểm danh!` };
}

// 2. Xuất toàn bộ sự kiện
export async function buildEventsReport(client: ReportClient): Promise<ReportDownload> {

  const allEvts = await loadReportEvents(client);

  const rows: (string | number | null | undefined)[][] = [
    ["BÁO CÁO TOÀN BỘ SỰ KIỆN UTH CONNECT", ""],
    ["Thời gian xuất", new Date().toLocaleString("vi-VN")],
    [],
    [
      "Mã sự kiện",
      "Tên sự kiện",
      "Cơ sở",
      "Địa điểm",
      "Bắt đầu",
      "Kết thúc",
      "Đã đăng ký",
      "Sức chứa",
      "Điểm rèn luyện",
      "Trạng thái",
      "Ban tổ chức",
    ],
  ];

  (allEvts || []).forEach((e) => {
    rows.push([
      e.id,
      e.title,
      e.campus || "",
      e.location || "",
      new Date(e.start_at).toLocaleString("vi-VN"),
      new Date(e.end_at).toLocaleString("vi-VN"),
      e.current_registered || 0,
      e.max_participants || 0,
      e.points || 0,
      e.status,
      e.organizer_name || "",
    ]);
  });

  const dateStr = new Date().toISOString().slice(0, 10);
  return { filename: `events-report-${dateStr}.csv`, csv: serializeCsv(rows), message: `Đã xuất báo cáo ${allEvts?.length || 0} sự kiện.` };
}

// 3. Xuất người dùng & phân quyền RBAC
export async function buildUsersReport(client: ReportClient): Promise<ReportDownload> {

  const { data: users, error } = await fetchAllRows<ProfileReportRow>(async (from, to) => {
    const { data, error: queryError } = await client
      .from("profiles")
      .select("id, email, display_name, role, student_id, student_id_verified, class_name, faculty, created_at")
      .order("created_at", { ascending: false }).order("id", { ascending: true })
      .range(from, to).returns<ProfileReportRow[]>();
    return { data, error: queryError };
  });
  if (error) throw error;

  const rows: (string | number | null | undefined)[][] = [
    ["BÁO CÁO DANH SÁCH TÀI KHOẢN & PHÂN QUYỀN RBAC", ""],
    ["Thời gian xuất", new Date().toLocaleString("vi-VN")],
    [],
    ["ID", "Email", "Họ và tên", "Vai trò (Role)", "MSSV", "Đã xác thực SV", "Lớp", "Khoa", "Ngày tạo"],
  ];

  (users || []).forEach((u) => {
    rows.push([
      u.id,
      u.email,
      u.display_name || "",
      u.role,
      u.student_id || "",
      u.student_id_verified ? "Đã xác thực" : "Chưa xác thực",
      u.class_name || "",
      u.faculty || "",
      u.created_at ? new Date(u.created_at).toLocaleString("vi-VN") : "",
    ]);
  });

  const dateStr = new Date().toISOString().slice(0, 10);
  return { filename: `users-rbac-report-${dateStr}.csv`, csv: serializeCsv(rows), message: `Đã xuất báo cáo ${users?.length || 0} tài khoản.` };
}

// 4. Xuất tin trọ
export async function buildHousingReport(client: ReportClient): Promise<ReportDownload> {

  const { data: posts, error } = await fetchAllRows<Pick<HousingModerationItem, "id" | "title" | "campus" | "monthly_rent_vnd" | "host_name" | "contact_phone" | "available_slots" | "status" | "created_at">>(async (from, to) => {
    const { data, error: queryError } = await client
      .from("housing_posts")
      .select("id, title, campus, monthly_rent_vnd, host_name, contact_phone, available_slots, status, created_at")
      .order("created_at", { ascending: false }).order("id", { ascending: true })
      .range(from, to).returns<Pick<HousingModerationItem, "id" | "title" | "campus" | "monthly_rent_vnd" | "host_name" | "contact_phone" | "available_slots" | "status" | "created_at">[]>();
    return { data, error: queryError };
  });
  if (error) throw error;

  const rows: (string | number | null | undefined)[][] = [
    ["BÁO CÁO TIN ĐĂNG NHÀ TRỌ & GHÉP TRỌ", ""],
    ["Thời gian xuất", new Date().toLocaleString("vi-VN")],
    [],
    ["Mã tin", "Tiêu đề", "Cơ sở", "Giá thuê/tháng", "Chủ tin", "SĐT liên hệ", "Chỗ trống", "Trạng thái", "Ngày đăng"],
  ];

  (posts || []).forEach((p) => {
    rows.push([
      p.id,
      p.title,
      p.campus,
      p.monthly_rent_vnd,
      p.host_name,
      p.contact_phone,
      p.available_slots,
      p.status,
      p.created_at ? new Date(p.created_at).toLocaleString("vi-VN") : "",
    ]);
  });

  const dateStr = new Date().toISOString().slice(0, 10);
  return { filename: `housing-report-${dateStr}.csv`, csv: serializeCsv(rows), message: `Đã xuất báo cáo ${posts?.length || 0} tin trọ.` };
}

// 5. Xuất chợ sách
export async function buildBooksReport(client: ReportClient): Promise<ReportDownload> {

  const { data: books, error } = await fetchAllRows<Pick<BookListingItem, "id" | "title" | "subject" | "price_vnd" | "deal_type" | "condition" | "status" | "seller_name" | "contact" | "created_at">>(async (from, to) => {
    const { data, error: queryError } = await client
      .from("book_listings")
      .select("id, title, subject, price_vnd, deal_type, condition, status, seller_name, contact, created_at")
      .order("created_at", { ascending: false }).order("id", { ascending: true })
      .range(from, to).returns<Pick<BookListingItem, "id" | "title" | "subject" | "price_vnd" | "deal_type" | "condition" | "status" | "seller_name" | "contact" | "created_at">[]>();
    return { data, error: queryError };
  });
  if (error) throw error;

  const rows: (string | number | null | undefined)[][] = [
    ["BÁO CÁO BÀI ĐĂNG CHỢ SÁCH GIÁO TRÌNH", ""],
    ["Thời gian xuất", new Date().toLocaleString("vi-VN")],
    [],
    ["Mã bài", "Tên sách", "Môn học", "Giá bán (VND)", "Hình thức", "Tình trạng", "Trạng thái", "Người đăng", "Liên hệ", "Ngày đăng"],
  ];

  (books || []).forEach((b) => {
    rows.push([
      b.id,
      b.title,
      b.subject,
      b.price_vnd || 0,
      b.deal_type,
      b.condition,
      b.status,
      b.seller_name,
      b.contact,
      b.created_at ? new Date(b.created_at).toLocaleString("vi-VN") : "",
    ]);
  });

  const dateStr = new Date().toISOString().slice(0, 10);
  return { filename: `books-report-${dateStr}.csv`, csv: serializeCsv(rows), message: `Đã xuất báo cáo ${books?.length || 0} bài đăng sách.` };
}
