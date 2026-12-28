"use client";

import { useState } from "react";
import { useParams, useRouter } from "next/navigation";
import { useQuery, useMutation } from "@tanstack/react-query";
import {
  MapPin,
  ShieldCheck,
  Users,
  CalendarCheck,
  Heart,
  CheckCircle2,
  AlertTriangle,
  Star,
  Clock,
  FileText,
} from "lucide-react";
import { api, getStoredUser } from "@/lib/api";
import { formatDate, safeJsonArray } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";
import { AvailabilityCalendar } from "@/components/availability-calendar";
import { RoomStayChecker } from "@/components/room-stay-checker";
import { ResourceLayoutsPanel } from "@/components/resource-layouts-panel";
import type {
  AvailabilityCheck,
  AvailabilityResource,
  Booking,
  VendorDetail,
} from "@/types/api";

export default function VendorDetailPage() {
  const params = useParams<{ slug: string }>();
  const router = useRouter();
  const [selectedResourceId, setSelectedResourceId] = useState<string>("");
  const [eventDate, setEventDate] = useState(() => {
    const d = new Date();
    d.setDate(d.getDate() + 30);
    return d.toISOString().slice(0, 10);
  });
  const [slot, setSlot] = useState<"MORNING" | "EVENING" | "FULL_DAY">("FULL_DAY");
  const [quantity, setQuantity] = useState(1);
  const [guestCount, setGuestCount] = useState(300);
  const [notes, setNotes] = useState("");
  const [feedback, setFeedback] = useState<{ kind: "ok" | "err"; text: string } | null>(null);
  const [heldBooking, setHeldBooking] = useState<Booking | null>(null);

  const vendorQ = useQuery({
    queryKey: ["vendor-detail", params.slug],
    queryFn: () => api.get<VendorDetail>(`/vendors/${params.slug}`),
  });

  const vendor = vendorQ.data;

  const resourcesQ = useQuery({
    queryKey: ["vendor-resources", vendor?.id],
    enabled: Boolean(vendor?.id),
    queryFn: () => api.get<AvailabilityResource[]>(`/availability/resources/vendor/${vendor!.id}`),
  });

  const reviewsQ = useQuery({
    queryKey: ["vendor-reviews", vendor?.id],
    enabled: Boolean(vendor?.id),
    queryFn: () =>
      api.get<Array<{ id: string; reviewer_name: string; rating: number; title?: string; comment: string; created_at: string }>>(
        `/reviews/vendor/${vendor!.id}`
      ),
  });

  const activeResource =
    resourcesQ.data?.find((r) => r.id === selectedResourceId) || resourcesQ.data?.[0];

  const rangeIso = (() => {
    if (slot === "MORNING") return { start: `${eventDate}T03:00:00Z`, end: `${eventDate}T10:00:00Z` };
    if (slot === "EVENING") return { start: `${eventDate}T11:30:00Z`, end: `${eventDate}T18:00:00Z` };
    return { start: `${eventDate}T03:00:00Z`, end: `${eventDate}T18:30:00Z` };
  })();

  const availQ = useQuery({
    queryKey: ["avail-check", activeResource?.id, rangeIso.start, rangeIso.end, quantity],
    enabled: Boolean(activeResource?.id && eventDate),
    queryFn: () =>
      api.get<AvailabilityCheck>(
        `/availability/check?resourceId=${activeResource!.id}&startAt=${encodeURIComponent(
          rangeIso.start
        )}&endAt=${encodeURIComponent(rangeIso.end)}&quantity=${quantity}`
      ),
  });

  const holdMutation = useMutation({
    mutationFn: async () => {
      if (!getStoredUser()) {
        router.push("/auth/login");
        throw new Error("Please sign in to hold a reservation date.");
      }
      return api.post<Booking>("/bookings/hold", {
        resourceId: activeResource!.id,
        startAt: rangeIso.start,
        endAt: rangeIso.end,
        slotLabel: slot,
        requestedQuantity: quantity,
        guestCount,
        specialRequests: notes || undefined,
      });
    },
    onSuccess: (booking) => {
      setHeldBooking(booking);
      setFeedback({
        kind: "ok",
        text: `Date held (${booking.bookingReference})! Online payments are not yet live — please request a quote or contact the vendor directly to confirm.`,
      });
      availQ.refetch();
    },
    onError: (err) => {
      setFeedback({ kind: "err", text: err instanceof Error ? err.message : "Could not hold resource." });
    },
  });

  const shortlistMutation = useMutation({
    mutationFn: () => {
      if (!getStoredUser()) {
        router.push("/auth/login");
        throw new Error("Sign in to shortlist vendors.");
      }
      return api.post<{ shortlisted: boolean }>(`/customer/shortlist/${vendor!.id}`);
    },
    onSuccess: (res) => {
      setFeedback({
        kind: "ok",
        text: res.shortlisted ? "Added to your shortlist." : "Removed from shortlist.",
      });
    },
    onError: (err) => {
      setFeedback({ kind: "err", text: err instanceof Error ? err.message : "Could not update shortlist." });
    },
  });

  const quoteMutation = useMutation({
    mutationFn: () => {
      if (!getStoredUser()) {
        router.push("/auth/login");
        throw new Error("Sign in to send an enquiry.");
      }
      const reqKey = `enq-${vendor!.id}-${activeResource?.id ?? "any"}-${eventDate}-${slot}`;
      return api.post("/enquiries", {
        clientRequestId: reqKey,
        vendorId: vendor!.id,
        resourceId: activeResource?.id,
        eventStartAt: rangeIso.start,
        eventEndAt: rangeIso.end,
        slotLabel: slot,
        roomQuantity: activeResource?.exclusive ? 0 : quantity,
        guestCount,
        notes: notes || `Enquiry for ${slot} slot on ${eventDate} (${guestCount} guests)`,
      });
    },
    onSuccess: () => {
      setFeedback({
        kind: "ok",
        text: "Enquiry sent (no slot held). Track replies and itemized quotes in your Customer Portal.",
      });
    },
    onError: (err) => {
      setFeedback({ kind: "err", text: err instanceof Error ? err.message : "Could not send enquiry." });
    },
  });

  if (vendorQ.isLoading) {
    return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-[#5a5361]">Loading vendor profile…</div>;
  }
  if (vendorQ.isError || !vendor) {
    return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-rose-700">Vendor not found.</div>;
  }

  const amenities = safeJsonArray(vendor.amenitiesJson);

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      {/* Architectural Hero */}
      <div className="card-elevated overflow-hidden">
        <div className="relative h-72 w-full bg-[#18151c] sm:h-96">
          {vendor.coverImageUrl && (
            <img src={vendor.coverImageUrl} alt={vendor.businessName} className="h-full w-full object-cover" />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[#141118]/90 via-[#141118]/25 to-transparent" />
          <div className="absolute bottom-6 left-6 right-6 flex flex-wrap items-end justify-between gap-4 text-white">
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <span className="rounded-full bg-gradient-to-r from-[#c25c16] to-[#e07b2c] px-3 py-1 text-xs font-semibold">
                  {vendor.categoryName}
                </span>
                {vendor.verificationStatus === "APPROVED" && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-[#0d5a4b] px-3 py-1 text-xs font-semibold">
                    <ShieldCheck className="h-3.5 w-3.5" /> Verified Business
                  </span>
                )}
                {vendor.isDemo && (
                  <span className="rounded-full bg-white/20 px-3 py-1 text-xs font-semibold backdrop-blur-sm">DEMO LISTING</span>
                )}
              </div>
              <h1 className="font-display mt-3 text-3xl font-semibold sm:text-4xl">{vendor.businessName}</h1>
              <p className="mt-1 flex flex-wrap items-center gap-4 text-sm text-[#e8e1d5]">
                <span className="inline-flex items-center gap-1">
                  <MapPin className="h-4 w-4 text-amber-300" />
                  {vendor.addressLine ? `${vendor.addressLine}, ` : ""}
                  {vendor.city}, {vendor.state}
                </span>
                <span className="inline-flex items-center gap-1">
                  <Users className="h-4 w-4 text-emerald-300" />
                  Up to {vendor.maxGuestCapacity.toLocaleString("en-IN")} guests
                </span>
                {vendor.reviewCount > 0 ? (
                  <span className="inline-flex items-center gap-1">
                    <Star className="h-4 w-4 fill-amber-300 text-amber-300" />
                    {Number(vendor.ratingAvg).toFixed(1)} ({vendor.reviewCount} verified)
                  </span>
                ) : (
                  <span>No verified reviews yet</span>
                )}
              </p>
            </div>
            <button onClick={() => shortlistMutation.mutate()} className="btn-secondary inline-flex items-center gap-2 px-4 py-2 text-sm">
              <Heart className="h-4 w-4 text-[#c25c16]" /> Shortlist
            </button>
          </div>
        </div>
      </div>

      <div className="mt-8 grid gap-8 lg:grid-cols-3">
        {/* Left column */}
        <div className="space-y-6 lg:col-span-2">
          <div className="card-elevated p-6">
            <h2 className="font-display text-2xl font-semibold">About</h2>
            <p className="mt-2 text-sm leading-relaxed text-[#4f4957]">
              {vendor.description || vendor.tagline}
            </p>
            {amenities.length > 0 && (
              <div className="mt-5">
                <p className="text-xs font-semibold uppercase tracking-wider text-[#7a7380]">Amenities &amp; Highlights</p>
                <div className="mt-2.5 flex flex-wrap gap-2">
                  {amenities.map((a) => (
                    <span key={a} className="inline-flex items-center gap-1.5 rounded-full border border-[#e6decb] bg-[#f8f4ed] px-3 py-1 text-xs font-medium text-[#3b3542]">
                      <CheckCircle2 className="h-3.5 w-3.5 text-[#0d5a4b]" /> {a}
                    </span>
                  ))}
                </div>
              </div>
            )}
          </div>

          {/* Live Visual Month Calendar + Seating Layouts + Nightly Room Checker */}
          {activeResource && (
            <div className="card-elevated space-y-5 p-6">
              <div>
                <h2 className="font-display text-2xl font-semibold">Availability, Layouts &amp; Stock</h2>
                <p className="mt-1 text-xs text-[#6f6876]">
                  Click any open date in the calendar below to select it for your hold or enquiry.
                </p>
              </div>
              <AvailabilityCalendar
                resourceId={activeResource.id}
                selectedDate={eventDate}
                onSelectDate={(iso) => setEventDate(iso)}
              />
              {activeResource.resourceType === "ROOM_INVENTORY" && (
                <RoomStayChecker resourceId={activeResource.id} />
              )}
              <ResourceLayoutsPanel resourceId={activeResource.id} />
            </div>
          )}

          <div className="card-elevated p-6">
            <h2 className="font-display text-2xl font-semibold">Service Packages</h2>
            {vendor.packages.length === 0 ? (
              <p className="mt-2 text-sm text-[#5a5361]">Custom quotes available using the enquiry panel on the right.</p>
            ) : (
              <div className="mt-4 grid gap-4 sm:grid-cols-2">
                {vendor.packages.map((pkg) => (
                  <div key={pkg.id} className="rounded-xl border border-[#e6decb] bg-[#fcfaf6] p-5">
                    <div className="flex items-start justify-between gap-2">
                      <h3 className="font-semibold text-[#141118]">{pkg.name}</h3>
                      {pkg.popular && (
                        <span className="rounded-full bg-[#fdf2e8] px-2 py-0.5 text-[10px] font-bold uppercase text-[#c25c16]">Popular</span>
                      )}
                    </div>
                    <p className="mt-2 text-xs font-semibold uppercase tracking-wider text-[#0d5a4b]">
                      Custom quote on request
                    </p>
                    <ul className="mt-3 space-y-1.5 text-xs text-[#4f4957]">
                      {safeJsonArray(pkg.inclusionsJson).map((inc) => (
                        <li key={inc} className="flex items-center gap-1.5">
                          <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-[#0d5a4b]" /> {inc}
                        </li>
                      ))}
                    </ul>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="card-elevated p-6">
            <h2 className="font-display text-2xl font-semibold">Verified Customer Reviews</h2>
            <p className="mt-1 text-xs text-[#7a7380]">Reviews can only be submitted by customers with confirmed or completed bookings.</p>
            {(reviewsQ.data ?? []).length === 0 ? (
              <p className="mt-4 text-sm text-[#5a5361]">No verified reviews yet — we never fabricate ratings or reviews.</p>
            ) : (
              <div className="mt-4 space-y-4">
                {reviewsQ.data?.map((r) => (
                  <div key={r.id} className="border-t border-[#efe9df] pt-4">
                    <div className="flex items-center justify-between">
                      <p className="text-sm font-semibold">{r.reviewer_name}</p>
                      <span className="text-xs font-bold text-[#c25c16]">★ {r.rating}/5 · {formatDate(r.created_at)}</span>
                    </div>
                    {r.title && <p className="mt-1 text-sm font-medium">{r.title}</p>}
                    <p className="mt-1 text-sm text-[#5a5361]">{r.comment}</p>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Right column: Sticky live availability hold & quote */}
        <aside className="space-y-4">
          <div className="card-elevated sticky top-24 p-6">
            <div className="flex items-center gap-2 text-sm font-semibold text-[#0d5a4b]">
              <CalendarCheck className="h-4 w-4" /> Real-Time Availability Check
            </div>

            {feedback && (
              <div
                className={`mt-4 rounded-xl border p-3 text-xs leading-relaxed ${
                  feedback.kind === "ok"
                    ? "border-emerald-200 bg-emerald-50 text-emerald-900"
                    : "border-rose-200 bg-rose-50 text-rose-800"
                }`}
              >
                {feedback.text}
              </div>
            )}

            <div className="mt-4 space-y-3.5">
              <div>
                <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Select Resource / Unit</label>
                <select
                  value={activeResource?.id || ""}
                  onChange={(e) => setSelectedResourceId(e.target.value)}
                  className="input-field mt-1"
                >
                  {(resourcesQ.data ?? []).map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.name} ({r.exclusive ? "Exclusive" : `Qty ${r.totalCapacity}`})
                    </option>
                  ))}
                </select>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Event Date</label>
                  <input type="date" value={eventDate} onChange={(e) => setEventDate(e.target.value)} className="input-field mt-1" />
                </div>
                <div>
                  <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Slot</label>
                  <select value={slot} onChange={(e) => setSlot(e.target.value as "MORNING" | "EVENING" | "FULL_DAY")} className="input-field mt-1">
                    <option value="FULL_DAY">Full Day</option>
                    <option value="MORNING">Morning</option>
                    <option value="EVENING">Evening</option>
                  </select>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3">
                {activeResource && !activeResource.exclusive && (
                  <div>
                    <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Quantity</label>
                    <input
                      type="number"
                      min={1}
                      max={activeResource.totalCapacity}
                      value={quantity}
                      onChange={(e) => setQuantity(Math.max(1, Number(e.target.value) || 1))}
                      className="input-field mt-1"
                    />
                  </div>
                )}
                <div className={activeResource && !activeResource.exclusive ? "" : "col-span-2"}>
                  <label className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Guest Count</label>
                  <input type="number" min={1} value={guestCount} onChange={(e) => setGuestCount(Number(e.target.value) || 1)} className="input-field mt-1" />
                </div>
              </div>

              {availQ.data && (
                <div
                  className={`rounded-xl border p-3.5 text-xs ${
                    availQ.data.available
                      ? "border-emerald-200 bg-emerald-50 text-emerald-900"
                      : "border-rose-200 bg-rose-50 text-rose-800"
                  }`}
                >
                  <div className="flex items-center justify-between font-semibold">
                    <span className="inline-flex items-center gap-1.5">
                      {availQ.data.available ? <CheckCircle2 className="h-4 w-4" /> : <AlertTriangle className="h-4 w-4" />}
                      {availQ.data.available ? "Available for enquiry" : "Unavailable / Already held"}
                    </span>
                    <StatusBadge status={availQ.data.available ? "ACTIVE" : "FAILED"} />
                  </div>
                  <p className="mt-1">
                    {availQ.data.exclusive
                      ? "Single-unit resource protected by PostgreSQL overlap lock."
                      : `${availQ.data.remainingCapacity} of ${availQ.data.totalCapacity} units free for this period.`}
                  </p>
                  {availQ.data.staleAvailabilityWarning && (
                    <p className="mt-1 inline-flex items-center gap-1 text-amber-800">
                      <Clock className="h-3.5 w-3.5" /> Vendor freshness older than 72h — reconfirmation advised.
                    </p>
                  )}
                </div>
              )}

              <div className="rounded-xl border border-[#e6decb] bg-[#f7f3ec] p-3.5 text-xs text-[#5a5361]">
                <p className="font-semibold text-[#141118]">Pricing on request</p>
                <p className="mt-1">
                  Online payment integration is not yet enabled. Hold your date temporarily or request a customized itemized quote directly from this vendor.
                </p>
              </div>

              <textarea
                rows={2}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="Special requirements, ceremony details…"
                className="input-field text-xs"
              />

              {heldBooking ? (
                <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-center text-xs font-semibold text-emerald-900">
                  Held Ref: <span className="font-mono">{heldBooking.bookingReference}</span>
                  <p className="mt-1 font-normal">Manage this request in your Customer Portal.</p>
                </div>
              ) : (
                <button
                  onClick={() => holdMutation.mutate()}
                  disabled={!availQ.data?.available || holdMutation.isPending}
                  className="btn-primary w-full py-3 text-sm"
                >
                  {holdMutation.isPending ? "Holding date…" : "Hold Date for 15 mins"}
                </button>
              )}

              <button
                onClick={() => quoteMutation.mutate()}
                disabled={quoteMutation.isPending}
                className="btn-secondary flex w-full items-center justify-center gap-2 py-2.5 text-xs"
              >
                <FileText className="h-3.5 w-3.5" /> Send Enquiry &amp; Request Quote
              </button>
            </div>
          </div>
        </aside>
      </div>
    </div>
  );
}
