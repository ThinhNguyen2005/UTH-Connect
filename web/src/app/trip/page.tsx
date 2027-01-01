"use client";

import { useEffect, useRef, useState } from "react";
import { Position, Preview, type Trip } from "@/components/rides/RideStatus";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { formatVietnamTimestamp as time, tripToken } from "@/utils/rideShareAdmin";

export default function SharedRide() {
  const [trip, setTrip] = useState<Trip | null>(null);
  const [message, setMessage] = useState("Đang kiểm tra liên kết…");
  const opened = useRef("");
  useEffect(() => {
    let timer: ReturnType<typeof setTimeout>;
    let version = 0;
    async function refresh() {
      const request = ++version;
      clearTimeout(timer);
      if (document.hidden) { setTrip(null); return; }
      const token = tripToken(window.location.hash);
      if (!token) {
        setTrip(null);
        setMessage("Liên kết không hợp lệ.");
        return;
      }
      const first = opened.current !== token;
      if (first) { setTrip(null); setMessage("Đang kiểm tra liên kết…"); }
      const { data, error } = await supabaseBrowserClient.rpc("shared_ride", {
        p_token: token, p_open: first,
      }).abortSignal(AbortSignal.timeout(10000));
      if (request !== version) return;
      const ride = data as Trip | null;
      if (!error && (!ride || !ride.expires || Date.parse(ride.expires) <= Date.now())) {
        setTrip(null);
        setMessage("Chuyến đã kết thúc hoặc liên kết không còn hiệu lực.");
        return;
      }
      if (!error) opened.current = token;
      setTrip(error ? null : ride);
      setMessage("Mất kết nối. Đang thử lại…");
      timer = setTimeout(refresh, 12000);
    }
    void refresh();
    window.addEventListener("hashchange", refresh);
    document.addEventListener("visibilitychange", refresh);
    return () => {
      version++;
      clearTimeout(timer);
      window.removeEventListener("hashchange", refresh);
      document.removeEventListener("visibilitychange", refresh);
    };
  }, []);
  useEffect(() => {
    if (!trip?.expires) return;
    const timer = setTimeout(() => {
      setTrip(null);
      setMessage("Liên kết đã hết hạn.");
    }, Math.max(0, Date.parse(trip.expires) - Date.now()));
    return () => clearTimeout(timer);
  }, [trip]);
  return (
    <main className="mx-auto max-w-xl space-y-5 px-5 py-10">
      <header>
        <p className="text-sm font-semibold text-teal-800">UTH Connect · Đi chung xe</p>
        <h1 className="mt-2 text-2xl font-semibold">Theo dõi chuyến đi</h1>
      </header>
      {trip ? (
        <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-5">
          <Preview ride={trip} />
          {trip.location ? <Position fix={trip.location} /> : <p>Không có vị trí mới được chia sẻ.</p>}
          {trip.location && trip.estimate != null && (
            <p className="text-sm">Còn khoảng {trip.estimate.distance} km theo đường thẳng · Ước tính {trip.estimate.minutes} phút ở 20 km/h.</p>
          )}
          <p className="text-sm text-slate-600">Liên kết hết hạn lúc {time(trip.expires)} hoặc khi kết thúc lượt đi.</p>
        </section>
      ) : <p role="status">{message}</p>}
      <p className="text-sm text-slate-600">Chỉ người được tin cậy mới nên xem. Vui lòng giữ riêng liên kết này.</p>
    </main>
  );
}
