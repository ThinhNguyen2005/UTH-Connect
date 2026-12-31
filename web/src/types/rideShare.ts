export const RIDE_REPORT_REASONS = [
  "HARASSMENT",
  "NO_SHOW",
  "UNSAFE_DRIVING",
  "FAKE_INFO",
  "COMMERCIAL",
  "OTHER",
] as const;

export type RideReportReason = (typeof RIDE_REPORT_REASONS)[number];

export const RIDE_REPORT_STATUSES = ["OPEN", "REVIEWED", "DISMISSED"] as const;
export type RideReportStatus = (typeof RIDE_REPORT_STATUSES)[number];
export type RideReportFilter = RideReportStatus | "ALL";
export type RideReportResolutionStatus = "REVIEWED" | "DISMISSED";

export type RideCampusCode = "CS1_QUANG_TRUNG" | "CS2_THU_DUC" | "CS3_TO_KY";
export type RideDirection = "TO_CAMPUS" | "FROM_CAMPUS" | "CAMPUS_TO_CAMPUS";
export type RideRole = "DRIVER" | "PASSENGER";
export type RidePostStatus = "OPEN" | "MATCHED" | "COMPLETED" | "CANCELLED" | "EXPIRED";
export type RideMatchStatus = "PENDING" | "CONFIRMED" | "REJECTED" | "CANCELLED" | "COMPLETED";

export type RideParticipant = RideProfileSummary & { student_id: string | null };

export interface AdminRide extends RidePostSummary {
  updated_at: string;
  role: RideRole;
  status: RidePostStatus | RideMatchStatus;
  author: RideParticipant;
  requester: RideParticipant | null;
  seats_requested: number | null;
}

export interface RideProfileSummary {
  display_name: string | null;
  email: string | null;
}

export interface RidePostSummary {
  id: string;
  role?: RideRole | string | null;
  direction?: RideDirection | string | null;
  origin_campus?: string | null;
  destination_campus?: string | null;
  area_label?: string | null;
  status?: RidePostStatus | string | null;
  departure_at?: string | null;
  seats_total?: number | null;
  seats_filled?: number | null;
  author_id?: string | null;
  author_name?: string | null;
}

export interface RideReportRow {
  id: string;
  reporter_id: string;
  reported_user_id: string;
  post_id: string | null;
  match_id: string | null;
  reason: RideReportReason | string;
  details: string;
  status: RideReportStatus;
  admin_note: string;
  resolved_by: string | null;
  resolved_at: string | null;
  created_at: string;
  reporter?: RideProfileSummary | null;
  reported_user?: RideProfileSummary | null;
  post?: Pick<
    RidePostSummary,
    "id" | "area_label" | "direction" | "origin_campus" | "destination_campus" | "status" | "role"
  > | null;
}

export interface RideReportMessage {
  id: string;
  match_id: string;
  sender_id: string;
  sender_name: string | null;
  content: string;
  quick_reply_code: string | null;
  created_at: string;
}

export interface RideReportContext {
  report: {
    id: string;
    reporter_id: string;
    reporter_name: string | null;
    reported_user_id: string;
    reported_user_name: string | null;
    post_id: string | null;
    match_id: string | null;
    reason: RideReportReason | string;
    details: string;
    status: RideReportStatus;
    admin_note: string;
    resolved_by: string | null;
    resolved_at: string | null;
    created_at: string;
  };
  post: RidePostSummary | null;
  messages: RideReportMessage[];
}

export interface RideShareStats {
  open_by_campus: {
    CS1_QUANG_TRUNG: number;
    CS2_THU_DUC: number;
    CS3_TO_KY: number;
  };
  matches_7d_total: number;
  matches_7d_confirmed: number;
  open_reports: number;
}
