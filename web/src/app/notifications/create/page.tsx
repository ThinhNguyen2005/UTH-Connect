import { redirect } from "next/navigation";
import { announcementsPath } from "@/utils/announcement-access";

export default function CreateNotificationPage() {
  redirect(announcementsPath);
}
