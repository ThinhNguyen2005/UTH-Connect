export const HOUSING_CAMPUS_LABELS: Record<string, string> = {
  CS1: "CS1 Võ Oanh",
  CS1_QUANG_TRUNG: "CS1 Võ Oanh",
  CS2: "CS2 Thủ Đức",
  CS2_THU_DUC: "CS2 Thủ Đức",
  CS3: "CS3 Tô Ký",
  CS3_TO_KY: "CS3 Tô Ký",
};

export const HOUSING_TYPE_LABELS: Record<string, string> = {
  ROOM_FOR_RENT: "Phòng cho thuê",
  LOOKING_FOR_ROOMMATE: "Tìm người ở ghép",
  LOOKING_FOR_ROOM: "Tìm phòng",
};

export const HOUSING_AMENITY_LABELS: Record<string, string> = {
  MEZZANINE: "Gác lửng",
  AIR_CONDITIONER: "Điều hòa",
  MACHINE_WASH: "Máy giặt",
  FREE_HOURS: "Giờ giấc tự do",
  GOVERNMENT_UTILITY_RATES: "Điện nước giá nhà nước",
  SECURED_PARKING: "Chỗ để xe an toàn",
  COOKING: "Được nấu ăn",
  HIGH_SPEED_WIFI: "Wi-Fi tốc độ cao",
  HOT_WATER: "Nước nóng",
  BALCONY: "Ban công",
  KEY_CARD: "Thẻ ra vào",
};

export const HOUSING_GENDER_LABELS: Record<string, string> = {
  ANY: "Bất kỳ",
  MALE: "Nam",
  FEMALE: "Nữ",
};

export const EVENT_CAMPUS_OPTIONS = [
  "CS1 Võ Oanh",
  "CS2 Thủ Đức",
  "CS3 Tô Ký",
  "Online",
] as const;

export function getHousingCampusLabel(campus?: string | null): string {
  if (!campus) return "Cơ sở UTH";
  return HOUSING_CAMPUS_LABELS[campus] || campus;
}
