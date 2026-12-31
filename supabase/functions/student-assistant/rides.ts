const campuses = ["CS1_QUANG_TRUNG", "CS2_THU_DUC", "CS3_TO_KY"];
const vnClock = new Intl.DateTimeFormat("en-GB", {
  timeZone: "Asia/Ho_Chi_Minh", hourCycle: "h23", hour: "2-digit", minute: "2-digit",
  day: "2-digit", month: "2-digit",
});

export type RideLookup = (
  filters: { p_direction: string; p_campus: string; p_role: string }, signal: AbortSignal,
) => Promise<Record<string, unknown>[]>;

const CLOCK = /\b(?:(truoc|sau|luc|before|after|at)\s+)?(\d{1,2})(?:\s*(h|gio|:)(?:\s*(\d{1,2}))?)?(?:\s*(am|pm|sang|trua|chieu|toi|dem|evening))?\b/g;

function timeRange(question: string, now: number) {
  const local = new Date(now + 7 * 3600000);
  const day = Date.UTC(local.getUTCFullYear(), local.getUTCMonth(), local.getUTCDate() +
    (/\b(mai|tomorrow)\b/.test(question) ? 1 : 0), -7);
  const clocks = [...question.matchAll(CLOCK)].filter((m) => m[1] || m[3] || m[5]);
  if (clocks.length > 1) return null;
  const clock = clocks[0];
  const period = clock?.[5];
  let from = 0, until = 1440;
  if (/\b(sang|morning)\b/.test(question)) until = 720;
  if (/\b(chieu|afternoon)\b/.test(question)) { from = 720; until = 1080; }
  if (period === "toi" || /\b(buoi toi|toi nay|toi (?:ngay )?mai|evening)\b/.test(question)) from = 1080;
  if (clock) {
    let hour = Number(clock[2]);
    const minute = Number(clock[4] ?? 0);
    if (hour > 23 || minute > 59 || (clock[3] === ":" && clock[4]?.length !== 2)) return null;
    if ((period === "am" || period === "pm") && (hour === 0 || hour > 12)) return null;
    if (hour === 12 && (period === "am" || period === "dem" || period === "sang")) hour = 0;
    else if (hour < 12 && (from >= 720 || period === "pm" || period === "trua" || period === "dem")) hour += 12;
    const time = hour * 60 + minute;
    if (time < from || time >= until) return null;
    if (["truoc", "before"].includes(clock[1])) until = Math.min(until, time);
    else if (["sau", "after"].includes(clock[1])) from = Math.max(from, time + 1);
    else { from = Math.max(from, time - 45); until = Math.min(until, time + 46); }
  }
  return [Math.max(now, day + from * 60000), day + until * 60000];
}

// Only aggregate public ride fields. Never send profile, contact, GPS or chat data to a model.
export async function rideAnswer(
  question: string, locale: "vi" | "en", now: number, user: string, lookup: RideLookup,
  signal: AbortSignal, normalize: (text: string) => string,
) {
  if (!/\b(di chung xe|di ghep xe|ghep xe|ghep chuyen|di nho|tim xe|tim chuyen xe|xe ghep|tim nguoi di cung|tim khach|carpool|rideshare|find a ride|co ai di tu)\b/.test(question)) return null;
  const en = locale === "en";
  const campusPattern = /\b(?:co so|cs|campus)\s*([123])\b/g;
  const campus = [...question.matchAll(campusPattern)];
  const range = timeRange(question.replace(campusPattern, " "), now);
  const clarify = (text: string) => ({ status: "NEEDS_CLARIFICATION", messageCode: "SEARCH_CLARIFY", rideLines: [text] });
  if (!range) return clarify(en ? "Please give one departure time, such as 19:00." :
    "Bạn cho mình một giờ khởi hành cụ thể nhé, ví dụ 19:00.");
  if (campus.length !== 1 || /\b(ngay kia|tuan sau|next week|thu [2-7]|chu nhat|hom qua|yesterday)\b/.test(question)) {
    return clarify(en ? "Specify one campus (CS1, CS2 or CS3) and today or tomorrow." :
      "Bạn muốn đi chung xe ở CS1, CS2 hay CS3, hôm nay hay ngày mai?");
  }
  if (/\b(dang chuyen|dat xe|dang tin|gui yeu cau|book a ride|post a ride)\b/.test(question)) {
    return clarify(en ? "I can only search. Open Ride sharing to post or request a ride." :
      "Mình chỉ có thể tìm chuyến. Hãy mở Đi chung xe để đăng hoặc gửi yêu cầu.");
  }
  const fromCampus = question.match(/\b(?:tu|from)\s+(?:co so|cs|campus)\s*[123]\b(.*)/);
  const wantsPassenger = /\b(tim khach|tim nguoi di cung|cho di nho|co xe|find passengers)\b/.test(question);
  const place = fromCampus
    ? fromCampus[1].match(/\b(?:ve|den|toi(?!\s+(?:nay|mai|ngay|hom|luc)\b)|to)\s+(.+?)(?=\s+(?:truoc|sau|luc|hom nay|ngay mai|(?:sang|chieu|toi) (?:nay|mai)|evening|before|after|at|\d{1,2}\s*(?:h|gio|:))|[?.!,]|$)/)?.[1]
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
