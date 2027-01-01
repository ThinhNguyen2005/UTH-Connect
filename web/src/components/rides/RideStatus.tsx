import { campusLabel, formatVietnamTimestamp as time } from "@/utils/rideShareAdmin";

export const phases: Record<string, string> = {
  PICKUP: "Đang đến đón", WAITING: "Chờ đón khách", RIDING: "Đang di chuyển",
  ENDING: "Chờ xác nhận đến nơi", DONE: "Đã hoàn thành", CANCELLED: "Đã hủy",
  NO_SHOW: "Không gặp nhau", EXPIRED: "Hết thời hạn", UNCONFIRMED: "Thiếu xác nhận kết thúc",
};

export type Fix = { lat: number; lng: number; at: string };
export type Trip = {
  phase: string; origin?: string; destination?: string; started: string; expires?: string;
  driver?: string; plate?: string; vehicle?: string; location?: Fix; updated?: string;
  estimate?: { distance: number; minutes: number };
};

export function route(ride: Trip) {
  return (ride.origin ? campusLabel(ride.origin) : "Điểm đón") + " → " +
    (ride.destination ? campusLabel(ride.destination) : "Điểm đến");
}

export function Preview({ ride }: { ride: Trip }) {
  const vehicle = ride.vehicle === "CAR" ? "Ô tô" : ride.vehicle === "MOTORBIKE" ? "Xe máy" : "";
  return (
    <div className="space-y-1">
      <p className="font-semibold text-teal-800">{phases[ride.phase]}</p>
      <p>{route(ride)}</p>
      <p>{[vehicle, ride.driver, ride.plate].filter(Boolean).join(" · ")}</p>
      <p className="text-sm text-slate-600">Bắt đầu {time(ride.started)}</p>
    </div>
  );
}

// Request only the surrounding public tiles. The exact marker stays in the browser.
export function Position({ fix, once = false }: { fix: Fix; once?: boolean }) {
  const age = Date.now() - Date.parse(fix.at);
  if (!once && age >= 120000) return <p>Không có vị trí mới.</p>;
  const zoom = 14;
  const x = (fix.lng + 180) / 360 * 2 ** zoom;
  const lat = Math.max(-85, Math.min(85, fix.lat)) * Math.PI / 180;
  const y = (1 - Math.asinh(Math.tan(lat)) / Math.PI) / 2 * 2 ** zoom;
  return (
    <figure className="space-y-2">
      <figcaption className="text-sm">
        {once ? "Vị trí gửi một lần" : age > 30000 ? "Vị trí cũ" : "Cập nhật"} · {time(fix.at)}
      </figcaption>
      <div className="relative mx-auto h-56 w-full max-w-lg overflow-hidden rounded-lg bg-slate-100"
        role="img" aria-label="Vị trí được chia sẻ trên bản đồ">
        {[-1,0,1].flatMap(i => [-1,0,1].map(j => (
          <div key={i + ":" + j} className="absolute h-64 w-64"
            style={{
              left: "calc(50% + " + ((Math.floor(x) + i - x) * 256) + "px)",
              top: "calc(50% + " + ((Math.floor(y) + j - y) * 256) + "px)",
              backgroundImage: "url(https://tile.openstreetmap.org/" + zoom + "/" + (Math.floor(x)+i) + "/" + (Math.floor(y)+j) + ".png)",
            }} />
        )))}
        <span className="absolute left-1/2 top-1/2 h-4 w-4 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-white bg-teal-800 ring-2 ring-teal-800" />
        <a href="https://www.openstreetmap.org/copyright" rel="noreferrer" target="_blank"
          className="absolute bottom-0 right-0 bg-white px-1 text-xs underline">© OpenStreetMap</a>
      </div>
    </figure>
  );
}
