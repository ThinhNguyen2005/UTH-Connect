import type { Topic } from "./search.ts";

function fold(raw: string): string {
  return raw.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/gi, "d")
    .toLowerCase().replace(/[^a-z0-9]+/g, " ").trim().replace(/\s+/g, " ");
}

const SMALL_TALK = /^(?:(?:chao|xin chao|hello|hi|hey|alo|buddy|cam on|thanks|thank you|ok|oke|okay|duoc roi|hay qua|tot qua|ban oi|ban la ai|ban khoe khong|how are you|toi chan|minh chan|buon qua)(?: ban| buddy| uth buddy| nhe| nha| a| roi| lam)?|(?:con|the|vay|neu|what about|and|then)(?: thi)?(?: sao| gi| the nao| nua| khong| vay| what| else)?|co khong|con khong|bao nhieu|bao nhiu|gia bao nhieu|gia bao nhiu|gia bao nhieu tien|how much|o dau|where|when|why|tai sao|sao vay|tim tiep|xem tiep|them nua|tiep tuc|more|next|show more)$/;
const CAMPUS = /\b(?:cs\s*\d+|co so (?:\d+|mot|hai|ba)|campus\s*\d+|vo oanh|thu duc|to ky)\b/;
const PRICE = /\b(?:\d+\s*(?:trieu|tr\d*|ngan|nghin|k|vnd|dong|cu|million)|(?:duoi|tren|toi da|khong qua|khoang|tam|under|above|around|at most)\s+\d+)\b/;
const EVENT_TIME = /\b(?:hom nay|ngay mai|cuoi tuan nay|tuan sau|tuan toi|thang toi|today|tomorrow|this weekend|next week|next month|dang dien ra|ongoing|con (?:mo )?dang ky|dang ky duoc|open registration)\b/;
const HOUSING_DETAIL = /\b(?:may lanh|dieu hoa|ban cong|may giat|giu xe|bai xe|nau an|bep|wifi|internet|nuoc nong|the tu|khoa tu|gac lung|gac xep|gio tu do|gia nha nuoc|dien nuoc|air conditioning|balcony|laundry|parking|kitchen|hot water|loft|(?:\d+|mot|hai|ba|bon)\s*(?:cho|nguoi|slots?))\b/;
const BOOK_DETAIL = /\b(?:mon (?:do|day)|con tot|good condition|da qua su dung|used|trao doi|doi sach|exchange|dung ten|exact title|sach moi)\b/;
const LOST_DETAIL = /\b(?:the sinh vien|the sv|student card|dien thoai|laptop|tai nghe|electronics?|vi|wallet|giay to|chias? khoa|ao|balo|tui)\b/;
const REGULATION_DETAIL = /\b(?:k(?:hoa\s*)?\s*(?:20\d{2}|\d{2})|khoa\s+(?:tuyen sinh\s+)?20\d{2}|hoc ky\s+(?:\d+|mot|hai|ba)|nam hoc\s+20\d{2}|bao nhieu tin chi|thi lai|thi cuoi ky|mon tu chon|mon bat buoc|hoc phan tu chon|hoc phan bat buoc|bi rot|rot mon|thoi han|han chot|bao lau|le phi|muc phi|giay to gi|ho so gi|dieu kien gi|can giay to|nop o dau|nhan o dau|lam o dau|xin o dau|loai giay|loai nao|giay nao|hoi ai|lien he ai|vay von|tam hoan nghia vu quan su|co duoc khong|co can khong)\b/;
const RELATIVE = /\b(?:cai do|cai nay|cai kia|mon do|mon day|o do|tai do|loai do|loai nay|do vay|thi sao|con (?:lai|nua)|that one|this one|there|what about)\b/;
const SEARCH_VERB = /\b(?:tim|kiem|xem|liet ke|loc|find|search|show|look for|list)\b/;
const SEARCH_SUBJECT = /\b(?:phong|can ho|nha|tro|o ghep|sach|giao trinh|tai lieu mon|workshop|hoi thao|su kien|hoat dong|clb|cau lac bo|that lac|nhat duoc|mat do|room|housing|books?|event|seminar|lost|found)\b/;
const UNRELATED = /\b(?:troi mua|co mua|mua khong|thoi tiet|weather|rain|buon|chan|ke chuyen|tam su|an gi|di choi|bong da hom nay|gio may|may gio roi|what time)\b/;
const TOPIC_TIME_SUBJECT = /\b(?:ve|chu de|about|on)\s+[a-z0-9]{3,}(?:\s+[a-z0-9]{2,})+/;

/** A semantic edit may not be treated as an ordinary positive search or model recovery. */
export function containsSemanticEdit(rawQuestion: string): boolean {
  return /\b(?:khong phai|khong can|khong muon|khong tim|khong lay|dung tim|dung lay|dung hien|bo qua|bo yeu cau|loai tru|ngoai tru|nham|exclude|remove|don t|do not|without|not (?!over\b|more than\b|less than\b))\b/.test(fold(rawQuestion));
}

/** No domain is inferred solely from small talk, generic pronouns, or a campus/price/date. */
export function canContinueSearchContext(rawQuestion: string, topic: Topic): boolean {
  const text = fold(rawQuestion);
  if (!text || SMALL_TALK.test(text) || UNRELATED.test(text)) return false;
  // A change to a recognized filter must belong to the active domain.
  if (topic === "HOUSING_SEARCH") return CAMPUS.test(text) || PRICE.test(text) || HOUSING_DETAIL.test(text);
  if (topic === "EVENT_SEARCH") return CAMPUS.test(text) || EVENT_TIME.test(text);
  if (topic === "BOOK_SEARCH") return PRICE.test(text) || BOOK_DETAIL.test(text);
  return LOST_DETAIL.test(text);
}

/** A regulation follow-up may ask for a specific cohort, term, or procedural facet. */
export function canContinueRegulationContext(rawQuestion: string): boolean {
  const text = fold(rawQuestion);
  return !!text && !UNRELATED.test(text) && ( /^(?:o dau|khi nao|bao lau|where|when|how long)$/.test(text) ||
    !SMALL_TALK.test(text) && REGULATION_DETAIL.test(text));
}

/** Model recovery requires independent evidence of a supported search, never a bare follow-up. */
export function canAttemptContextlessRecovery(rawQuestion: string): boolean {
  const text = fold(rawQuestion);
  if (!text || containsSemanticEdit(rawQuestion) || SMALL_TALK.test(text) || RELATIVE.test(text) || UNRELATED.test(text)) return false;
  return (SEARCH_VERB.test(text) && SEARCH_SUBJECT.test(text)) ||
    (EVENT_TIME.test(text) && TOPIC_TIME_SUBJECT.test(text));
}

/** A missing preference is not a grounded answer; these prompts use no user text. */
export function contextClarificationText(topic: Topic | "UTH_REGULATION", locale: "vi" | "en"): string {
  const prompts: Record<Topic | "UTH_REGULATION", readonly [string, string]> = {
    HOUSING_SEARCH: ["Mình vẫn đang tìm phòng trọ. Bạn muốn đổi mức giá, cơ sở hay tiện ích nào?", "We are still searching for housing. Which budget, campus, or amenity should I change?"],
    EVENT_SEARCH: ["Mình vẫn đang tìm sự kiện. Bạn muốn xem trong khoảng thời gian nào hoặc ở cơ sở nào?", "We are still searching events. What date range or campus should I use?"],
    BOOK_SEARCH: ["Mình vẫn đang tìm sách. Bạn muốn đổi tên sách, mức giá hay hình thức trao đổi?", "We are still searching books. Which title, price, or deal type should I change?"],
    LOST_FOUND_SEARCH: ["Mình vẫn đang tìm đồ thất lạc. Bạn nhớ thêm đặc điểm đồ vật hay nơi bị mất hoặc nhặt được không?", "We are still searching lost and found. Can you add an item detail or location?"],
    UTH_REGULATION: ["Mình vẫn đang tra cứu quy định UTH. Bạn muốn làm rõ điều kiện, thời hạn hay nội dung cụ thể nào?", "We are still checking UTH regulations. Which eligibility rule, deadline, or detail should I clarify?"],
  };
  return prompts[topic][locale === "vi" ? 0 : 1];
}
