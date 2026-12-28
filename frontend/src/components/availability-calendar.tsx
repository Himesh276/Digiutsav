"use client";

import { useMemo, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { ChevronLeft, ChevronRight, Clock, ShieldCheck } from "lucide-react";
import { api } from "@/lib/api";
import type { PublicResourceProjection } from "@/types/api";

function toIsoDay(y: number, m: number, d: number) {
  return `${y}-${String(m + 1).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
}

/**
 * Interactive visual month availability calendar (features 3B.01 & 4.09).
 * Wired directly to the privacy-safe public projection endpoint — ZERO customer data exposed.
 */
export function AvailabilityCalendar({
  resourceId,
  selectedDate,
  onSelectDate,
}: {
  resourceId: string;
  selectedDate?: string;
  onSelectDate?: (isoDate: string) => void;
}) {
  const now = new Date();
  const [cursor, setCursor] = useState({ year: now.getFullYear(), month: now.getMonth() });

  const { fromIso, toIso, monthLabel, leadingEmpty, daysInMonth } = useMemo(() => {
    const first = new Date(Date.UTC(cursor.year, cursor.month, 1));
    const last = new Date(Date.UTC(cursor.year, cursor.month + 1, 0, 23, 59, 59));
    const label = new Date(cursor.year, cursor.month, 1).toLocaleString("en-IN", {
      month: "long",
      year: "numeric",
    });
    const dow = new Date(cursor.year, cursor.month, 1).getDay(); // 0=Sun
    const lead = (dow + 6) % 7; // Monday start
    const total = new Date(cursor.year, cursor.month + 1, 0).getDate();
    return {
      fromIso: first.toISOString(),
      toIso: last.toISOString(),
      monthLabel: label,
      leadingEmpty: lead,
      daysInMonth: total,
    };
  }, [cursor]);

  const projQ = useQuery({
    queryKey: ["public-cal", resourceId, fromIso, toIso],
    enabled: Boolean(resourceId),
    queryFn: () =>
      api.get<PublicResourceProjection>(
        `/availability/public-calendar/${resourceId}?from=${encodeURIComponent(fromIso)}&to=${encodeURIComponent(toIso)}`
      ),
  });

  const dayStatus = (isoDate: string): { status: "FREE" | "HELD" | "BOOKED"; used: number } => {
    const slots = projQ.data?.occupiedSlots ?? [];
    const dayStart = new Date(`${isoDate}T00:00:00Z`).getTime();
    const dayEnd = new Date(`${isoDate}T23:59:59Z`).getTime();
    let used = 0;
    let hasHeld = false;
    let hasConfirmed = false;
    for (const s of slots) {
      const sStart = new Date(s.startAt).getTime();
      const sEnd = new Date(s.endAt).getTime();
      if (sStart < dayEnd && sEnd > dayStart) {
        used += s.quantity || 1;
        if (s.status === "HELD") hasHeld = true;
        else hasConfirmed = true;
      }
    }
    const cap = projQ.data?.totalCapacity ?? 1;
    const excl = projQ.data?.exclusive ?? true;
    if (hasConfirmed && (excl || used >= cap)) return { status: "BOOKED", used };
    if (hasHeld || used > 0) return { status: "HELD", used };
    return { status: "FREE", used: 0 };
  };

  const todayIso = now.toISOString().slice(0, 10);

  const shiftMonth = (delta: number) => {
    const next = new Date(cursor.year, cursor.month + delta, 1);
    setCursor({ year: next.getFullYear(), month: next.getMonth() });
  };

  return (
    <div className="rounded-2xl border border-[#e6decb] bg-[#fdfcfa] p-4 sm:p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="text-[11px] font-semibold uppercase tracking-widest text-[#0d5a4b]">
            Live Public Calendar
          </p>
          <h3 className="font-display text-lg font-semibold text-[#141118]">{monthLabel}</h3>
        </div>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => shiftMonth(-1)}
            className="btn-secondary flex h-9 w-9 items-center justify-center p-0"
            aria-label="Previous month"
          >
            <ChevronLeft className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={() => shiftMonth(1)}
            className="btn-secondary flex h-9 w-9 items-center justify-center p-0"
            aria-label="Next month"
          >
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>
      </div>

      {projQ.data && (
        <div className="mt-2 flex flex-wrap items-center gap-3 text-[11px] text-[#5a5361]">
          <span className="inline-flex items-center gap-1 font-medium text-[#0d5a4b]">
            <ShieldCheck className="h-3.5 w-3.5" /> rev #{projQ.data.revision}
          </span>
          <span className="inline-flex items-center gap-1">
            <Clock className="h-3.5 w-3.5 text-[#c25c16]" />
            {projQ.data.staleCalendar
              ? "Older than 72h — reconfirm advised"
              : "Freshly verified"}
          </span>
        </div>
      )}

      <div className="mt-4 grid grid-cols-7 gap-1.5 text-center text-[10px] font-semibold uppercase tracking-wider text-[#6f6876]">
        {["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"].map((d) => (
          <span key={d} className="py-1">{d}</span>
        ))}
      </div>

      {projQ.isLoading ? (
        <div className="mt-2 grid grid-cols-7 gap-1.5">
          {Array.from({ length: 28 }).map((_, i) => (
            <div key={i} className="h-10 animate-pulse rounded-lg bg-[#f2ece0]" />
          ))}
        </div>
      ) : (
        <div className="mt-1 grid grid-cols-7 gap-1.5">
          {Array.from({ length: leadingEmpty }).map((_, i) => (
            <div key={`e-${i}`} />
          ))}
          {Array.from({ length: daysInMonth }).map((_, idx) => {
            const d = idx + 1;
            const iso = toIsoDay(cursor.year, cursor.month, d);
            const info = dayStatus(iso);
            const isPast = iso < todayIso;
            const isSelected = iso === selectedDate;
            const base =
              info.status === "BOOKED"
                ? "border-rose-200 bg-rose-50 text-rose-800"
                : info.status === "HELD"
                ? "border-amber-200 bg-amber-50 text-amber-900"
                : "border-emerald-200/70 bg-emerald-50/50 text-[#141118] hover:border-[#0d5a4b]";

            return (
              <button
                key={iso}
                type="button"
                disabled={isPast && !onSelectDate}
                onClick={() => onSelectDate?.(iso)}
                title={`${iso} — ${info.status === "FREE" ? "Open" : info.status === "HELD" ? `Held / Partial (${info.used})` : "Booked / Blocked"}`}
                className={`flex h-10 flex-col items-center justify-center rounded-lg border text-xs font-semibold transition ${base} ${
                  isPast ? "opacity-45" : ""
                } ${isSelected ? "ring-2 ring-[#c25c16] ring-offset-1" : ""}`}
              >
                <span>{d}</span>
                {info.status !== "FREE" && (
                  <span
                    className={`mt-0.5 h-1.5 w-1.5 rounded-full ${
                      info.status === "BOOKED" ? "bg-rose-500" : "bg-amber-500"
                    }`}
                  />
                )}
              </button>
            );
          })}
        </div>
      )}

      <div className="mt-4 flex flex-wrap items-center gap-4 border-t border-[#efe9df] pt-3 text-[11px] text-[#5a5361]">
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2.5 w-2.5 rounded-full border border-emerald-300 bg-emerald-100" /> Open
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2.5 w-2.5 rounded-full bg-amber-500" /> Held / Partial
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2.5 w-2.5 rounded-full bg-rose-500" /> Reserved / Blocked
        </span>
      </div>
    </div>
  );
}
