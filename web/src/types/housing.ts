export interface HousingPostListItem {
  id: string;
  title: string;
  type: string;
  campus?: string | null;
  monthly_rent_vnd?: number | null;
  price?: number | null;
  area_m2?: number | null;
  available_slots?: number | null;
  utilities_included?: boolean | null;
  address_label?: string | null;
  location?: string | null;
  road_distance_m?: number | null;
  images?: unknown;
}

export type HousingCampus = "ALL" | "CS1_QUANG_TRUNG" | "CS2_THU_DUC" | "CS3_TO_KY";

export interface HousingDetail extends HousingPostListItem {
  author_id: string;
  campus: string;
  description: string;
  host_name: string;
  host_student_id: string;
  contact_phone: string;
  contact_zalo_url: string;
  contact_zalo_enabled?: boolean | null;
  images: string[];
  monthly_rent_vnd: number;
  deposit_vnd: number;
  utilities_included: boolean;
  electricity_price?: string | null;
  water_price?: string | null;
  service_fee?: string | null;
  available_slots: number;
  gender_preference: string;
  schedule_note: string;
  amenities: string[];
  address_label: string;
  latitude: number;
  longitude: number;
  verified: boolean;
}

export interface HousingModerationItem extends HousingDetail {
  status: string;
  report_count: number;
  rejection_reason: string | null;
  created_at: string;
  updated_at: string;
  profiles: { display_name: string | null; email: string | null } | null;
}
