export interface BookListingItem {
  id: string;
  owner_user_id: string;
  title: string;
  subject: string;
  condition: "NEW" | "GOOD" | "USED";
  deal_type: "SALE" | "EXCHANGE";
  price_vnd: number | null;
  description: string;
  seller_name: string;
  contact: string;
  image_path: string | null;
  status: "AVAILABLE" | "SOLD";
  created_at: string;
  updated_at: string;
  profiles?: {
    display_name?: string | null;
    email?: string | null;
    student_id?: string | null;
  } | null;
}

export type BookListItem = Omit<BookListingItem, "contact" | "updated_at" | "profiles">;
