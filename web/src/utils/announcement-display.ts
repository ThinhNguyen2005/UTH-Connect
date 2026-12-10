export const announcementCategories = [
  { label: "Thông báo chung", value: "GENERAL" },
  { label: "Đào tạo", value: "ACADEMIC" },
  { label: "Khảo thí & Lịch thi", value: "EXAMINATION" },
  { label: "Học phí", value: "TUITION" },
  { label: "Đoàn–Hội", value: "ACTIVITIES" },
] as const;

export function announcementCategoryLabel(category: string | null) {
  return announcementCategories.find(({ value }) => value === category)?.label ?? "Thông báo";
}

export function campusNoticeHref(id: string) {
  return "/notifications?notice=" + encodeURIComponent(id);
}

export function webMediaUrl(value?: string | null) {
  if (!value) return null;
  try {
    const url = new URL(value);
    return url.protocol === "https:" && !url.username && !url.password ? url.href : null;
  } catch {
    return null;
  }
}

export function announcementLead(summary: string, content: string) {
  const intro = summary.trim();
  return intro && !content.trimStart().startsWith(intro) ? intro : "";
}

export function announcementSummary(summary: string, content: string) {
  return summary.trim() || content.trim().slice(0, 240);
}
