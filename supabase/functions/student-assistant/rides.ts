const campuses = ["CS1_QUANG_TRUNG", "CS2_THU_DUC", "CS3_TO_KY"];
const vnClock = new Intl.DateTimeFormat("en-GB", {
  timeZone: "Asia/Ho_Chi_Minh", hourCycle: "h23", hour: "2-digit", minute: "2-digit",
  day: "2-digit", month: "2-digit",
});

export type RideLookup = (
  filters: { p_direction: string; p_campus: string; p_role: string }, signal: AbortSignal,
) => Promise<Record<string, unknown>[]>;

function timeRange(question: string, now: number) {
  const local = new Date(now + 7 * 3600000);
  const day = Date.UTC(local.getUTCFullYear(), local.getUTCMonth(), local.getUTCDate() +
    (/\b(mai|tomorrow)\b/.test(question) ? 1 : 0), -7);
  const clock = question.match(/\b(truoc|sau|luc|before|after|at)\s+(\d{1,2})(?:h|:| gio)?(\d{2})?\b/);
  let from = 0, until = 1440;
  if (/\b(sang|morning)\b/.test(question)) until = 720;
  if (/\b(chieu|afternoon)\b/.test(question)) { from = 720; until = 1080; }
  if (/\b(buoi toi|toi nay|toi mai|evening)\b/.test(question)) from = 1080;
  if (clock) {
    let hour = Number(clock[2]);
    const minute = Number(clock[3] ?? 0);
    if (hour > 23 || minute > 59) return null;
    if (hour < 12 && from >= 720) hour += 12;
    const time = hour * 60 + minute;
    if (["truoc", "before"].includes(clock[1])) until = Math.min(until, time);
    else if (["sau", "after"].includes(clock[1])) from = Math.max(from, time + 1);
    else { from = Math.max(from, time - 45); until = Math.min(until, time + 46); }
  }
  return [day + from * 60000, day + until * 60000];
}

// Only aggregate public ride fields. Never send profile, contact, GPS or chat data to a model.
export async function rideAnswer(
  question: string, locale: "vi" | "en", now: number, user: string, lookup: RideLookup,
  signal: AbortSignal, normalize: (text: string) => string,
) {
  if (!/\b(di chung xe|di ghep xe|ghep xe|di nho|tim xe|tim chuyen xe|xe ghep|tim nguoi di cung|tim khach|carpool|rideshare|find a ride|co ai di tu)\b/.test(question)) return null;
  const en = locale === "en";
  const campus = [...question.matchAll(/\b(?:co so|cs|campus)\s*([123])\b/g)];
  const range = timeRange(question, now);
  const clarify = (text: string) => ({ status: "NEEDS_CLARIFICATION", messageCode: "SEARCH_CLARIFY", rideLines: [text] });
  if (campus.length !== 1 || !range || /\b(ngay kia|tuan sau|next week|thu [2-7]|chu nhat|hom qua|yesterday)\b/.test(question)) {
    return clarify(en ? "Specify one campus (CS1, CS2 or CS3) and today or tomorrow." :
      "Bạn muốn đi chung xe ở CS1, CS2 hay CS3, hôm nay hay ngày mai?");
  }
  if (/\b(dang chuyen|dat xe|dang tin|gui yeu cau|book a ride|post a ride)\b/.test(question)) {
    return clarify(en ? "I can only search. Open Ride sharing to post or request a ride." :
      "Mình chỉ có thể tìm chuyến. Hãy mở Đi chung xe để đăng hoặc gửi yêu cầu.");
  }
  const fromCampus = /\b(tu|from)\s+(co so|cs|campus)\s*[123]\b/.test(question);
  const wantsPassenger = /\b(tim khach|tim nguoi di cung|cho di nho|co xe|find passengers)\b/.test(question);
  const place = fromCampus
    ? question.match(/\b(?:ve|den|toi|to)\s+(.+?)(?=\s+(?:truoc|sau|luc|hom nay|ngay mai|before|after|at)\b|[?.!,]|$)/)?.[1]
    : question.match(/\b(?:tu|from)\s+(.+?)\s+(?:(?:ve|den|toi|di|to)\s+)?(?:co so|cs|campus)\s*[123]\b/)?.[1];
  const filters = {
    p_campus: campuses[Number(campus[0][1]) - 1],
    p_direction: fromCampus ? "FROM_CAMPUS" : "TO_CAMPUS",
    p_role: wantsPassenger ? "PASSENGER" : "DRIVER",
  };
  const rows = await lookup(filters, signal);
  const lines: string[] = [];
  for (const row of rows) {
    const departure = Date.parse(String(row.departure_at));
    const seats = Number(row.seats_left);
    if (row.author_id === user || !Number.isInteger(seats) || seats < 1 || seats > 4 ||
        !Number.isFinite(departure) || departure < range[0] || departure >= range[1]) continue;
    const area = typeof row.area_label === "string" ? row.area_label.trim() : "";
    if (place && !normalize(area).includes(place.trim())) continue;
    const safe = /^[\p{L}\p{M} .,-]{2,60}$/u.test(area) && !/www\.|https?|\.com/i.test(area);
    const point = safe ? area : (en ? "Meeting area" : "Khu vực hẹn");
    const name = "CS" + campus[0][1];
    const route = fromCampus ? name + " → " + point : point + " → " + name;
    const info = wantsPassenger ? (en ? "Passenger" : "Người đi nhờ") :
      seats + (en ? " seat(s)" : " chỗ");
    lines.push(route + " · " + vnClock.format(departure) + " · " + info);
    if (lines.length === 5) break;
  }
  return lines.length
    ? { status: "EXACT_MATCH", messageCode: "SEARCH_MATCHES", rideLines: lines }
    : { status: "NO_MATCH", messageCode: "SEARCH_NO_MATCH",
      rideLines: [en ? "No matching rides. Try another time or campus." : "Chưa có chuyến phù hợp. Bạn thử đổi giờ hoặc cơ sở nhé."] };
}
