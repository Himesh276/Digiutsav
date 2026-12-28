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
} from "lucide-react";
import { api } from "@/lib/api";
import { VendorCard } from "@/components/vendor-card";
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
      {/* Editorial Hero */}
      <section className="relative overflow-hidden border-b border-[#e8e1d5] bg-[#18151c] text-white">
        <img
          src="https://images.unsplash.com/photo-1519167758481-83f550bb49b3?auto=format&fit=crop&w=1800&q=80"
          alt="Celebration venue"
          className="absolute inset-0 h-full w-full object-cover opacity-30"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[#18151c] via-[#18151c]/70 to-[#18151c]/45" />

        <div className="relative mx-auto max-w-7xl px-4 py-20 sm:px-6 lg:px-8 lg:py-28">
          <div className="max-w-3xl">
            <span className="inline-flex items-center gap-2 rounded-full border border-amber-300/30 bg-amber-500/15 px-3.5 py-1 text-xs font-semibold tracking-wide text-amber-200 backdrop-blur-sm">
              <CheckCircle2 className="h-3.5 w-3.5" />
              Real-Time Resource Availability · Zero Double-Booking
            </span>
            <h1 className="font-display mt-5 text-4xl font-semibold leading-tight tracking-tight sm:text-5xl lg:text-6xl">
              Every hall, feast, crew &amp; celebration — verified live.
            </h1>
            <p className="mt-5 max-w-2xl text-base leading-relaxed text-[#dfd8e3] sm:text-lg">
              Compare function halls, catering, photography, tent houses, rooms &amp; decor in one place. Check real-time slot availability, hold your date instantly, and request tailored quotations directly from verified vendors.
            </p>
          </div>

          {/* Prominent Date-Based Search Bar */}
          <form
            onSubmit={handleSearch}
            className="mt-10 grid gap-3 rounded-2xl border border-white/15 bg-white p-3 text-[#18151c] shadow-2xl sm:grid-cols-2 lg:grid-cols-5"
          >
            <label className="flex items-center gap-2.5 rounded-xl bg-[#f7f4ee] px-3.5 py-2.5">
              <Search className="h-4 w-4 shrink-0 text-[#c2621a]" />
              <input
                type="text"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Hall, caterer, photographer…"
                className="w-full bg-transparent text-sm outline-none placeholder:text-[#7a7380]"
              />
            </label>
            <label className="flex items-center gap-2.5 rounded-xl bg-[#f7f4ee] px-3.5 py-2.5">
              <MapPin className="h-4 w-4 shrink-0 text-[#c2621a]" />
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
            <label className="flex items-center gap-2.5 rounded-xl bg-[#f7f4ee] px-3.5 py-2.5">
              <CalendarDays className="h-4 w-4 shrink-0 text-[#c2621a]" />
              <input
                type="date"
                value={eventDate}
                onChange={(e) => setEventDate(e.target.value)}
                className="w-full bg-transparent text-sm outline-none"
              />
            </label>
            <label className="flex items-center gap-2.5 rounded-xl bg-[#f7f4ee] px-3.5 py-2.5">
              <Users className="h-4 w-4 shrink-0 text-[#c2621a]" />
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
              Check Live Availability
              <ArrowRight className="h-4 w-4" />
            </button>
          </form>

          {/* Trust Pillars */}
          <div className="mt-8 grid gap-4 text-sm text-[#e7e0ea] sm:grid-cols-3">
            <div className="flex items-center gap-2.5">
              <ShieldCheck className="h-5 w-5 text-emerald-400" />
              <span>PostgreSQL exclusion-locked resource ledger</span>
            </div>
            <div className="flex items-center gap-2.5">
              <Clock className="h-5 w-5 text-amber-300" />
              <span>Instant temporary holds with automatic expiry</span>
            </div>
            <div className="flex items-center gap-2.5">
              <FileText className="h-5 w-5 text-amber-300" />
              <span>Custom quotes on request · Online payments coming soon</span>
            </div>
          </div>
        </div>
      </section>

      {/* Event Types We Support */}
      <section className="mx-auto max-w-7xl px-4 pt-14 sm:px-6 lg:px-8">
        <p className="text-xs font-semibold uppercase tracking-widest text-[#0f5c4d]">
          Every Celebration Covered
        </p>
        <h2 className="font-display mt-1 text-3xl font-semibold text-[#18151c]">
          Plan any social or corporate event
        </h2>
        <div className="mt-6 flex flex-wrap gap-2.5">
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
              className="rounded-full border border-[#e8e1d5] bg-white px-4 py-2 text-sm font-medium text-[#3b3542] shadow-xs transition-colors hover:border-[#c2621a] hover:bg-[#fdf3ea] hover:text-[#c2621a]"
            >
              {ev}
            </Link>
          ))}
        </div>
      </section>

      {/* Dynamic Service Categories */}
      <section className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-widest text-[#c2621a]">
              Dynamic Category Engine
            </p>
            <h2 className="font-display mt-1 text-3xl font-semibold text-[#18151c]">
              Explore every event essential
            </h2>
          </div>
          <Link href="/search" className="text-sm font-semibold text-[#c2621a] hover:underline">
            Browse all services →
          </Link>
        </div>

        <div className="mt-8 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
          {categoriesQ.isLoading
            ? Array.from({ length: 12 }).map((_, i) => (
                <div key={i} className="h-24 animate-pulse rounded-2xl border border-[#e8e1d5] bg-[#f4efe6]" />
              ))
            : (categoriesQ.data ?? []).slice(0, 18).map((cat) => (
                <Link
                  key={cat.id}
                  href={`/search?category=${cat.slug}`}
                  className="card-elevated flex flex-col justify-between p-4 transition-all hover:border-[#c2621a]/50 hover:bg-[#fdf8f2]"
                >
                  <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-[#fdf3ea] text-[#c2621a]">
                    <Building2 className="h-4 w-4" />
                  </span>
                  <div className="mt-3">
                    <p className="text-sm font-semibold leading-snug text-[#18151c]">{cat.name}</p>
                    {cat.nameTe && (
                      <p className="mt-0.5 truncate text-[11px] text-[#7a7380]">{cat.nameTe}</p>
                    )}
                  </div>
                </Link>
              ))}
        </div>
      </section>

      {/* Featured Vendors */}
      <section className="mx-auto max-w-7xl px-4 py-6 sm:px-6 lg:px-8">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-widest text-[#0f5c4d]">
              Verified Demo Marketplace
            </p>
            <h2 className="font-display mt-1 text-3xl font-semibold text-[#18151c]">
              Venues &amp; services ready for enquiries
            </h2>
          </div>
          <Link href="/search" className="btn-secondary px-4 py-2 text-sm">
            View full directory
          </Link>
        </div>

        <div className="mt-8 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {featuredQ.isLoading
            ? Array.from({ length: 3 }).map((_, i) => (
                <div key={i} className="h-96 animate-pulse rounded-2xl border border-[#e8e1d5] bg-[#f4efe6]" />
              ))
            : featuredQ.isError
            ? (
                <div className="card-elevated col-span-full p-8 text-center">
                  <p className="font-semibold text-[#18151c]">Backend API not reachable</p>
                  <p className="mt-1 text-sm text-[#5f5966]">
                    Start the native stack with <code className="rounded bg-[#f4efe6] px-1.5 py-0.5 text-xs">npm.cmd run dev</code> to load live vendor listings.
                  </p>
                </div>
              )
            : (featuredQ.data?.results ?? []).map((v) => <VendorCard key={v.id} vendor={v} />)}
        </div>
      </section>

      {/* How Quote-Based Booking Works (no premature pricing shown before payment integration) */}
      <section className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8">
        <div className="card-elevated p-8 lg:p-12">
          <div className="max-w-2xl">
            <p className="text-xs font-semibold uppercase tracking-widest text-[#c2621a]">
              Simple &amp; Direct
            </p>
            <h2 className="font-display mt-2 text-3xl font-semibold text-[#18151c]">
              How reservations work today
            </h2>
            <p className="mt-2 text-sm text-[#5f5966]">
              Online payment integration is planned for an upcoming release. Today you can verify live availability, hold dates, and receive tailored quotations directly from vendors without showing placeholder prices.
            </p>
          </div>
          <div className="mt-8 grid gap-6 md:grid-cols-3">
            <div className="rounded-2xl bg-[#f7f3ec] p-6">
              <span className="inline-flex h-8 w-8 items-center justify-center rounded-full bg-[#c2621a] text-sm font-bold text-white">1</span>
              <h3 className="mt-4 font-semibold text-[#18151c]">Check real-time availability</h3>
              <p className="mt-1.5 text-sm text-[#5f5966]">
                Filter by city, event date, category, and guest count against our live resource-level reservation ledger.
              </p>
            </div>
            <div className="rounded-2xl bg-[#f7f3ec] p-6">
              <span className="inline-flex h-8 w-8 items-center justify-center rounded-full bg-[#0f5c4d] text-sm font-bold text-white">2</span>
              <h3 className="mt-4 font-semibold text-[#18151c]">Hold &amp; request a quote</h3>
              <p className="mt-1.5 text-sm text-[#5f5966]">
                Place a temporary hold or send a custom quotation / reverse event brief to shortlisted vendors.
              </p>
            </div>
            <div className="rounded-2xl bg-[#f7f3ec] p-6">
              <span className="inline-flex h-8 w-8 items-center justify-center rounded-full bg-[#18151c] text-sm font-bold text-white">3</span>
              <h3 className="mt-4 font-semibold text-[#18151c]">Finalize directly</h3>
              <p className="mt-1.5 text-sm text-[#5f5966]">
                Review scope and confirm directly with the vendor. Integrated split-payment checkout will launch once gateway onboarding is complete.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* Portal CTAs */}
      <section className="mx-auto max-w-7xl px-4 pb-8 sm:px-6 lg:px-8">
        <div className="grid gap-6 md:grid-cols-3">
          <div className="card-elevated p-7">
            <p className="text-xs font-semibold uppercase tracking-widest text-[#c2621a]">For Families</p>
            <h3 className="font-display mt-2 text-2xl font-semibold">Plan every ceremony together</h3>
            <p className="mt-2 text-sm text-[#5f5966]">
              Multi-day timelines, guest RSVP links, shared tasks, and reverse marketplace quote briefs.
            </p>
            <Link href="/customer" className="btn-secondary mt-5 inline-flex items-center gap-2 px-4 py-2 text-sm">
              Open Customer Portal <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
          <div className="card-elevated p-7">
            <p className="text-xs font-semibold uppercase tracking-widest text-[#0f5c4d]">For Businesses</p>
            <h3 className="font-display mt-2 text-2xl font-semibold">Free calendar &amp; vendor SaaS</h3>
            <p className="mt-2 text-sm text-[#5f5966]">
              Sync offline &amp; online availability automatically, manage staff, quotations &amp; sponsored listings.
            </p>
            <Link href="/vendor" className="btn-primary mt-5 inline-flex items-center gap-2 px-4 py-2 text-sm">
              Open Vendor Portal <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
          <div className="card-elevated p-7">
            <p className="text-xs font-semibold uppercase tracking-widest text-[#5f5966]">For Planners</p>
            <h3 className="font-display mt-2 text-2xl font-semibold">Coordinate multiple clients</h3>
            <p className="mt-2 text-sm text-[#5f5966]">
              Manage concurrent weddings and corporate summits with guest tracking and vendor availability.
            </p>
            <Link href="/planner" className="btn-secondary mt-5 inline-flex items-center gap-2 px-4 py-2 text-sm">
              Open Planner Portal <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
        </div>
      </section>
    </div>
  );
}
