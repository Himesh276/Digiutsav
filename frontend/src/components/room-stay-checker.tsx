"use client";

import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { BedDouble, CheckCircle2, AlertTriangle } from "lucide-react";
import { api } from "@/lib/api";
import type { StayAvailability } from "@/types/api";

/**
 * Nightly Room Stock Checker (feature 3A.06).
 * Checkout date is excluded; reports the limiting night and exact free units.
 */
export function RoomStayChecker({ resourceId }: { resourceId: string }) {
  const today = new Date();
  const in30 = new Date(today.getTime() + 30 * 86400000).toISOString().slice(0, 10);
  const in32 = new Date(today.getTime() + 32 * 86400000).toISOString().slice(0, 10);

  const [checkIn, setCheckIn] = useState(in30);
  const [checkOut, setCheckOut] = useState(in32);
  const [rooms, setRooms] = useState(2);

  const valid = Boolean(resourceId && checkIn && checkOut && checkOut > checkIn);

  const stayQ = useQuery({
    queryKey: ["room-stay", resourceId, checkIn, checkOut, rooms],
    enabled: valid,
    queryFn: () =>
      api.get<StayAvailability>(
        `/availability/rooms/stay?resourceId=${resourceId}&checkIn=${checkIn}&checkOut=${checkOut}&rooms=${Math.max(1, rooms)}`
      ),
  });

  return (
    <div className="rounded-2xl border border-[#e6decb] bg-[#fdfcfa] p-4 sm:p-5">
      <div className="flex items-center gap-2 text-sm font-semibold text-[#141118]">
        <BedDouble className="h-4 w-4 text-[#c25c16]" /> Nightly Room Stock Checker
      </div>
      <p className="mt-1 text-xs text-[#5a5361]">
        Checkout morning is excluded automatically. Availability is bounded by the busiest night.
      </p>

      <div className="mt-3 grid gap-2.5 sm:grid-cols-3">
        <div>
          <label className="text-[10px] font-semibold uppercase tracking-wider text-[#6f6876]">Check-in</label>
          <input type="date" value={checkIn} onChange={(e) => setCheckIn(e.target.value)} className="input-field mt-1 text-xs" />
        </div>
        <div>
          <label className="text-[10px] font-semibold uppercase tracking-wider text-[#6f6876]">Check-out</label>
          <input type="date" value={checkOut} onChange={(e) => setCheckOut(e.target.value)} className="input-field mt-1 text-xs" />
        </div>
        <div>
          <label className="text-[10px] font-semibold uppercase tracking-wider text-[#6f6876]">Rooms</label>
          <input type="number" min={1} value={rooms} onChange={(e) => setRooms(Math.max(1, Number(e.target.value) || 1))} className="input-field mt-1 text-xs" />
        </div>
      </div>

      {!valid && (
        <p className="mt-3 text-xs text-rose-700">Check-out date must be after check-in date.</p>
      )}

      {stayQ.data && (
        <div className="mt-4 space-y-3">
          <div
            className={`flex flex-wrap items-center justify-between gap-2 rounded-xl border px-3.5 py-2.5 text-xs ${
              stayQ.data.available
                ? "border-emerald-200 bg-emerald-50 text-emerald-900"
                : "border-rose-200 bg-rose-50 text-rose-800"
            }`}
          >
            <span className="inline-flex items-center gap-1.5 font-semibold">
              {stayQ.data.available ? <CheckCircle2 className="h-4 w-4" /> : <AlertTriangle className="h-4 w-4" />}
              {stayQ.data.available
                ? `${stayQ.data.requestedRooms} room(s) available for all ${stayQ.data.nights} night(s)`
                : `Insufficient stock — only ${stayQ.data.minAvailableAcrossStay} free on ${stayQ.data.limitingNight}`}
            </span>
            <span className="font-mono text-[10px]">rev #{stayQ.data.revision}</span>
          </div>

          <div className="grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3">
            {stayQ.data.nightlyBreakdown.map((n) => {
              const pct = n.totalStock > 0 ? Math.round((n.freeUnits / n.totalStock) * 100) : 0;
              return (
                <div key={n.night} className="rounded-lg border border-[#e6decb] bg-white p-2.5 text-xs">
                  <div className="flex justify-between font-medium">
                    <span>{n.night}</span>
                    <span className={n.freeUnits < rooms ? "font-bold text-rose-700" : "font-bold text-[#0d5a4b]"}>
                      {n.freeUnits}/{n.totalStock} free
                    </span>
                  </div>
                  <div className="mt-1.5 h-1.5 w-full overflow-hidden rounded-full bg-[#f1ebdf]">
                    <div
                      className={`h-full rounded-full ${n.freeUnits < rooms ? "bg-rose-500" : "bg-[#0d5a4b]"}`}
                      style={{ width: `${pct}%` }}
                    />
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
