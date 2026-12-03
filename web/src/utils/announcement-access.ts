import type { AppUserRole } from "@/providers/auth-provider";

export const announcementsPath = "/admin/announcements";

export function canComposeAnnouncements(role: AppUserRole | undefined): boolean {
  return role === "admin" || role === "organizer" || role === "lecturer";
}
