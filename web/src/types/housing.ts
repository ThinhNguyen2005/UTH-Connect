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
  images?: unknown;
}

export type HousingCampus = "ALL" | "CS1_QUANG_TRUNG" | "CS2_THU_DUC" | "CS3_TO_KY";
