"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import {
  CalendarDays,
  CheckCircle2,
  Plus,
  ShieldCheck,
  AlertCircle,
  MessageSquare,
  Send,
  Trash2,
  CalendarClock,
  Building2,
  PackagePlus,
} from "lucide-react";
import { api } from "@/lib/api";
import { useAuthUser } from "@/lib/use-auth-user";
import { formatDate, formatDateTime, safeJsonArray } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";
import { QuoteBreakdown } from "@/components/quote-breakdown";
import { AvailabilityCalendar } from "@/components/availability-calendar";
import { ResourceLayoutsPanel } from "@/components/resource-layouts-panel";
import { VendorOnboardingWizard } from "@/components/vendor-onboarding-wizard";
import { TiltCard } from "@/components/ui/tilt-card";
import type {
  AvailabilityResource,
  Booking,
  Enquiry,
  EnquiryMessage,
  Quote,
  StaffInvitation,
  VendorDetail,
} from "@/types/api";

interface DraftLine {
  itemType: "HALL_RENT" | "ROOM_NIGHT" | "EXTRA" | "EXCLUSION" | "UNKNOWN_CHARGE";
  label: string;
  quantity: number;
  nights: number;
  unitPriceRupees: string;
}

export default function VendorPortalPage() {
  const qc = useQueryClient();
  const { user, ready } = useAuthUser();
  const [tab, setTab] = useState<"enquiries" | "bookings" | "calendar" | "setup" | "team" | "subscription">("enquiries");
  const [msg, setMsg] = useState<{ kind: "ok" | "err"; text: string } | null>(null);

  // Enquiry & quote builder state
  const [activeEnquiryId, setActiveEnquiryId] = useState<string | null>(null);
  const [replyText, setReplyText] = useState("");
  const [replyVis, setReplyVis] = useState<"PUBLIC_REPLY" | "INTERNAL_NOTE">("PUBLIC_REPLY");
  const [exclusions, setExclusions] = useState("");
  const [cancelTerms, setCancelTerms] = useState("");
  const [changeSummary, setChangeSummary] = useState("");
  const [validDays, setValidDays] = useState("7");
  const [lines, setLines] = useState<DraftLine[]>([
    { itemType: "HALL_RENT", label: "Hall rental", quantity: 1, nights: 1, unitPriceRupees: "" },
  ]);

  // Offline booking form
  const [offResId, setOffResId] = useState("");
  const [offName, setOffName] = useState("");
  const [offPhone, setOffPhone] = useState("");
  const [offDate, setOffDate] = useState(() => new Date(Date.now() + 20 * 86400000).toISOString().slice(0, 10));

  // Reschedule state (5B.11)
  const [reschedBookingId, setReschedBookingId] = useState<string | null>(null);
  const [reschedDate, setReschedDate] = useState(() => new Date(Date.now() + 25 * 86400000).toISOString().slice(0, 10));
  const [reschedReason, setReschedReason] = useState("Customer requested new date");

  // Stock revision form (3A.09) & selected calendar resource
  const [stockEdits, setStockEdits] = useState<Record<string, { val: string; reason: string }>>({});
  const [calResId, setCalResId] = useState<string>("");

  // Branch & package setup (2.05)
  const [brName, setBrName] = useState("");
  const [brCity, setBrCity] = useState("Hyderabad");
  const [brState, setBrState] = useState("Telangana");
  const [brAddr, setBrAddr] = useState("");
  const [brPhone, setBrPhone] = useState("");
  const [pkgName, setPkgName] = useState("");
  const [pkgDesc, setPkgDesc] = useState("");
  const [pkgMaxGuests, setPkgMaxGuests] = useState("300");

  // Staff invitation & directory (1.07)
  const [inviteEmail, setInviteEmail] = useState("");
  const [inviteRole, setInviteRole] = useState("Hall Coordinator");
  const [staffName, setStaffName] = useState("");
  const [staffRole, setStaffRole] = useState("Event Supervisor");
  const [staffPhone, setStaffPhone] = useState("");

  const canAccess = Boolean(user && (user.roles.includes("ROLE_VENDOR") || user.roles.includes("ROLE_ADMIN")));

  const profileQ = useQuery({
    queryKey: ["vendor-profile"],
    enabled: canAccess,
    queryFn: () => api.get<VendorDetail>("/vendor/profile"),
    retry: false,
  });
  const vendorId = profileQ.data?.id;

  const resourcesQ = useQuery({
    queryKey: ["vendor-own-resources", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<AvailabilityResource[]>(`/availability/resources/vendor/${vendorId}`),
  });

  const bookingsQ = useQuery({
    queryKey: ["vendor-bookings", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<Booking[]>(`/vendor/bookings?vendorId=${vendorId}`),
  });

  const enquiriesQ = useQuery({
    queryKey: ["vendor-enquiries", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<Enquiry[]>(`/vendor/enquiries?vendorId=${vendorId}`),
  });

  const messagesQ = useQuery({
    queryKey: ["vendor-enq-msgs", activeEnquiryId],
    enabled: Boolean(activeEnquiryId),
    queryFn: () => api.get<EnquiryMessage[]>(`/enquiries/${activeEnquiryId}/messages`),
  });

  const quotesQ = useQuery({
    queryKey: ["vendor-enq-quotes", activeEnquiryId],
    enabled: Boolean(activeEnquiryId),
    queryFn: () => api.get<Quote[]>(`/enquiries/${activeEnquiryId}/quotes`),
  });

  const plansQ = useQuery({
    queryKey: ["sub-plans"],
    queryFn: () => api.get<Array<{ code: string; name: string; description: string; entitlements_json: string }>>("/subscriptions/plans"),
  });

  const curSubQ = useQuery({
    queryKey: ["vendor-sub", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<{ plan_code: string; status: string }>(`/vendor/subscription?vendorId=${vendorId}`),
  });

  const invitesQ = useQuery({
    queryKey: ["vendor-invites", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<StaffInvitation[]>(`/vendor/staff/invitations?vendorId=${vendorId}`),
  });

  const staffQ = useQuery({
    queryKey: ["vendor-staff", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<Array<{ id: string; fullName: string; roleTitle: string; phone?: string; active: boolean }>>(`/vendor/staff?vendorId=${vendorId}`),
  });

  const replyMut = useMutation({
    mutationFn: () => api.post(`/enquiries/${activeEnquiryId}/messages`, { visibility: replyVis, body: replyText }),
    onSuccess: () => {
      setReplyText("");
      qc.invalidateQueries({ queryKey: ["vendor-enq-msgs", activeEnquiryId] });
      qc.invalidateQueries({ queryKey: ["vendor-enquiries", vendorId] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not send message." }),
  });

  const issueQuoteMut = useMutation({
    mutationFn: () => {
      const validUntil = new Date(Date.now() + Math.max(1, Number(validDays) || 7) * 86400000).toISOString();
      return api.post(`/vendor/enquiries/${activeEnquiryId}/quotes`, {
        validUntil,
        exclusionsSummary: exclusions || undefined,
        cancellationTerms: cancelTerms || undefined,
        changeSummary: changeSummary || undefined,
        lineItems: lines.map((l) => ({
          itemType: l.itemType,
          label: l.label,
          quantity: Math.max(1, l.quantity),
          nights: Math.max(1, l.nights),
          unitPricePaise:
            l.itemType === "UNKNOWN_CHARGE" || l.itemType === "EXCLUSION" || !l.unitPriceRupees
              ? null
              : Math.round(Number(l.unitPriceRupees) * 100),
          priceBasis: l.itemType === "ROOM_NIGHT" ? "PER_NIGHT" : "PER_EVENT",
        })),
      });
    },
    onSuccess: () => {
      setChangeSummary("");
      setMsg({ kind: "ok", text: "Versioned itemized quote sent to customer (previous version superseded)." });
      qc.invalidateQueries({ queryKey: ["vendor-enq-quotes", activeEnquiryId] });
      qc.invalidateQueries({ queryKey: ["vendor-enquiries", vendorId] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not issue quote." }),
  });

  const confirmMut = useMutation({
    mutationFn: (id: string) => api.post(`/vendor/bookings/${id}/confirm`, { reason: "Confirmed by vendor (no payment collected)" }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Reservation confirmed! Customer notified." });
      qc.invalidateQueries({ queryKey: ["vendor-bookings"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not confirm reservation." }),
  });

  const declineMut = useMutation({
    mutationFn: (id: string) => api.post(`/vendor/bookings/${id}/decline`, { reason: "Date unavailable" }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Request declined and capacity released." });
      qc.invalidateQueries({ queryKey: ["vendor-bookings"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not decline request." }),
  });

  const reschedMut = useMutation({
    mutationFn: (b: Booking) =>
      api.post(`/vendor/bookings/${b.id}/reschedule`, {
        targetResourceId: b.resourceId,
        newStartAt: `${reschedDate}T03:00:00Z`,
        newEndAt: `${reschedDate}T18:30:00Z`,
        quantity: b.requestedQuantity || 1,
        reason: reschedReason || "Rescheduled by vendor",
      }),
    onSuccess: () => {
      setReschedBookingId(null);
      setMsg({ kind: "ok", text: "Booking rescheduled atomically (original slot preserved on any conflict)." });
      qc.invalidateQueries({ queryKey: ["vendor-bookings"] });
      qc.invalidateQueries({ queryKey: ["public-cal"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Reschedule conflict — original date kept." }),
  });

  const offlineMut = useMutation({
    mutationFn: () =>
      api.post(`/vendor/bookings/offline?vendorId=${vendorId}`, {
        resourceId: offResId || resourcesQ.data?.[0]?.id,
        startAt: `${offDate}T03:00:00Z`,
        endAt: `${offDate}T18:30:00Z`,
        slotLabel: "FULL_DAY",
        requestedQuantity: 1,
        customerName: offName,
        customerPhone: offPhone,
        vendorAmountPaise: 0,
        advancePaidPaise: 0,
        notes: "Walk-in / phone booking synced to live availability ledger",
      }),
    onSuccess: () => {
      setOffName("");
      setOffPhone("");
      setMsg({ kind: "ok", text: "Offline booking saved and date blocked online." });
      qc.invalidateQueries({ queryKey: ["vendor-bookings"] });
      qc.invalidateQueries({ queryKey: ["public-cal"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not add offline booking." }),
  });

  const verifyCalMut = useMutation({
    mutationFn: (resourceId: string) => api.post(`/vendor/availability/resources/${resourceId}/verify`),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Calendar freshness verified." });
      qc.invalidateQueries({ queryKey: ["vendor-own-resources"] });
      qc.invalidateQueries({ queryKey: ["public-cal"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Verification failed." }),
  });

  const stockMut = useMutation({
    mutationFn: ({ id, newStock, reason }: { id: string; newStock: number; reason: string }) =>
      api.patch(`/vendor/availability/resources/${id}/stock`, { newStock, reason }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Stock updated with revision audit." });
      qc.invalidateQueries({ queryKey: ["vendor-own-resources"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Stock update rejected." }),
  });

  const lifecycleMut = useMutation({
    mutationFn: ({ id, status }: { id: string; status: string }) =>
      api.patch(`/vendor/availability/resources/${id}/lifecycle`, { status }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Resource lifecycle updated." });
      qc.invalidateQueries({ queryKey: ["vendor-own-resources"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Lifecycle update failed." }),
  });

  const branchMut = useMutation({
    mutationFn: () =>
      api.post(`/vendor/branches?vendorId=${vendorId}`, {
        name: brName,
        city: brCity,
        state: brState,
        addressLine: brAddr,
        phone: brPhone || undefined,
        primary: false,
      }),
    onSuccess: () => {
      setBrName("");
      setBrAddr("");
      setBrPhone("");
      setMsg({ kind: "ok", text: "Branch location added." });
      qc.invalidateQueries({ queryKey: ["vendor-profile"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not add branch." }),
  });

  const packageMut = useMutation({
    mutationFn: () =>
      api.post(`/vendor/packages?vendorId=${vendorId}`, {
        categoryId: profileQ.data!.primaryCategoryId,
        name: pkgName,
        description: pkgDesc || undefined,
        pricingModel: "CUSTOM_QUOTE",
        pricePaise: 0,
        maxGuests: Math.max(1, Number(pkgMaxGuests) || 100),
        inclusionsJson: "[]",
        popular: false,
      }),
    onSuccess: () => {
      setPkgName("");
      setPkgDesc("");
      setMsg({ kind: "ok", text: "Quote-only service package published." });
      qc.invalidateQueries({ queryKey: ["vendor-profile"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not add package." }),
  });

  const inviteMut = useMutation({
    mutationFn: () =>
      api.post(`/vendor/staff/invitations?vendorId=${vendorId}`, {
        contactEmail: inviteEmail,
        roleTitle: inviteRole,
      }),
    onSuccess: () => {
      setInviteEmail("");
      setMsg({ kind: "ok", text: "Single-use expiring staff invitation created." });
      qc.invalidateQueries({ queryKey: ["vendor-invites", vendorId] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not send invite." }),
  });

  const staffMut = useMutation({
    mutationFn: () =>
      api.post(`/vendor/staff?vendorId=${vendorId}`, {
        fullName: staffName,
        roleTitle: staffRole,
        phone: staffPhone || undefined,
      }),
    onSuccess: () => {
      setStaffName("");
      setStaffPhone("");
      setMsg({ kind: "ok", text: "Team member added to directory." });
      qc.invalidateQueries({ queryKey: ["vendor-staff", vendorId] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not add team member." }),
  });

  const revokeMut = useMutation({
    mutationFn: (id: string) => api.post(`/vendor/staff/invitations/${id}/revoke?vendorId=${vendorId}`),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Staff invitation revoked." });
      qc.invalidateQueries({ queryKey: ["vendor-invites", vendorId] });
    },
  });

  if (!ready) {
    return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-[#5a5361]">Loading vendor portal…</div>;
  }
  if (!canAccess) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-20 text-center">
        <div className="card-elevated p-10">
          <h1 className="font-display text-3xl font-semibold">Vendor Portal</h1>
          <p className="mt-2 text-sm text-[#5a5361]">Sign in with a vendor account to manage enquiries, itemized quotes, calendar locks, branches, and staff.</p>
          <Link href="/auth/login" className="btn-primary mt-6 inline-block px-6 py-2.5 text-sm">Sign in</Link>
        </div>
      </div>
    );
  }
  if (profileQ.isError) {
    return (
      <VendorOnboardingWizard
        onCompleted={() => {
          qc.invalidateQueries({ queryKey: ["vendor-profile"] });
        }}
      />
    );
  }

  const activeCalResource =
    resourcesQ.data?.find((r) => r.id === calResId) || resourcesQ.data?.[0];

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      {/* Header Banner */}
      <div className="bg-motion-hero relative overflow-hidden rounded-3xl border border-[#2c2533] p-6 text-white shadow-xl sm:p-8">
        <div className="bg-arch-grid pointer-events-none absolute inset-0 opacity-55" />
        <div className="relative flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#f0a569]">Vendor Workspace</p>
            <h1 className="font-display mt-1 text-3xl font-semibold">{profileQ.data?.businessName || "Vendor Dashboard"}</h1>
            {profileQ.data && (
              <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
                <StatusBadge status={profileQ.data.verificationStatus} />
                <span className="inline-flex items-center gap-1 rounded-full bg-emerald-500/20 px-2.5 py-0.5 font-semibold text-emerald-200">
                  <ShieldCheck className="h-3.5 w-3.5" /> KYC: {profileQ.data.kycStatus}
                </span>
                <span className="rounded-full bg-white/15 px-2.5 py-0.5 font-semibold text-white">
                  Plan: {curSubQ.data?.plan_code || "FREE"}
                </span>
              </div>
            )}
          </div>
          {profileQ.data && (
            <Link href={`/vendors/${profileQ.data.slug}`} className="btn-secondary inline-flex items-center px-4 py-2 text-sm">
              View public listing
            </Link>
          )}
        </div>
      </div>

      {msg && (
        <div className={`mt-4 flex items-center justify-between rounded-xl border px-4 py-3 text-sm ${msg.kind === "ok" ? "border-emerald-200 bg-emerald-50 text-emerald-900" : "border-rose-200 bg-rose-50 text-rose-800"}`}>
          <span className="inline-flex items-center gap-2">
            {msg.kind === "ok" ? <CheckCircle2 className="h-4 w-4" /> : <AlertCircle className="h-4 w-4" />}
            {msg.text}
          </span>
          <button onClick={() => setMsg(null)} className="text-xs font-semibold underline">Dismiss</button>
        </div>
      )}

      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <TiltCard maxDeg={4} className="card-elevated p-5"><p className="text-xs font-medium text-[#6f6876]">Open Enquiries</p><p className="mt-1 text-2xl font-bold">{(enquiriesQ.data ?? []).filter((e) => ["SENT", "REPLIED", "QUOTED"].includes(e.status)).length}</p></TiltCard>
        <TiltCard maxDeg={4} className="card-elevated p-5"><p className="text-xs font-medium text-[#6f6876]">Pending Decisions</p><p className="mt-1 text-2xl font-bold text-[#c25c16]">{(bookingsQ.data ?? []).filter((b) => b.status === "TEMPORARILY_HELD").length}</p></TiltCard>
        <TiltCard maxDeg={4} className="card-elevated p-5"><p className="text-xs font-medium text-[#6f6876]">Active Resources</p><p className="mt-1 text-2xl font-bold">{resourcesQ.data?.length ?? 0}</p></TiltCard>
        <TiltCard maxDeg={4} className="card-elevated p-5"><p className="text-xs font-medium text-[#6f6876]">Total Bookings</p><p className="mt-1 text-2xl font-bold">{bookingsQ.data?.length ?? 0}</p></TiltCard>
      </div>

      <div className="mt-6 flex flex-wrap gap-2 border-b border-[#e6decb] pb-3">
        {(
          [
            ["enquiries", "Enquiries & Quotes"],
            ["bookings", "Bookings & Reschedule"],
            ["calendar", "Calendar, Layouts & Stock"],
            ["setup", "Branches & Packages"],
            ["team", "Team & Invites"],
            ["subscription", "Plan Features"],
          ] as const
        ).map(([k, lbl]) => (
          <button
            key={k}
            onClick={() => setTab(k)}
            className={`rounded-xl px-4 py-2 text-sm font-semibold transition ${tab === k ? "bg-[#141118] text-white shadow-sm" : "text-[#5a5361] hover:bg-[#f4efe6]"}`}
          >
            {lbl}
          </button>
        ))}
      </div>

      {/* Enquiry Inbox & Versioned Itemized Quote Builder */}
      {tab === "enquiries" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-12">
          <div className="space-y-3 lg:col-span-4">
            {(enquiriesQ.data ?? []).length === 0 ? (
              <div className="card-elevated p-8 text-center text-sm text-[#5a5361]">No customer enquiries yet.</div>
            ) : (
              enquiriesQ.data?.map((e) => (
                <button
                  key={e.id}
                  type="button"
                  onClick={() => setActiveEnquiryId(e.id)}
                  className={`card-elevated w-full p-4 text-left transition-all ${activeEnquiryId === e.id ? "border-[#c25c16] ring-2 ring-[#c25c16]/20" : "hover:border-[#d6cbb8]"}`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs font-bold text-[#6f6876]">{e.enquiryReference}</span>
                    <StatusBadge status={e.status} />
                  </div>
                  <p className="mt-1 font-semibold">{e.customerName}</p>
                  <p className="text-xs text-[#5a5361]">{formatDate(e.eventStartAt)} · {e.guestCount} guests</p>
                </button>
              ))
            )}
          </div>

          <div className="space-y-5 lg:col-span-8">
            {!activeEnquiryId ? (
              <div className="card-elevated p-10 text-center text-sm text-[#5a5361]">
                <MessageSquare className="mx-auto mb-2 h-6 w-6 text-[#c25c16]" /> Select an enquiry to reply, add internal notes, or issue an itemized quote.
              </div>
            ) : (
              <>
                <div className="card-elevated p-5">
                  <h3 className="font-display text-xl font-semibold">Issue / Revise Itemized Quote</h3>
                  <p className="text-xs text-[#6f6876]">Server calculates units (Qty × Nights) and total in integer paise. Issuing a new version supersedes the previous quote.</p>
                  <div className="mt-4 space-y-2.5">
                    {lines.map((l, idx) => (
                      <div key={idx} className="grid gap-2 sm:grid-cols-12">
                        <select
                          value={l.itemType}
                          onChange={(e) => setLines(lines.map((x, i) => (i === idx ? { ...x, itemType: e.target.value as DraftLine["itemType"] } : x)))}
                          className="input-field text-xs sm:col-span-3"
                        >
                          <option value="HALL_RENT">Hall Rent</option>
                          <option value="ROOM_NIGHT">Room Night</option>
                          <option value="EXTRA">Extra</option>
                          <option value="EXCLUSION">Exclusion</option>
                          <option value="UNKNOWN_CHARGE">Unknown / TBD</option>
                        </select>
                        <input value={l.label} onChange={(e) => setLines(lines.map((x, i) => (i === idx ? { ...x, label: e.target.value } : x)))} placeholder="Description" className="input-field text-xs sm:col-span-3" />
                        <input type="number" min={1} value={l.quantity} onChange={(e) => setLines(lines.map((x, i) => (i === idx ? { ...x, quantity: Number(e.target.value) || 1 } : x)))} placeholder="Qty" className="input-field text-xs sm:col-span-2" />
                        <input type="number" min={1} value={l.nights} onChange={(e) => setLines(lines.map((x, i) => (i === idx ? { ...x, nights: Number(e.target.value) || 1 } : x)))} placeholder="Nights" className="input-field text-xs sm:col-span-1" />
                        <input type="number" min={0} value={l.unitPriceRupees} onChange={(e) => setLines(lines.map((x, i) => (i === idx ? { ...x, unitPriceRupees: e.target.value } : x)))} placeholder="Rate (₹)" disabled={l.itemType === "UNKNOWN_CHARGE" || l.itemType === "EXCLUSION"} className="input-field text-xs sm:col-span-2 disabled:bg-stone-100" />
                        <button type="button" onClick={() => setLines(lines.filter((_, i) => i !== idx))} disabled={lines.length === 1} className="btn-secondary flex items-center justify-center sm:col-span-1" aria-label="Remove line">
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    ))}
                  </div>
                  <div className="mt-3 grid gap-2 sm:grid-cols-3">
                    <input value={exclusions} onChange={(e) => setExclusions(e.target.value)} placeholder="Exclusions summary" className="input-field text-xs" />
                    <input value={cancelTerms} onChange={(e) => setCancelTerms(e.target.value)} placeholder="Cancellation terms" className="input-field text-xs" />
                    <input value={validDays} type="number" min={1} onChange={(e) => setValidDays(e.target.value)} placeholder="Valid days" className="input-field text-xs" />
                  </div>
                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
                    <button type="button" onClick={() => setLines([...lines, { itemType: "EXTRA", label: "", quantity: 1, nights: 1, unitPriceRupees: "" }])} className="btn-secondary px-3 py-1.5 text-xs">
                      + Add Line Item
                    </button>
                    <input value={changeSummary} onChange={(e) => setChangeSummary(e.target.value)} placeholder="Revision note (optional)" className="input-field max-w-xs text-xs" />
                    <button onClick={() => issueQuoteMut.mutate()} disabled={issueQuoteMut.isPending} className="btn-primary px-4 py-2 text-xs">
                      {issueQuoteMut.isPending ? "Sending…" : "Send Quote Revision"}
                    </button>
                  </div>
                </div>

                {(quotesQ.data ?? []).length > 0 && (
                  <div className="space-y-3">
                    {quotesQ.data?.map((q) => <QuoteBreakdown key={q.id} quote={q} />)}
                  </div>
                )}

                <div className="card-elevated p-5">
                  <h3 className="font-display text-lg font-semibold">Enquiry Thread</h3>
                  <div className="mt-3 max-h-56 space-y-2 overflow-y-auto">
                    {(messagesQ.data ?? []).map((m) => (
                      <div key={m.id} className={`rounded-lg p-3 text-xs ${m.visibility === "INTERNAL_NOTE" ? "border border-amber-200 bg-amber-50" : "bg-[#f7f3ec]"}`}>
                        <div className="flex justify-between font-semibold">
                          <span>{m.senderName} {m.visibility === "INTERNAL_NOTE" ? "(Internal note — hidden from customer)" : ""}</span>
                          <span className="font-normal text-[#6f6876]">{formatDateTime(m.createdAt)}</span>
                        </div>
                        <p className="mt-1">{m.body}</p>
                      </div>
                    ))}
                  </div>
                  <div className="mt-3 flex flex-wrap gap-2">
                    <select value={replyVis} onChange={(e) => setReplyVis(e.target.value as "PUBLIC_REPLY" | "INTERNAL_NOTE")} className="input-field max-w-[160px] text-xs">
                      <option value="PUBLIC_REPLY">Public reply</option>
                      <option value="INTERNAL_NOTE">Internal note</option>
                    </select>
                    <input value={replyText} onChange={(e) => setReplyText(e.target.value)} placeholder="Type message…" className="input-field flex-1 text-xs" />
                    <button onClick={() => replyMut.mutate()} disabled={!replyText.trim()} className="btn-primary inline-flex items-center gap-1 px-4 text-xs">
                      <Send className="h-3.5 w-3.5" /> Post
                    </button>
                  </div>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* Bookings, Confirm/Decline & Atomic Reschedule (5B.11) */}
      {tab === "bookings" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-3">
          <div className="card-elevated h-fit p-5">
            <h3 className="font-display inline-flex items-center gap-2 text-xl font-semibold">
              <Plus className="h-4 w-4 text-[#c25c16]" /> Block Offline Booking
            </h3>
            <p className="mt-1 text-xs text-[#5a5361]">Immediately blocks the same resource online.</p>
            <div className="mt-4 space-y-3">
              <select value={offResId || resourcesQ.data?.[0]?.id || ""} onChange={(e) => setOffResId(e.target.value)} className="input-field">
                {(resourcesQ.data ?? []).map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
              </select>
              <input value={offName} onChange={(e) => setOffName(e.target.value)} placeholder="Customer name" className="input-field" />
              <input value={offPhone} onChange={(e) => setOffPhone(e.target.value)} placeholder="Phone number" className="input-field" />
              <input type="date" value={offDate} onChange={(e) => setOffDate(e.target.value)} className="input-field" />
              <button onClick={() => offlineMut.mutate()} disabled={!offName || offlineMut.isPending} className="btn-primary w-full py-2 text-sm">
                Block Date &amp; Record Booking
              </button>
            </div>
          </div>

          <div className="space-y-3 lg:col-span-2">
            {(bookingsQ.data ?? []).length === 0 ? (
              <div className="card-elevated p-10 text-center text-sm text-[#5a5361]">No bookings recorded yet.</div>
            ) : (
              bookingsQ.data?.map((b) => (
                <div key={b.id} className="card-elevated p-4 text-sm">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-xs font-bold text-[#6f6876]">{b.bookingReference}</span>
                        <StatusBadge status={b.source} />
                        <StatusBadge status={b.status} />
                      </div>
                      <p className="mt-1 font-semibold">{b.resourceName} — {b.offlineCustomerName || "Online Customer"}</p>
                      <p className="text-xs text-[#5a5361]">{formatDateTime(b.startAt)}</p>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      {b.status === "TEMPORARILY_HELD" && (
                        <>
                          <button onClick={() => confirmMut.mutate(b.id)} disabled={confirmMut.isPending} className="btn-primary px-3 py-1.5 text-xs">
                            Confirm
                          </button>
                          <button onClick={() => declineMut.mutate(b.id)} disabled={declineMut.isPending} className="btn-secondary px-3 py-1.5 text-xs text-rose-700">
                            Decline
                          </button>
                        </>
                      )}
                      {["TEMPORARILY_HELD", "CONFIRMED"].includes(b.status) && (
                        <button
                          onClick={() => setReschedBookingId(reschedBookingId === b.id ? null : b.id)}
                          className="btn-secondary inline-flex items-center gap-1 px-3 py-1.5 text-xs"
                        >
                          <CalendarClock className="h-3.5 w-3.5 text-[#c25c16]" /> Reschedule
                        </button>
                      )}
                    </div>
                  </div>
                  {reschedBookingId === b.id && (
                    <div className="mt-3 flex flex-wrap items-end gap-2 border-t border-[#efe9df] pt-3">
                      <div>
                        <label className="text-[10px] font-semibold uppercase text-[#6f6876]">New Date</label>
                        <input type="date" value={reschedDate} onChange={(e) => setReschedDate(e.target.value)} className="input-field mt-1 py-1.5 text-xs" />
                      </div>
                      <div className="flex-1 min-w-[160px]">
                        <label className="text-[10px] font-semibold uppercase text-[#6f6876]">Reason</label>
                        <input value={reschedReason} onChange={(e) => setReschedReason(e.target.value)} className="input-field mt-1 py-1.5 text-xs" />
                      </div>
                      <button
                        onClick={() => reschedMut.mutate(b)}
                        disabled={reschedMut.isPending}
                        className="btn-primary px-4 py-1.5 text-xs"
                      >
                        {reschedMut.isPending ? "Moving…" : "Confirm Move"}
                      </button>
                    </div>
                  )}
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {/* Visual Month Calendar, Seating Layouts & Stock Revisions */}
      {tab === "calendar" && (
        <div className="mt-6 space-y-6">
          {activeCalResource && (
            <div className="grid gap-6 lg:grid-cols-12">
              <div className="lg:col-span-7">
                <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                  <span className="text-xs font-semibold uppercase tracking-wider text-[#6f6876]">Viewing Calendar For</span>
                  <select
                    value={activeCalResource.id}
                    onChange={(e) => setCalResId(e.target.value)}
                    className="input-field max-w-xs py-1.5 text-xs"
                  >
                    {(resourcesQ.data ?? []).map((r) => (
                      <option key={r.id} value={r.id}>{r.name}</option>
                    ))}
                  </select>
                </div>
                <AvailabilityCalendar resourceId={activeCalResource.id} />
              </div>
              <div className="card-elevated h-fit p-5 lg:col-span-5">
                <h3 className="font-display mb-3 text-xl font-semibold">{activeCalResource.name}</h3>
                <ResourceLayoutsPanel resourceId={activeCalResource.id} editable />
              </div>
            </div>
          )}

          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {(resourcesQ.data ?? []).map((r) => {
              const edit = stockEdits[r.id] || { val: String(r.totalCapacity), reason: "" };
              return (
                <div key={r.id} className="card-elevated p-5">
                  <div className="flex items-center justify-between">
                    <CalendarDays className="h-5 w-5 text-[#c25c16]" />
                    <span className="rounded-full bg-[#f5f1e9] px-2.5 py-0.5 text-[11px] font-semibold">
                      {r.exclusive ? "Exclusive Lock" : `Pool: ${r.totalCapacity}`}
                    </span>
                  </div>
                  <h3 className="font-display mt-3 text-xl font-semibold">{r.name}</h3>
                  <p className="mt-1 text-xs text-[#5a5361]">{r.resourceType} · Setup {r.setupBufferMinutes}m / Teardown {r.teardownBufferMinutes}m</p>
                  {!r.exclusive && (
                    <div className="mt-3 space-y-2 border-t border-[#efe9df] pt-3">
                      <div className="flex gap-2">
                        <input type="number" min={0} value={edit.val} onChange={(e) => setStockEdits({ ...stockEdits, [r.id]: { ...edit, val: e.target.value } })} className="input-field w-24 text-xs" />
                        <input value={edit.reason} onChange={(e) => setStockEdits({ ...stockEdits, [r.id]: { ...edit, reason: e.target.value } })} placeholder="Reason" className="input-field flex-1 text-xs" />
                      </div>
                      <button
                        onClick={() => stockMut.mutate({ id: r.id, newStock: Number(edit.val), reason: edit.reason || "Inventory adjustment" })}
                        className="btn-secondary w-full py-1.5 text-xs"
                      >
                        Save Stock Revision
                      </button>
                    </div>
                  )}
                  <div className="mt-3 flex gap-2">
                    <button onClick={() => verifyCalMut.mutate(r.id)} className="btn-secondary flex-1 py-1.5 text-xs">
                      Verify Freshness
                    </button>
                    <button onClick={() => lifecycleMut.mutate({ id: r.id, status: "RETIRED" })} className="btn-secondary px-3 py-1.5 text-xs text-rose-700">
                      Retire
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Branches & Quote-Only Service Packages (2.05) */}
      {tab === "setup" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-2">
          <div className="card-elevated p-6">
            <h3 className="font-display inline-flex items-center gap-2 text-xl font-semibold">
              <Building2 className="h-5 w-5 text-[#c25c16]" /> Branches &amp; Locations
            </h3>
            <div className="mt-4 space-y-2">
              {(profileQ.data?.branches ?? []).length === 0 ? (
                <p className="text-xs text-[#6f6876]">No extra branches added yet.</p>
              ) : (
                profileQ.data?.branches.map((br) => (
                  <div key={br.id} className="rounded-xl border border-[#e6decb] bg-[#faf7f0] p-3 text-xs">
                    <p className="font-semibold text-[#141118]">{br.name} {br.primary ? "(Primary)" : ""}</p>
                    <p className="text-[#5a5361]">{br.addressLine}, {br.city}, {br.state}</p>
                  </div>
                ))
              )}
            </div>
            <div className="mt-4 space-y-2.5 border-t border-[#efe9df] pt-4">
              <input value={brName} onChange={(e) => setBrName(e.target.value)} placeholder="Branch name" className="input-field text-xs" />
              <div className="grid grid-cols-2 gap-2">
                <input value={brCity} onChange={(e) => setBrCity(e.target.value)} placeholder="City" className="input-field text-xs" />
                <input value={brState} onChange={(e) => setBrState(e.target.value)} placeholder="State" className="input-field text-xs" />
              </div>
              <input value={brAddr} onChange={(e) => setBrAddr(e.target.value)} placeholder="Address line" className="input-field text-xs" />
              <input value={brPhone} onChange={(e) => setBrPhone(e.target.value)} placeholder="Phone (optional)" className="input-field text-xs" />
              <button onClick={() => branchMut.mutate()} disabled={!brName || !brAddr || branchMut.isPending} className="btn-primary w-full py-2 text-xs">
                Add Branch
              </button>
            </div>
          </div>

          <div className="card-elevated p-6">
            <h3 className="font-display inline-flex items-center gap-2 text-xl font-semibold">
              <PackagePlus className="h-5 w-5 text-[#0d5a4b]" /> Service Packages (Quote-Only)
            </h3>
            <div className="mt-4 space-y-2">
              {(profileQ.data?.packages ?? []).map((p) => (
                <div key={p.id} className="rounded-xl border border-[#e6decb] bg-[#faf7f0] p-3 text-xs">
                  <div className="flex justify-between font-semibold">
                    <span>{p.name}</span>
                    <span className="text-[#0d5a4b]">Quote on request</span>
                  </div>
                  {p.description && <p className="mt-1 text-[#5a5361]">{p.description}</p>}
                </div>
              ))}
            </div>
            <div className="mt-4 space-y-2.5 border-t border-[#efe9df] pt-4">
              <input value={pkgName} onChange={(e) => setPkgName(e.target.value)} placeholder="Package name" className="input-field text-xs" />
              <textarea rows={2} value={pkgDesc} onChange={(e) => setPkgDesc(e.target.value)} placeholder="Scope & inclusions summary" className="input-field text-xs" />
              <input type="number" min={1} value={pkgMaxGuests} onChange={(e) => setPkgMaxGuests(e.target.value)} placeholder="Max guests" className="input-field text-xs" />
              <button onClick={() => packageMut.mutate()} disabled={!pkgName || packageMut.isPending} className="btn-primary w-full py-2 text-xs">
                Publish Quote-Only Package
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Team Directory & Staff Invitations */}
      {tab === "team" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-2">
          <div className="space-y-4">
            <div className="card-elevated space-y-3 p-5">
              <h3 className="font-display text-xl font-semibold">Invite Staff Member</h3>
              <p className="text-xs text-[#5a5361]">Generates an expiring single-use invitation tied to your business.</p>
              <input value={inviteEmail} onChange={(e) => setInviteEmail(e.target.value)} type="email" placeholder="Staff email address" className="input-field" />
              <input value={inviteRole} onChange={(e) => setInviteRole(e.target.value)} placeholder="Role title" className="input-field" />
              <button onClick={() => inviteMut.mutate()} disabled={!inviteEmail || inviteMut.isPending} className="btn-primary w-full py-2 text-sm">
                Create Invitation
              </button>
            </div>
            <div className="space-y-2">
              {(invitesQ.data ?? []).map((inv) => (
                <div key={inv.id} className="card-elevated flex flex-wrap items-center justify-between gap-2 p-4 text-sm">
                  <div>
                    <p className="font-semibold">{inv.contact_email}</p>
                    <p className="text-xs text-[#5a5361]">{inv.role_title} · Expires {formatDate(inv.expires_at)}</p>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusBadge status={inv.status} />
                    {inv.status === "PENDING" && (
                      <button onClick={() => revokeMut.mutate(inv.id)} className="btn-secondary px-3 py-1 text-xs text-rose-700">
                        Revoke
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="space-y-4">
            <div className="card-elevated space-y-3 p-5">
              <h3 className="font-display text-xl font-semibold">Team Directory</h3>
              <div className="grid gap-2 sm:grid-cols-2">
                <input value={staffName} onChange={(e) => setStaffName(e.target.value)} placeholder="Full name" className="input-field text-xs" />
                <input value={staffRole} onChange={(e) => setStaffRole(e.target.value)} placeholder="Role title" className="input-field text-xs" />
              </div>
              <input value={staffPhone} onChange={(e) => setStaffPhone(e.target.value)} placeholder="Phone (optional)" className="input-field text-xs" />
              <button onClick={() => staffMut.mutate()} disabled={!staffName || staffMut.isPending} className="btn-secondary w-full py-2 text-xs">
                Add to Directory
              </button>
            </div>
            <div className="space-y-2">
              {(staffQ.data ?? []).map((s) => (
                <div key={s.id} className="card-elevated flex items-center justify-between p-4 text-sm">
                  <div>
                    <p className="font-semibold">{s.fullName}</p>
                    <p className="text-xs text-[#5a5361]">{s.roleTitle}{s.phone ? ` · ${s.phone}` : ""}</p>
                  </div>
                  <StatusBadge status={s.active ? "ACTIVE" : "INACTIVE"} />
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Plan Features (no billing/prices shown) */}
      {tab === "subscription" && (
        <div className="mt-6 grid gap-4 md:grid-cols-2 lg:grid-cols-4">
          {(plansQ.data ?? []).map((p) => (
            <TiltCard key={p.code} maxDeg={4} className="card-elevated flex flex-col p-5">
              <h3 className="font-display text-2xl font-semibold">{p.name}</h3>
              <p className="mt-2 text-xs text-[#5a5361]">{p.description}</p>
              <ul className="mt-4 flex-1 space-y-1 text-xs text-[#4f4957]">
                {safeJsonArray(p.entitlements_json).map((e) => <li key={e}>✓ {e.replaceAll("_", " ")}</li>)}
              </ul>
              <span className="mt-5 inline-flex justify-center rounded-xl border border-[#e6decb] bg-[#f7f3ec] py-2 text-xs font-semibold text-[#5a5361]">
                {curSubQ.data?.plan_code === p.code ? "Current Plan" : "Pilot Request"}
              </span>
            </TiltCard>
          ))}
        </div>
      )}
    </div>
  );
}
