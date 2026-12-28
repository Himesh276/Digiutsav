"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import {
  Search,
  CalendarDays,
  MapPin,
  Users,
  ShieldCheck,
  Clock,
  FileText,
  ArrowRight,
  CheckCircle2,
  Building2,
  Lock,
  Layers,
  Briefcase,
  Store,
  Calendar,
} from "lucide-react";
import { api } from "@/lib/api";
import { VendorCard } from "@/components/vendor-card";
import { HeroArtifact } from "@/components/ui/hero-artifact";
import { TiltCard } from "@/components/ui/tilt-card";
import { Reveal } from "@/components/ui/reveal";
import type { Category, VendorSummary } from "@/types/api";

export default function HomePage() {
  const router = useRouter();
  const [query, setQuery] = useState("");
  const [city, setCity] = useState("");
  const [eventDate, setEventDate] = useState("");
  const [guests, setGuests] = useState("");

  const categoriesQ = useQuery({
    queryKey: ["categories"],
    queryFn: () => api.get<Category[]>("/categories"),
  });

  const featuredQ = useQuery({
    queryKey: ["discovery-home"],
    queryFn: () =>
      api.get<{ results: VendorSummary[]; totalMatching: number; availableCities: string[] }>(
        "/discovery/search?limit=6"
      ),
  });

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    const params = new URLSearchParams();
    if (query.trim()) params.set("q", query.trim());
    if (city.trim()) params.set("city", city.trim());
    if (eventDate) params.set("date", eventDate);
    if (guests) params.set("minGuests", guests);
    router.push(`/search?${params.toString()}`);
  };

  return (
    <div>
      {/* Architectural Motion-Gradient Hero with 3D Floating Artifact */}
      <section className="bg-motion-hero relative overflow-hidden border-b border-[#2b2431] text-white">
        <div className="bg-arch-grid pointer-events-none absolute inset-0" />
        <img
          src="https://images.unsplash.com/photo-1519167758481-83f550bb49b3?auto=format&fit=crop&w=1800&q=80"
          alt="Event venue atmosphere"
          className="pointer-events-none absolute inset-0 h-full w-full object-cover opacity-[0.16] mix-blend-luminosity"
        />
        <div className="animate-orb pointer-events-none absolute -left-24 top-16 h-80 w-80 rounded-full bg-[#c25c16]/25 blur-[110px]" />
        <div className="animate-orb pointer-events-none absolute -right-24 bottom-8 h-96 w-96 rounded-full bg-[#0d5a4b]/30 blur-[120px]" />
        <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-[#141118]/90 via-transparent to-[#141118]/35" />

        <div className="relative mx-auto max-w-7xl px-4 pb-16 pt-16 sm:px-6 lg:px-8 lg:pb-24 lg:pt-20">
          <div className="grid items-center gap-10 lg:grid-cols-12">
            <div className="lg:col-span-7">
              <span className="shimmer-bar inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/[0.08] px-3.5 py-1.5 text-xs font-semibold tracking-wide text-[#f4d7b7] backdrop-blur-md">
                <CheckCircle2 className="h-3.5 w-3.5 text-emerald-400" />
                Live Resource Availability · Zero Double-Booking
              </span>
              <h1 className="font-display mt-5 text-4xl font-semibold leading-[1.08] tracking-tight sm:text-5xl lg:text-[3.55rem]">
                Every venue, feast &amp; crew —{" "}
                <span className="text-gradient-warm">verified in real time.</span>
              </h1>
              <p className="mt-5 max-w-2xl text-base leading-relaxed text-[#dbd3e0] sm:text-lg">
                Compare function halls, catering, photography, rooms &amp; tent houses in one trusted workspace. Inspect live calendars, hold dates atomically, and receive versioned itemized quotes directly from verified vendors.
              </p>

              {/* Trust Pillars */}
              <div className="mt-7 flex flex-wrap gap-x-6 gap-y-2.5 text-xs font-medium text-[#e4dce9]">
                <span className="inline-flex items-center gap-2">
                  <Lock className="h-4 w-4 text-emerald-400" />
                  PostgreSQL exclusion-locked ledger
                </span>
                <span className="inline-flex items-center gap-2">
                  <Clock className="h-4 w-4 text-amber-300" />
                  15-min holds with automatic expiry
                </span>
                <span className="inline-flex items-center gap-2">
                  <FileText className="h-4 w-4 text-amber-300" />
                  Itemized quotes · no hidden fees
                </span>
              </div>
            </div>

            <div className="lg:col-span-5">
              <HeroArtifact />
            </div>
          </div>

          {/* Floating Tactile Search Bar */}
          <form
            onSubmit={handleSearch}
            className="glass-light mt-10 grid gap-2.5 rounded-2xl p-2.5 text-[#141118] sm:grid-cols-2 lg:grid-cols-5"
          >
            <label className="flex items-center gap-2.5 rounded-xl border border-transparent bg-[#f6f2ea] px-3.5 py-2.5 transition focus-within:border-[#c25c16]/40 focus-within:bg-white">
              <Search className="h-4 w-4 shrink-0 text-[#c25c16]" />
              <input
                type="text"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Hall, caterer, photographer…"
                className="w-full bg-transparent text-sm outline-none placeholder:text-[#7a7380]"
              />
            </label>
            <label className="flex items-center gap-2.5 rounded-xl border border-transparent bg-[#f6f2ea] px-3.5 py-2.5 transition focus-within:border-[#c25c16]/40 focus-within:bg-white">
              <MapPin className="h-4 w-4 shrink-0 text-[#c25c16]" />
              <select
                value={city}
                onChange={(e) => setCity(e.target.value)}
                className="w-full bg-transparent text-sm outline-none"
              >
                <option value="">All cities</option>
                {(featuredQ.data?.availableCities ?? ["Hyderabad", "Vijayawada", "Visakhapatnam"]).map((c) => (
                  <option key={c} value={c}>{c}</option>
                ))}
              </select>
            </label>
            <label className="flex items-center gap-2.5 rounded-xl border border-transparent bg-[#f6f2ea] px-3.5 py-2.5 transition focus-within:border-[#c25c16]/40 focus-within:bg-white">
              <CalendarDays className="h-4 w-4 shrink-0 text-[#c25c16]" />
              <input
                type="date"
                value={eventDate}
                onChange={(e) => setEventDate(e.target.value)}
                className="w-full bg-transparent text-sm outline-none"
              />
            </label>
            <label className="flex items-center gap-2.5 rounded-xl border border-transparent bg-[#f6f2ea] px-3.5 py-2.5 transition focus-within:border-[#c25c16]/40 focus-within:bg-white">
              <Users className="h-4 w-4 shrink-0 text-[#c25c16]" />
              <input
                type="number"
                min={1}
                value={guests}
                onChange={(e) => setGuests(e.target.value)}
                placeholder="Guests (e.g. 500)"
                className="w-full bg-transparent text-sm outline-none placeholder:text-[#7a7380]"
              />
            </label>
            <button type="submit" className="btn-primary flex items-center justify-center gap-2 px-5 py-3 text-sm sm:col-span-2 lg:col-span-1">
              Check Availability
              <ArrowRight className="h-4 w-4" />
            </button>
          </form>
        </div>
      </section>

      {/* Event Types Strip */}
      <Reveal className="mx-auto max-w-7xl px-4 pt-14 sm:px-6 lg:px-8">
        <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#0d5a4b]">
          Every Celebration Covered
        </p>
        <h2 className="font-display mt-1 text-3xl font-semibold text-[#141118]">
          Plan any social or corporate gathering
        </h2>
        <div className="mt-5 flex flex-wrap gap-2">
          {[
            "Weddings",
            "Engagements",
            "Receptions",
            "Birthdays",
            "Anniversaries",
            "Housewarmings",
            "Religious Ceremonies",
            "Corporate Events",
            "College Fests",
            "Conferences",
            "Private Celebrations",
          ].map((ev) => (
            <Link
              key={ev}
              href={`/search?q=${encodeURIComponent(ev.split(" ")[0])}`}
              className="rounded-full border border-[#e6decb] bg-white px-4 py-2 text-xs font-semibold text-[#3b3542] shadow-xs transition hover:-translate-y-0.5 hover:border-[#c25c16] hover:bg-[#fdf2e8] hover:text-[#c25c16]"
            >
              {ev}
            </Link>
          ))}
        </div>
      </Reveal>

      {/* Dynamic Service Categories with 3D Tactile Cards */}
      <Reveal delayMs={60} className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#c25c16]">
              Dynamic Category Engine
            </p>
            <h2 className="font-display mt-1 text-3xl font-semibold text-[#141118]">
              Explore every event essential
            </h2>
          </div>
          <Link href="/search" className="text-sm font-semibold text-[#c25c16] hover:underline">
            Browse all services →
          </Link>
        </div>

        <div className="mt-8 grid grid-cols-2 gap-3.5 sm:grid-cols-3 lg:grid-cols-6">
          {categoriesQ.isLoading
            ? Array.from({ length: 12 }).map((_, i) => (
                <div key={i} className="h-24 animate-pulse rounded-2xl border border-[#e6decb] bg-[#f2ece0]" />
              ))
            : (categoriesQ.data ?? []).slice(0, 18).map((cat) => (
                <TiltCard key={cat.id} maxDeg={7} className="card-elevated">
                  <Link
                    href={`/search?category=${cat.slug}`}
                    className="flex h-full flex-col justify-between p-4 transition-colors hover:bg-[#fdf8f1]"
                  >
                    <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-[#fdf2e8] to-[#f8e4cf] text-[#c25c16]">
                      <Building2 className="h-4 w-4" />
                    </span>
                    <div className="mt-3">
                      <p className="text-sm font-semibold leading-snug text-[#141118]">{cat.name}</p>
                      {cat.nameTe && (
                        <p className="mt-0.5 truncate text-[11px] text-[#7a7380]">{cat.nameTe}</p>
                      )}
                    </div>
                  </Link>
                </TiltCard>
              ))}
        </div>
      </Reveal>

      {/* Featured Vendors */}
      <Reveal delayMs={60} className="mx-auto max-w-7xl px-4 py-4 sm:px-6 lg:px-8">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#0d5a4b]">
              Verified Demo Marketplace
            </p>
            <h2 className="font-display mt-1 text-3xl font-semibold text-[#141118]">
              Venues &amp; services ready for enquiries
            </h2>
          </div>
          <Link href="/search" className="btn-secondary inline-flex items-center px-4 py-2 text-sm">
            View full directory
          </Link>
        </div>

        <div className="mt-8 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {featuredQ.isLoading
            ? Array.from({ length: 3 }).map((_, i) => (
                <div key={i} className="h-96 animate-pulse rounded-2xl border border-[#e6decb] bg-[#f2ece0]" />
              ))
            : featuredQ.isError
            ? (
                <div className="card-elevated col-span-full p-8 text-center">
                  <p className="font-semibold text-[#141118]">Backend API not reachable</p>
                  <p className="mt-1 text-sm text-[#5a5361]">
                    Start the native stack with <code className="rounded bg-[#f4efe6] px-1.5 py-0.5 text-xs">npm.cmd run dev</code> to load live vendor listings.
                  </p>
                </div>
              )
            : (featuredQ.data?.results ?? []).map((v) => <VendorCard key={v.id} vendor={v} />)}
        </div>
      </Reveal>

      {/* How Reservations Work — Architectural 3-step Rail */}
      <Reveal className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8">
        <div className="bg-arch-grid-light card-elevated overflow-hidden p-8 lg:p-12">
          <div className="max-w-2xl">
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#c25c16]">
              Clear &amp; Direct Workflow
            </p>
            <h2 className="font-display mt-2 text-3xl font-semibold text-[#141118]">
              Built for zero double-bookings
            </h2>
            <p className="mt-2 text-sm leading-relaxed text-[#5a5361]">
              Online payment collection is intentionally deferred until payment-gateway onboarding completes. Today you verify real-time calendars, place atomic holds, and confirm itemized quotes directly with vendors.
            </p>
          </div>
          <div className="mt-8 grid gap-5 md:grid-cols-3">
            {[
              {
                num: "01",
                title: "Inspect live calendar & stock",
                body: "View privacy-safe monthly availability, seating layouts, and nightly room pools bounded by the busiest night.",
                color: "bg-[#c25c16]",
                Icon: CalendarDays,
              },
              {
                num: "02",
                title: "Receive versioned itemized quote",
                body: "Vendors issue line-by-line quotes in integer paise with explicit exclusions and TBD markers. New versions supersede old ones.",
                color: "bg-[#0d5a4b]",
                Icon: Layers,
              },
              {
                num: "03",
                title: "Hold & vendor-confirm",
                body: "Accept terms to place a time-limited hold. Vendors confirm or decline atomically with a permanent audit timeline.",
                color: "bg-[#141118]",
                Icon: ShieldCheck,
              },
            ].map(({ num, title, body, color, Icon }) => (
              <TiltCard key={num} maxDeg={4} className="rounded-2xl border border-[#e6decb] bg-white p-6">
                <div className="flex items-center justify-between">
                  <span className={`inline-flex h-9 w-9 items-center justify-center rounded-xl text-white ${color}`}>
                    <Icon className="h-4 w-4" />
                  </span>
                  <span className="font-mono text-xs font-bold text-[#9c93a3]">{num}</span>
                </div>
                <h3 className="mt-4 text-base font-semibold text-[#141118]">{title}</h3>
                <p className="mt-1.5 text-sm leading-relaxed text-[#5a5361]">{body}</p>
              </TiltCard>
            ))}
          </div>
        </div>
      </Reveal>

      {/* Portal Showcase Cards */}
      <Reveal className="mx-auto max-w-7xl px-4 pb-8 sm:px-6 lg:px-8">
        <div className="grid gap-6 md:grid-cols-3">
          <TiltCard maxDeg={5} className="card-elevated flex flex-col p-7">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#fdf2e8] text-[#c25c16]">
              <Calendar className="h-5 w-5" />
            </span>
            <p className="mt-4 text-[11px] font-semibold uppercase tracking-[0.14em] text-[#c25c16]">For Families</p>
            <h3 className="font-display mt-1 text-2xl font-semibold">Plan every ceremony together</h3>
            <p className="mt-2 flex-1 text-sm text-[#5a5361]">
              Multi-day workspaces, enquiry conversations, itemized quotes, reservations timeline, and support cases.
            </p>
            <Link href="/customer" className="btn-secondary mt-5 inline-flex w-fit items-center gap-2 px-4 py-2 text-sm">
              Customer Portal <ArrowRight className="h-4 w-4" />
            </Link>
          </TiltCard>

          <TiltCard maxDeg={5} className="flex flex-col rounded-2xl border border-[#2d2635] bg-motion-hero p-7 text-white shadow-xl">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#c25c16] text-white">
              <Store className="h-5 w-5" />
            </span>
            <p className="mt-4 text-[11px] font-semibold uppercase tracking-[0.14em] text-[#f0a569]">For Businesses</p>
            <h3 className="font-display mt-1 text-2xl font-semibold">Free calendar &amp; vendor SaaS</h3>
            <p className="mt-2 flex-1 text-sm text-[#d4ccd8]">
              Sync offline &amp; online slots, issue versioned quotes, reschedule atomically, manage layouts, branches &amp; team.
            </p>
            <Link href="/vendor" className="btn-primary mt-5 inline-flex w-fit items-center gap-2 px-4 py-2 text-sm">
              Vendor Portal <ArrowRight className="h-4 w-4" />
            </Link>
          </TiltCard>

          <TiltCard maxDeg={5} className="card-elevated flex flex-col p-7">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#ebf6f3] text-[#0d5a4b]">
              <Briefcase className="h-5 w-5" />
            </span>
            <p className="mt-4 text-[11px] font-semibold uppercase tracking-[0.14em] text-[#0d5a4b]">For Planners</p>
            <h3 className="font-display mt-1 text-2xl font-semibold">Coordinate multiple clients</h3>
            <p className="mt-2 flex-1 text-sm text-[#5a5361]">
              Manage concurrent weddings and corporate summits with guest RSVP links and vendor availability checks.
            </p>
            <Link href="/planner" className="btn-secondary mt-5 inline-flex w-fit items-center gap-2 px-4 py-2 text-sm">
              Planner Portal <ArrowRight className="h-4 w-4" />
            </Link>
          </TiltCard>
        </div>
      </Reveal>
    </div>
  );
}
