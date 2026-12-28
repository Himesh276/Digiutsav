"use client";

import Link from "next/link";
import { Briefcase, CalendarDays } from "lucide-react";
import { api } from "@/lib/api";
import { useAuthUser } from "@/lib/use-auth-user";
import { formatDate } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";

import { useQuery } from "@tanstack/react-query";

export default function PlannerPortalPage() {
  const { user, ready } = useAuthUser();
  const allowed = Boolean(user?.roles.some((r) => r === "ROLE_PLANNER" || r === "ROLE_ADMIN"));

  const eventsQ = useQuery({
    queryKey: ["planner-events"],
    enabled: allowed,
    queryFn: () =>
      api.get<Array<{ id: string; title: string; event_type: string; city: string; start_date: string; guest_count: number; status: string; client_name?: string; client_phone?: string }>>("/planner/events"),
  });

  if (!ready) {
    return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-[#5f5966]">Loading planner portal…</div>;
  }

  if (!allowed) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-20 text-center">
        <div className="card-elevated p-10">
          <Briefcase className="mx-auto h-10 w-10 text-[#c2621a]" />
          <h1 className="font-display mt-3 text-3xl font-semibold">Professional Event Planner Portal</h1>
          <p className="mt-2 text-sm text-[#5f5966]">Manage multiple client weddings, corporate summits &amp; live vendor sourcing.</p>
          <Link href="/auth/login" className="btn-primary mt-6 inline-block px-6 py-2.5 text-sm">Sign in as Planner</Link>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      <div className="bg-motion-hero relative overflow-hidden rounded-3xl border border-[#2c2533] p-6 text-white shadow-xl sm:p-8">
        <div className="bg-arch-grid pointer-events-none absolute inset-0 opacity-55" />
        <div className="relative flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#f0a569]">Planner Workspace</p>
            <h1 className="font-display mt-1 text-3xl font-semibold text-white">Multi-Client Event Portfolio</h1>
            <p className="mt-1 text-xs text-[#cfc6d6]">Coordinate client weddings, summits &amp; live vendor sourcing across dates.</p>
          </div>
          <Link href="/search" className="btn-primary inline-flex items-center px-4 py-2 text-sm">Source Available Vendors</Link>
        </div>
      </div>

      <div className="mt-6 grid gap-4 md:grid-cols-2">
        {(eventsQ.data ?? []).length === 0 ? (
          <div className="card-elevated col-span-full p-10 text-center text-sm text-[#5f5966]">No client events yet.</div>
        ) : (
          eventsQ.data?.map((e) => (
            <div key={e.id} className="card-elevated p-6">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="text-xs font-semibold text-[#0f5c4d]">{e.client_name || "Direct Client"}</p>
                  <h3 className="font-display mt-1 text-2xl font-semibold">{e.title}</h3>
                </div>
                <StatusBadge status={e.status} />
              </div>
              <p className="mt-2 inline-flex items-center gap-1.5 text-sm text-[#5f5966]">
                <CalendarDays className="h-4 w-4 text-[#c2621a]" /> {e.event_type} · {e.city} · {formatDate(e.start_date)} · {e.guest_count} guests
              </p>
            </div>
          ))
        )}
      </div>
    </div>
  );
}
