import type { HomeNotification } from "./home";

export interface NotificationListItem extends HomeNotification {
  summary: string;
  author: string | null;
}
