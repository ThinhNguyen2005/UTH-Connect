import type { EventListItem } from "./events";
import type { HousingPostListItem } from "./housing";

export interface HomeNotification {
  id: string;
  title: string;
  category: string | null;
  published_at: string;
  is_pinned: boolean;
  summary: string;
  image_url: string | null;
}

export interface HomeData {
  stats: { eventsCount: number; notificationsCount: number; housingCount: number };
  notifications: HomeNotification[];
  events: Pick<EventListItem, "id" | "title" | "campus" | "location" | "start_at" | "points" | "banner_url">[];
  housing: Pick<HousingPostListItem, "id" | "title" | "monthly_rent_vnd" | "price" | "campus" | "type">[];
  hasError: boolean;
}
