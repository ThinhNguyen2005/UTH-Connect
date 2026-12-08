export type EventCampus = "ALL" | "CS1" | "CS2" | "CS3";

export interface EventListItem {
  id: string;
  title: string;
  description: string | null;
  campus: string | null;
  location: string | null;
  start_at: string;
  banner_url: string | null;
  points: number;
  current_registered: number;
  max_participants: number;
}

export interface EventListData {
  events: EventListItem[];
  registeredEventIds: string[];
}

export interface EventDetail extends EventListItem {
  end_at: string;
  status: string;
  registration_deadline: string | null;
  organizer_name: string | null;
}
