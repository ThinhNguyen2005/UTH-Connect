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
  is_hidden?: boolean;
  created_at: string;
  updated_at: string;
  profiles?: {
    display_name?: string | null;
    email?: string | null;
    student_id?: string | null;
  } | null;
}

export type BookListingSummary = Pick<BookListingItem,
  "id" | "owner_user_id" | "title" | "subject" | "condition" | "deal_type" |
  "price_vnd" | "description" | "seller_name" | "image_path" | "status" | "created_at"
>;
