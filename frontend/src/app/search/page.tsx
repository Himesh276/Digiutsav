"use client";

import { Suspense, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import { SlidersHorizontal, Search, Loader2 } from "lucide-react";
import { api } from "@/lib/api";
import { VendorCard } from "@/components/vendor-card";
import type { Category, VendorSummary } from "@/types/api";

function SearchInner() {
  const sp = useSearchParams();
  const [q, setQ] = useState(sp.get("q") || "");
  const [city, setCity] = useState(sp.get("city") || "");
  const [category, setCategory] = useState(sp.get("category") || "");
  const [eventDate, setEventDate] = useState(sp.get("date") || "");
  const [minGuests, setMinGuests] = useState(sp.get("minGuests") || "");
  const [sortBy, setSortBy] = useState("RELEVANCE");

  useEffect(() => {
    setCategory(sp.get("category") || "");
    setCity(sp.get("city") || "");
    setQ(sp.get("q") || "");
    setEventDate(sp.get("date") || "");
    setMinGuests(sp.get("minGuests") || "");
  }, [sp]);

  const categoriesQ = useQuery({
    queryKey: ["categories"],
    queryFn: () => api.get<Category[]>("/categories"),
  });

  const searchQ = useQuery({
    queryKey: ["search", q, city, category, eventDate, minGuests, sortBy],
    queryFn: () => {
      const p = new URLSearchParams();
      if (q.trim()) p.set("q", q.trim());
      if (city) p.set("city", city);
      if (category) p.set("category", category);
      if (minGuests) p.set("minGuests", minGuests);
      if (eventDate) {
        p.set("startAt", `${eventDate}T04:00:00Z`);
        p.set("endAt", `${eventDate}T18:00:00Z`);
      }
      p.set("sortBy", sortBy);
      return api.get<{ results: VendorSummary[]; totalMatching: number; availableCities: string[] }>(
        `/discovery/search?${p.toString()}`
      );
    },
  });

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      <div className="bg-motion-hero relative overflow-hidden rounded-3xl border border-[#2c2533] p-6 text-white shadow-xl sm:p-8">
        <div className="bg-arch-grid pointer-events-none absolute inset-0 opacity-55" />
        <div className="relative flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#f0a569]">Real-Time Discovery</p>
            <h1 className="font-display mt-1 text-3xl font-semibold text-white">
              Find available venues &amp; event teams
            </h1>
            <p className="mt-1 text-sm text-[#cfc6d6]">
              {searchQ.data ? `${searchQ.data.totalMatching} verified listing(s) match your criteria` : "Checking live database inventory…"}
            </p>
          </div>

          <select value={sortBy} onChange={(e) => setSortBy(e.target.value)} className="input-field max-w-xs text-[#141118]">
            <option value="RELEVANCE">Sort: Relevance</option>
            <option value="RATING">Verified Rating</option>
            <option value="RELIABILITY">Reliability Score</option>
          </select>
        </div>
      </div>

      <div className="mt-8 grid gap-8 lg:grid-cols-4">
        <aside className="card-elevated h-fit space-y-5 p-5">
          <div className="flex items-center gap-2 text-sm font-semibold text-[#18151c]">
            <SlidersHorizontal className="h-4 w-4 text-[#c2621a]" /> Filters
          </div>

          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Keyword</label>
            <div className="relative mt-1.5">
              <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-[#7a7380]" />
              <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Mandapam, buffet…" className="input-field pl-9" />
            </div>
          </div>

          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">City</label>
            <select value={city} onChange={(e) => setCity(e.target.value)} className="input-field mt-1.5">
              <option value="">All cities</option>
              {(searchQ.data?.availableCities ?? ["Hyderabad", "Vijayawada", "Visakhapatnam"]).map((c) => (
                <option key={c} value={c}>{c}</option>
              ))}
            </select>
          </div>

          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Service Category</label>
            <select value={category} onChange={(e) => setCategory(e.target.value)} className="input-field mt-1.5">
              <option value="">All categories</option>
              {(categoriesQ.data ?? []).map((cat) => (
                <option key={cat.id} value={cat.slug}>{cat.name}</option>
              ))}
            </select>
          </div>

          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Event Date (Live Check)</label>
            <input type="date" value={eventDate} onChange={(e) => setEventDate(e.target.value)} className="input-field mt-1.5" />
          </div>

          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Minimum Guests</label>
            <input type="number" min={1} value={minGuests} onChange={(e) => setMinGuests(e.target.value)} placeholder="e.g. 400" className="input-field mt-1.5" />
          </div>

          <button
            onClick={() => {
              setQ(""); setCity(""); setCategory(""); setEventDate(""); setMinGuests("");
            }}
            className="btn-secondary w-full py-2 text-xs"
          >
            Reset all filters
          </button>
        </aside>

        <div className="lg:col-span-3">
          {searchQ.isLoading ? (
            <div className="flex h-64 items-center justify-center text-[#5f5966]">
              <Loader2 className="mr-2 h-5 w-5 animate-spin text-[#c2621a]" /> Searching real-time availability…
            </div>
          ) : searchQ.isError ? (
            <div className="card-elevated p-8 text-center">
              <p className="font-semibold text-rose-700">Failed to load search results</p>
              <p className="mt-1 text-sm text-[#5f5966]">Ensure the Spring Boot API is running and accessible.</p>
            </div>
          ) : (searchQ.data?.results ?? []).length === 0 ? (
            <div className="card-elevated p-12 text-center">
              <p className="font-display text-xl font-semibold">No matching vendors available</p>
              <p className="mt-2 text-sm text-[#5f5966]">
                Try removing the date or guest filter, or switch to another city.
              </p>
            </div>
          ) : (
            <div className="grid gap-6 sm:grid-cols-2">
              {searchQ.data?.results.map((v) => <VendorCard key={v.id} vendor={v} />)}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export default function SearchPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-7xl px-4 py-12 text-sm text-[#5f5966]">Loading search…</div>}>
      <SearchInner />
    </Suspense>
  );
}
