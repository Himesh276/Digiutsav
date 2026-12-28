"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { CalendarDays, CheckCircle2, Heart, Plus, FileText, XCircle, AlertCircle } from "lucide-react";
import { api } from "@/lib/api";
import { useAuthUser } from "@/lib/use-auth-user";
import { formatDate, formatDateTime } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";
import type { Booking, Category, VendorSummary } from "@/types/api";

export default function CustomerPortalPage() {
  const qc = useQueryClient();
  const { user, ready } = useAuthUser();
  const [tab, setTab] = useState<"bookings" | "events" | "quotations" | "shortlist">("bookings");
  const [msg, setMsg] = useState<{ kind: "ok" | "err"; text: string } | null>(null);

  const [evTitle, setEvTitle] = useState("");
  const [evCity, setEvCity] = useState("Hyderabad");
  const [evStart, setEvStart] = useState(() => new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10));
  const [evGuests, setEvGuests] = useState("300");

  const [briefTitle, setBriefTitle] = useState("");
  const [briefCat, setBriefCat] = useState("");
  const [briefReq, setBriefReq] = useState("");

  const bookingsQ = useQuery({
    queryKey: ["my-bookings"],
    enabled: Boolean(user),
    queryFn: () => api.get<Booking[]>("/bookings/mine"),
  });

  const eventsQ = useQuery({
    queryKey: ["my-events"],
    enabled: Boolean(user),
    queryFn: () =>
      api.get<Array<{ id: string; title: string; eventType: string; city: string; startDate: string; endDate: string; guestCount: number; status: string }>>("/events"),
  });

  const shortlistQ = useQuery({
    queryKey: ["my-shortlist"],
    enabled: Boolean(user),
    queryFn: () => api.get<VendorSummary[]>("/customer/shortlist"),
  });

  const quotesQ = useQuery({
    queryKey: ["my-quotes"],
    enabled: Boolean(user),
    queryFn: () =>
      api.get<Array<{ id: string; title: string; categoryName: string; city: string; eventDate: string; status: string; reverseBrief: boolean; responses: Array<{ id: string; vendorName: string; scopeSummary: string }> }>>("/quotations/mine"),
  });

  const catsQ = useQuery({
    queryKey: ["categories"],
    queryFn: () => api.get<Category[]>("/categories"),
  });

  const cancelMut = useMutation({
    mutationFn: (id: string) => api.post(`/bookings/${id}/cancel`, { reason: "Customer cancelled via portal" }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Booking hold cancelled and capacity restored in real time." });
      qc.invalidateQueries({ queryKey: ["my-bookings"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not cancel booking." }),
  });

  const createEventMut = useMutation({
    mutationFn: () =>
      api.post("/events", {
        title: evTitle,
        eventType: "Wedding",
        city: evCity,
        startDate: evStart,
        endDate: evStart,
        guestCount: Math.max(1, Number(evGuests) || 100),
        totalBudgetPaise: 0,
        plannerManaged: false,
      }),
    onSuccess: () => {
      setEvTitle("");
      setMsg({ kind: "ok", text: "Event workspace created!" });
      qc.invalidateQueries({ queryKey: ["my-events"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not create event." }),
  });

  const createBriefMut = useMutation({
    mutationFn: () =>
      api.post("/quotations", {
        categoryId: briefCat || catsQ.data?.[0]?.id,
        title: briefTitle,
        city: evCity,
        eventDate: evStart,
        guestCount: Math.max(1, Number(evGuests) || 100),
        requirements: briefReq,
        reverseBrief: true,
      }),
    onSuccess: () => {
      setBriefTitle("");
      setBriefReq("");
      setMsg({ kind: "ok", text: "Reverse marketplace event brief published to eligible vendors!" });
      qc.invalidateQueries({ queryKey: ["my-quotes"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not publish brief." }),
  });

  if (!ready) {
    return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-[#5f5966]">Loading portal…</div>;
  }

  if (!user) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-20 text-center">
        <div className="card-elevated p-10">
          <h1 className="font-display text-3xl font-semibold">Customer Planning Portal</h1>
          <p className="mt-2 text-sm text-[#5f5966]">Sign in to view your date holds, event timelines, quotation requests, and shortlists.</p>
          <Link href="/auth/login" className="btn-primary mt-6 inline-block px-6 py-2.5 text-sm">Sign in to continue</Link>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-[#c2621a]">Customer Portal</p>
          <h1 className="font-display mt-1 text-3xl font-semibold">Welcome, {user.fullName}</h1>
        </div>
        <Link href="/search" className="btn-primary px-4 py-2 text-sm">Explore available services</Link>
      </div>

      {msg && (
        <div
          className={`mt-4 flex items-center justify-between rounded-xl border px-4 py-3 text-sm ${
            msg.kind === "ok"
              ? "border-emerald-200 bg-emerald-50 text-emerald-900"
              : "border-rose-200 bg-rose-50 text-rose-800"
          }`}
        >
          <span className="inline-flex items-center gap-2">
            {msg.kind === "ok" ? <CheckCircle2 className="h-4 w-4" /> : <AlertCircle className="h-4 w-4" />}
            {msg.text}
          </span>
          <button onClick={() => setMsg(null)} className="text-xs font-semibold underline">Dismiss</button>
        </div>
      )}

      <div className="mt-6 flex flex-wrap gap-2 border-b border-[#e8e1d5] pb-3">
        {(
          [
            ["bookings", "Date Holds & Bookings"],
            ["events", "Event Workspaces"],
            ["quotations", "Quotes & Event Briefs"],
            ["shortlist", "Shortlist"],
          ] as const
        ).map(([k, label]) => (
          <button
            key={k}
            onClick={() => setTab(k)}
            className={`rounded-xl px-4 py-2 text-sm font-semibold transition-colors ${
              tab === k ? "bg-[#18151c] text-white" : "text-[#5f5966] hover:bg-[#f4efe6]"
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === "bookings" && (
        <div className="mt-6 space-y-4">
          <div className="rounded-xl border border-[#e8e1d5] bg-[#f7f3ec] p-3.5 text-xs text-[#5f5966]">
            Online payments are not enabled yet. Pricing and final confirmation are handled directly with vendors via quotations.
          </div>
          {(bookingsQ.data ?? []).length === 0 ? (
            <div className="card-elevated p-10 text-center text-sm text-[#5f5966]">
              No booking holds yet. <Link href="/search" className="font-semibold text-[#c2621a] underline">Explore available vendors</Link>.
            </div>
          ) : (
            bookingsQ.data?.map((b) => (
              <div key={b.id} className="card-elevated flex flex-wrap items-center justify-between gap-4 p-5">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-xs font-bold text-[#6f6876]">{b.bookingReference}</span>
                    <StatusBadge status={b.status} />
                  </div>
                  <h3 className="font-display mt-1 text-xl font-semibold">{b.vendorName}</h3>
                  <p className="text-sm text-[#5f5966]">
                    {b.resourceName} · {formatDateTime(b.startAt)} ({b.slotLabel || "Custom"})
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  {["TEMPORARILY_HELD", "CONFIRMED"].includes(b.status) && (
                    <button onClick={() => cancelMut.mutate(b.id)} disabled={cancelMut.isPending} className="btn-secondary inline-flex items-center gap-1 px-3 py-1.5 text-xs text-rose-700">
                      <XCircle className="h-3.5 w-3.5" /> Release / Cancel
                    </button>
                  )}
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {tab === "events" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-3">
          <div className="card-elevated h-fit p-5">
            <h3 className="font-display text-xl font-semibold inline-flex items-center gap-2"><Plus className="h-4 w-4 text-[#c2621a]" /> New Event Workspace</h3>
            <div className="mt-4 space-y-3">
              <input value={evTitle} onChange={(e) => setEvTitle(e.target.value)} placeholder="e.g. Karthik & Divya Wedding" className="input-field" />
              <input value={evCity} onChange={(e) => setEvCity(e.target.value)} placeholder="City" className="input-field" />
              <input type="date" value={evStart} onChange={(e) => setEvStart(e.target.value)} className="input-field" />
              <input type="number" min={1} value={evGuests} onChange={(e) => setEvGuests(e.target.value)} placeholder="Estimated guests" className="input-field" />
              <button onClick={() => createEventMut.mutate()} disabled={!evTitle || createEventMut.isPending} className="btn-primary w-full py-2 text-sm">
                Create Workspace
              </button>
            </div>
          </div>

          <div className="space-y-4 lg:col-span-2">
            {(eventsQ.data ?? []).map((ev) => (
              <div key={ev.id} className="card-elevated p-5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-2">
                      <CalendarDays className="h-4 w-4 text-[#c2621a]" />
                      <h3 className="font-display text-xl font-semibold">{ev.title}</h3>
                    </div>
                    <p className="mt-1 text-sm text-[#5f5966]">{ev.eventType} · {ev.city} · {formatDate(ev.startDate)} · {ev.guestCount} guests</p>
                  </div>
                  <StatusBadge status={ev.status} />
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === "quotations" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-3">
          <div className="card-elevated h-fit p-5">
            <h3 className="font-display text-xl font-semibold inline-flex items-center gap-2"><FileText className="h-4 w-4 text-[#c2621a]" /> Reverse Event Brief</h3>
            <p className="mt-1 text-xs text-[#5f5966]">Send one brief to receive custom scope proposals from matching vendors.</p>
            <div className="mt-4 space-y-3">
              <input value={briefTitle} onChange={(e) => setBriefTitle(e.target.value)} placeholder="Brief title" className="input-field" />
              <select value={briefCat || catsQ.data?.[0]?.id || ""} onChange={(e) => setBriefCat(e.target.value)} className="input-field">
                {(catsQ.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
              <textarea rows={3} value={briefReq} onChange={(e) => setBriefReq(e.target.value)} placeholder="Describe dates, menus, setups, requirements…" className="input-field" />
              <button onClick={() => createBriefMut.mutate()} disabled={!briefTitle || !briefReq || createBriefMut.isPending} className="btn-primary w-full py-2 text-sm">
                Publish Brief
              </button>
            </div>
          </div>
          <div className="space-y-4 lg:col-span-2">
            {(quotesQ.data ?? []).length === 0 ? (
              <div className="card-elevated p-8 text-center text-sm text-[#5f5966]">No quotation requests yet.</div>
            ) : (
              quotesQ.data?.map((q) => (
                <div key={q.id} className="card-elevated p-5">
                  <div className="flex items-center justify-between gap-2">
                    <div>
                      <h3 className="font-semibold text-[#18151c]">{q.title}</h3>
                      <p className="text-xs text-[#5f5966]">{q.categoryName} · {q.city} · {formatDate(q.eventDate)} {q.reverseBrief ? "· Reverse Brief" : ""}</p>
                    </div>
                    <StatusBadge status={q.status} />
                  </div>
                  {q.responses.length > 0 && (
                    <div className="mt-3 space-y-2 border-t border-[#efe9df] pt-3">
                      {q.responses.map((r) => (
                        <div key={r.id} className="rounded-lg bg-[#f7f3ec] p-3 text-xs">
                          <p className="font-semibold">{r.vendorName}</p>
                          <p className="text-[#5f5966]">{r.scopeSummary}</p>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {tab === "shortlist" && (
        <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {(shortlistQ.data ?? []).length === 0 ? (
            <div className="card-elevated col-span-full p-10 text-center text-sm text-[#5f5966]">
              <Heart className="mx-auto mb-2 h-6 w-6 text-[#c2621a]" /> No shortlisted vendors yet.
            </div>
          ) : (
            shortlistQ.data?.map((v) => (
              <Link key={v.id} href={`/vendors/${v.slug}`} className="card-elevated p-4 hover:border-[#c2621a]">
                <p className="text-xs font-semibold text-[#c2621a]">{v.categoryName}</p>
                <p className="font-display mt-1 text-lg font-semibold">{v.businessName}</p>
                <p className="mt-1 text-xs text-[#5f5966]">{v.city} · Pricing on request</p>
              </Link>
            ))
          )}
        </div>
      )}
    </div>
  );
}
