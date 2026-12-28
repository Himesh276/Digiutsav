"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { CalendarDays, CheckCircle2, Megaphone, Plus, ShieldCheck, AlertCircle } from "lucide-react";
import { api } from "@/lib/api";
import { useAuthUser } from "@/lib/use-auth-user";
import { formatDateTime, safeJsonArray } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";
import type { AvailabilityResource, Booking, VendorDetail } from "@/types/api";

export default function VendorPortalPage() {
  const qc = useQueryClient();
  const { user, ready } = useAuthUser();
  const [tab, setTab] = useState<"bookings" | "calendar" | "subscription" | "ads" | "team">("bookings");
  const [msg, setMsg] = useState<{ kind: "ok" | "err"; text: string } | null>(null);

  // Offline booking form (date-blocking synced to live online availability)
  const [offResId, setOffResId] = useState("");
  const [offName, setOffName] = useState("");
  const [offPhone, setOffPhone] = useState("");
  const [offDate, setOffDate] = useState(() => new Date(Date.now() + 20 * 86400000).toISOString().slice(0, 10));

  // Ad campaign form
  const [adTitle, setAdTitle] = useState("");
  const [adPkg, setAdPkg] = useState<"DAILY_BOOST" | "WEEKLY_BOOST" | "MONTHLY_BOOST">("WEEKLY_BOOST");

  // Staff form
  const [staffName, setStaffName] = useState("");
  const [staffRole, setStaffRole] = useState("");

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

  const plansQ = useQuery({
    queryKey: ["sub-plans"],
    queryFn: () => api.get<Array<{ code: string; name: string; description: string; entitlements_json: string }>>("/subscriptions/plans"),
  });

  const curSubQ = useQuery({
    queryKey: ["vendor-sub", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<{ plan_code: string; status: string }>(`/vendor/subscription?vendorId=${vendorId}`),
  });

  const adsQ = useQuery({
    queryKey: ["vendor-ads", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<Array<{ id: string; title: string; package_code: string; impressions: number; clicks: number; enquiries: number; status: string }>>(`/vendor/ads?vendorId=${vendorId}`),
  });

  const staffQ = useQuery({
    queryKey: ["vendor-staff", vendorId],
    enabled: Boolean(vendorId),
    queryFn: () => api.get<Array<{ id: string; fullName: string; roleTitle: string; phone?: string }>>(`/vendor/staff?vendorId=${vendorId}`),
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
      setMsg({ kind: "ok", text: "Offline booking saved! Online calendar immediately blocked for that date." });
      qc.invalidateQueries({ queryKey: ["vendor-bookings"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not add offline booking." }),
  });

  const adMut = useMutation({
    mutationFn: () =>
      api.post(`/vendor/ads?vendorId=${vendorId}`, {
        title: adTitle,
        packageCode: adPkg,
        targetCity: profileQ.data?.city,
      }),
    onSuccess: () => {
      setAdTitle("");
      setMsg({ kind: "ok", text: "Preview campaign created! Clearly labelled 'Sponsored' in matching searches." });
      qc.invalidateQueries({ queryKey: ["vendor-ads"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not create campaign." }),
  });

  const confirmMut = useMutation({
    mutationFn: (id: string) => api.post(`/vendor/bookings/${id}/confirm`, { reason: "Confirmed by vendor (no payment collected)" }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Reservation confirmed! Customer notified (no payment collected)." });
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

  const verifyCalMut = useMutation({
    mutationFn: (resourceId: string) => api.post(`/vendor/availability/resources/${resourceId}/verify`),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Calendar freshness verified for this resource." });
      qc.invalidateQueries({ queryKey: ["vendor-own-resources"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Verification failed." }),
  });

  const staffMut = useMutation({
    mutationFn: () =>
      api.post(`/vendor/staff?vendorId=${vendorId}`, { fullName: staffName, roleTitle: staffRole }),
    onSuccess: () => {
      setStaffName("");
      setStaffRole("");
      setMsg({ kind: "ok", text: "Team member added." });
      qc.invalidateQueries({ queryKey: ["vendor-staff"] });
    },
    onError: (err) => setMsg({ kind: "err", text: err instanceof Error ? err.message : "Could not add staff member." }),
  });

  if (!ready) {
    return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-[#5f5966]">Loading vendor portal…</div>;
  }

  if (!canAccess) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-20 text-center">
        <div className="card-elevated p-10">
          <h1 className="font-display text-3xl font-semibold">Vendor SaaS Portal</h1>
          <p className="mt-2 text-sm text-[#5f5966]">Sign in with a Vendor account (try the Demo Vendor button on Login) to manage bookings, live calendar, staff &amp; sponsored listings.</p>
          <Link href="/auth/login" className="btn-primary mt-6 inline-block px-6 py-2.5 text-sm">Sign in as Vendor</Link>
        </div>
      </div>
    );
  }

  if (profileQ.isError) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-20 text-center">
        <div className="card-elevated p-10">
          <h1 className="font-display text-2xl font-semibold">No vendor profile linked yet</h1>
          <p className="mt-2 text-sm text-[#5f5966]">
            Your account does not have a vendor business profile yet. Try the Demo Vendor account or complete vendor onboarding via the API.
          </p>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-[#0f5c4d]">Vendor Business Suite</p>
          <h1 className="font-display mt-1 text-3xl font-semibold">
            {profileQ.data?.businessName || "Vendor Dashboard"}
          </h1>
          {profileQ.data && (
            <div className="mt-2 flex flex-wrap items-center gap-2 text-xs">
              <StatusBadge status={profileQ.data.verificationStatus} />
              <span className="inline-flex items-center gap-1 rounded-full bg-[#ecf6f3] px-2.5 py-0.5 font-semibold text-[#0f5c4d]">
                <ShieldCheck className="h-3.5 w-3.5" /> KYC: {profileQ.data.kycStatus}
              </span>
              <span className="rounded-full bg-[#fdf3ea] px-2.5 py-0.5 font-semibold text-[#c2621a]">
                Plan: {curSubQ.data?.plan_code || "FREE"}
              </span>
            </div>
          )}
        </div>
        {profileQ.data && (
          <Link href={`/vendors/${profileQ.data.slug}`} className="btn-secondary px-4 py-2 text-sm">
            View public listing
          </Link>
        )}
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

      {/* Operational KPIs (no payment/price figures displayed until gateway integration) */}
      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Active Resources</p><p className="mt-1 text-2xl font-bold">{resourcesQ.data?.length ?? 0}</p></div>
        <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Bookings (Online + Offline)</p><p className="mt-1 text-2xl font-bold">{bookingsQ.data?.length ?? 0}</p></div>
        <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Staff Members</p><p className="mt-1 text-2xl font-bold">{staffQ.data?.length ?? 0}</p></div>
        <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Active Campaigns</p><p className="mt-1 text-2xl font-bold text-[#c2621a]">{(adsQ.data ?? []).filter((a) => a.status === "ACTIVE").length}</p></div>
      </div>

      <div className="mt-6 flex flex-wrap gap-2 border-b border-[#e8e1d5] pb-3">
        {(
          [
            ["bookings", "Online & Offline Bookings"],
            ["calendar", "Resources & Availability"],
            ["subscription", "Plan Entitlements"],
            ["ads", "Sponsored Listings"],
            ["team", "Staff"],
          ] as const
        ).map(([k, lbl]) => (
          <button
            key={k}
            onClick={() => setTab(k)}
            className={`rounded-xl px-4 py-2 text-sm font-semibold ${tab === k ? "bg-[#18151c] text-white" : "text-[#5f5966] hover:bg-[#f4efe6]"}`}
          >
            {lbl}
          </button>
        ))}
      </div>

      {tab === "bookings" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-3">
          <div className="card-elevated h-fit p-5">
            <h3 className="font-display text-xl font-semibold inline-flex items-center gap-2"><Plus className="h-4 w-4 text-[#c2621a]" /> Block Offline Booking</h3>
            <p className="mt-1 text-xs text-[#5f5966]">Instantly blocks the same resource online so customers cannot double-book.</p>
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
              <div className="card-elevated p-10 text-center text-sm text-[#5f5966]">No bookings yet. Add a walk-in booking or await online reservations.</div>
            ) : (
              bookingsQ.data?.map((b) => (
                <div key={b.id} className="card-elevated flex flex-wrap items-center justify-between gap-3 p-4 text-sm">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-xs font-bold text-[#6f6876]">{b.bookingReference}</span>
                      <StatusBadge status={b.source} />
                      <StatusBadge status={b.status} />
                    </div>
                    <p className="mt-1 font-semibold">{b.resourceName} — {b.offlineCustomerName || "Online Customer"}</p>
                    <p className="text-xs text-[#5f5966]">{formatDateTime(b.startAt)}</p>
                  </div>
                  {b.status === "TEMPORARILY_HELD" && (
                    <div className="flex items-center gap-2">
                      <button onClick={() => confirmMut.mutate(b.id)} disabled={confirmMut.isPending} className="btn-primary px-3 py-1.5 text-xs">
                        Confirm Reservation
                      </button>
                      <button onClick={() => declineMut.mutate(b.id)} disabled={declineMut.isPending} className="btn-secondary px-3 py-1.5 text-xs text-rose-700">
                        Decline
                      </button>
                    </div>
                  )}
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {tab === "calendar" && (
        <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {(resourcesQ.data ?? []).map((r) => (
            <div key={r.id} className="card-elevated p-5">
              <div className="flex items-center justify-between">
                <CalendarDays className="h-5 w-5 text-[#c2621a]" />
                <span className="rounded-full bg-[#f5f1e9] px-2.5 py-0.5 text-[11px] font-semibold">
                  {r.exclusive ? "Exclusive Lock" : `Pool: ${r.totalCapacity}`}
                </span>
              </div>
              <h3 className="font-display mt-3 text-xl font-semibold">{r.name}</h3>
              <p className="mt-1 text-xs text-[#5f5966]">{r.resourceType} · Setup {r.setupBufferMinutes}m / Teardown {r.teardownBufferMinutes}m</p>
              <button
                onClick={() => verifyCalMut.mutate(r.id)}
                disabled={verifyCalMut.isPending}
                className="btn-secondary mt-4 w-full py-1.5 text-xs"
              >
                Verify calendar is up to date
              </button>
            </div>
          ))}
        </div>
      )}

      {tab === "subscription" && (
        <div className="mt-6">
          <div className="mb-5 rounded-xl border border-[#e8e1d5] bg-[#f7f3ec] p-3.5 text-xs text-[#5f5966]">
            Subscription billing and pricing will be announced once payment integration launches. Basic availability calendars remain free on every tier.
          </div>
          <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-4">
            {(plansQ.data ?? []).map((p) => (
              <div key={p.code} className="card-elevated flex flex-col p-5">
                <h3 className="font-display text-2xl font-semibold">{p.name}</h3>
                <p className="mt-2 text-xs text-[#5f5966]">{p.description}</p>
                <ul className="mt-4 flex-1 space-y-1 text-xs text-[#4f4957]">
                  {safeJsonArray(p.entitlements_json).map((e) => <li key={e}>✓ {e.replaceAll("_", " ")}</li>)}
                </ul>
                <span className="mt-5 inline-flex justify-center rounded-xl border border-[#e8e1d5] bg-[#f7f3ec] py-2 text-xs font-semibold text-[#5f5966]">
                  {curSubQ.data?.plan_code === p.code ? "Current Plan" : "Billing Coming Soon"}
                </span>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === "ads" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-3">
          <div className="card-elevated h-fit p-5">
            <h3 className="font-display text-xl font-semibold inline-flex items-center gap-2"><Megaphone className="h-4 w-4 text-[#c2621a]" /> Sponsored Listing Preview</h3>
            <p className="mt-1 text-xs text-[#5f5966]">Clearly labelled Sponsored placements. Paid billing is disabled until payment integration is complete.</p>
            <div className="mt-4 space-y-3">
              <input value={adTitle} onChange={(e) => setAdTitle(e.target.value)} placeholder="Campaign title" className="input-field" />
              <select value={adPkg} onChange={(e) => setAdPkg(e.target.value as "DAILY_BOOST" | "WEEKLY_BOOST" | "MONTHLY_BOOST")} className="input-field">
                <option value="DAILY_BOOST">Daily Boost (1 day)</option>
                <option value="WEEKLY_BOOST">Weekly Boost (7 days)</option>
                <option value="MONTHLY_BOOST">Monthly Boost (30 days)</option>
              </select>
              <button onClick={() => adMut.mutate()} disabled={!adTitle || adMut.isPending} className="btn-primary w-full py-2 text-sm">
                Create Preview Campaign
              </button>
            </div>
          </div>
          <div className="space-y-3 lg:col-span-2">
            {(adsQ.data ?? []).map((a) => (
              <div key={a.id} className="card-elevated flex flex-wrap items-center justify-between gap-3 p-4 text-sm">
                <div>
                  <p className="font-semibold">{a.title}</p>
                  <p className="text-xs text-[#5f5966]">{a.package_code.replaceAll("_", " ")}</p>
                </div>
                <div className="flex items-center gap-4 text-xs">
                  <span>{a.impressions} impr</span>
                  <span>{a.clicks} clicks</span>
                  <span>{a.enquiries} leads</span>
                  <StatusBadge status={a.status} />
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === "team" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-3">
          <div className="card-elevated h-fit space-y-3 p-5">
            <h3 className="font-display text-xl font-semibold">Add Team Member</h3>
            <input value={staffName} onChange={(e) => setStaffName(e.target.value)} placeholder="Full name" className="input-field" />
            <input value={staffRole} onChange={(e) => setStaffRole(e.target.value)} placeholder="Role (e.g. Hall Supervisor)" className="input-field" />
            <button onClick={() => staffMut.mutate()} disabled={!staffName || !staffRole || staffMut.isPending} className="btn-primary w-full py-2 text-sm">Add Staff</button>
          </div>
          <div className="space-y-2 lg:col-span-2">
            {(staffQ.data ?? []).length === 0 ? (
              <div className="card-elevated p-8 text-center text-sm text-[#5f5966]">No staff records added yet.</div>
            ) : (
              staffQ.data?.map((s) => (
                <div key={s.id} className="card-elevated flex items-center justify-between p-4 text-sm">
                  <div><p className="font-semibold">{s.fullName}</p><p className="text-xs text-[#5f5966]">{s.roleTitle}</p></div>
                  <StatusBadge status="ACTIVE" />
                </div>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
}
