import { canPublishAnnouncements, type AppUserRole } from "@/utils/roles";

export const announcementsPath = "/admin/announcements";

export function canComposeAnnouncements(role: AppUserRole | undefined): boolean {
  return canPublishAnnouncements(role);
}
