export const LOST_FOUND_KINDS = ["LOST", "FOUND"] as const;
export type LostFoundKind = (typeof LOST_FOUND_KINDS)[number];

export const LOST_FOUND_CATEGORIES = [
  "STUDENT_CARD",
  "ELECTRONICS",
  "WALLET_PAPERS",
  "PERSONAL_ITEMS",
  "OTHER",
] as const;
export type LostFoundCategory = (typeof LOST_FOUND_CATEGORIES)[number];

export type LostFoundItem = {
  id: string;
  title: string;
  description: string;
  kind: LostFoundKind;
  category: LostFoundCategory | "ALL";
  location: string;
  date: string;
  contact_name: string;
  contact_phone: string;
  image_url: string | null;
  is_resolved: boolean;
  is_hidden: boolean;
  user_id: string | null;
  created_at: string;
  updated_at: string;
};

export type LostFoundFilters = {
  kind?: LostFoundKind | "ALL";
  category?: LostFoundCategory | "ALL";
  status?: "OPEN" | "RESOLVED" | "HIDDEN" | "ALL";
  search?: string;
  onlyMine?: boolean;
};

export const LOST_FOUND_KIND_LABEL: Record<LostFoundKind, string> = {
  LOST: "Bị mất",
  FOUND: "Đã nhặt được",
};

export const LOST_FOUND_CATEGORY_LABEL: Record<LostFoundCategory, string> = {
  STUDENT_CARD: "Thẻ sinh viên",
  ELECTRONICS: "Thiết bị điện tử",
  WALLET_PAPERS: "Ví và giấy tờ",
  PERSONAL_ITEMS: "Đồ dùng cá nhân",
  OTHER: "Khác",
};
