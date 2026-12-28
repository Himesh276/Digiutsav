"use client";

import { useEffect, useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { ArrowLeft, ArrowRight, CheckCircle2, Store } from "lucide-react";
import { api } from "@/lib/api";
import type { Category, VendorDetail } from "@/types/api";

const DRAFT_KEY = "digiutsav_vendor_onboarding_draft";

interface OnboardingDraft {
  step: number;
  businessName: string;
  tagline: string;
  description: string;
  primaryCategoryId: string;
  city: string;
  state: string;
  addressLine: string;
  postalCode: string;
  contactEmail: string;
  contactPhone: string;
  gstin: string;
  maxGuestCapacity: string;
}

const EMPTY_DRAFT: OnboardingDraft = {
  step: 1,
  businessName: "",
  tagline: "",
  description: "",
  primaryCategoryId: "",
  city: "Hyderabad",
  state: "Telangana",
  addressLine: "",
  postalCode: "",
  contactEmail: "",
  contactPhone: "",
  gstin: "",
  maxGuestCapacity: "500",
};

/**
 * Resumable 3-step vendor onboarding wizard (features 2.01–2.04).
 * Saves draft progress locally so vendors never lose entries before submitting to PostgreSQL.
 */
export function VendorOnboardingWizard({ onCompleted }: { onCompleted: () => void }) {
  const [draft, setDraft] = useState<OnboardingDraft>(EMPTY_DRAFT);
  const [err, setErr] = useState<string | null>(null);
  const [hydrated, setHydrated] = useState(false);

  useEffect(() => {
    try {
      const raw = localStorage.getItem(DRAFT_KEY);
      if (raw) setDraft({ ...EMPTY_DRAFT, ...JSON.parse(raw) });
    } catch {
      // ignore corrupted draft
    }
    setHydrated(true);
  }, []);

  useEffect(() => {
    if (!hydrated) return;
    try {
      localStorage.setItem(DRAFT_KEY, JSON.stringify(draft));
    } catch {
      // ignore storage quota errors
    }
  }, [draft, hydrated]);

  const categoriesQ = useQuery({
    queryKey: ["categories"],
    queryFn: () => api.get<Category[]>("/categories"),
  });

  const submitMut = useMutation({
    mutationFn: () =>
      api.post<VendorDetail>("/vendor/onboarding", {
        businessName: draft.businessName.trim(),
        tagline: draft.tagline.trim() || undefined,
        description: draft.description.trim() || undefined,
        primaryCategoryId: draft.primaryCategoryId || categoriesQ.data?.[0]?.id,
        city: draft.city.trim(),
        state: draft.state.trim() || "Telangana",
        addressLine: draft.addressLine.trim() || undefined,
        postalCode: draft.postalCode.trim() || undefined,
        contactEmail: draft.contactEmail.trim() || undefined,
        contactPhone: draft.contactPhone.trim() || undefined,
        gstin: draft.gstin.trim() || undefined,
        startingPricePaise: 0,
        maxGuestCapacity: Math.max(0, Number(draft.maxGuestCapacity) || 0),
        amenitiesJson: "[]",
      }),
    onSuccess: () => {
      try {
        localStorage.removeItem(DRAFT_KEY);
      } catch {
        // ignore
      }
      onCompleted();
    },
    onError: (e) => setErr(e instanceof Error ? e.message : "Could not submit vendor profile."),
  });

  const setField = <K extends keyof OnboardingDraft>(k: K, v: OnboardingDraft[K]) =>
    setDraft((prev) => ({ ...prev, [k]: v }));

  const canNext1 = draft.businessName.trim().length >= 2 && Boolean(draft.primaryCategoryId || categoriesQ.data?.[0]?.id);
  const canNext2 = draft.city.trim().length >= 2;

  return (
    <div className="mx-auto max-w-3xl px-4 py-12 sm:px-6">
      <div className="card-elevated overflow-hidden">
        <div className="bg-motion-hero relative p-7 text-white">
          <div className="bg-arch-grid pointer-events-none absolute inset-0 opacity-60" />
          <div className="relative flex items-center gap-3">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#c25c16]">
              <Store className="h-5 w-5" />
            </span>
            <div>
              <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-[#f2b380]">
                Resumable Onboarding
              </p>
              <h1 className="font-display text-2xl font-semibold">Launch your vendor workspace</h1>
            </div>
          </div>
          <div className="relative mt-6 grid grid-cols-3 gap-2">
            {[
              [1, "Business Basics"],
              [2, "Location & Capacity"],
              [3, "Review & Submit"],
            ].map(([n, label]) => (
              <div
                key={String(n)}
                className={`rounded-lg border px-3 py-2 text-xs font-semibold transition ${
                  draft.step === n
                    ? "border-[#e07b2c] bg-white/15 text-white"
                    : draft.step > Number(n)
                    ? "border-emerald-400/40 bg-emerald-500/15 text-emerald-200"
                    : "border-white/10 bg-white/5 text-[#b5adbe]"
                }`}
              >
                {n}. {label}
              </div>
            ))}
          </div>
        </div>

        <div className="p-6 sm:p-8">
          <p className="mb-5 text-xs text-[#6f6876]">
            Your draft auto-saves in this browser so you can resume anytime before submitting for admin verification.
          </p>

          {err && (
            <div className="mb-4 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-800">
              {err}
            </div>
          )}

          {draft.step === 1 && (
            <div className="space-y-4">
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">Business Name *</label>
                <input
                  value={draft.businessName}
                  onChange={(e) => setField("businessName", e.target.value)}
                  placeholder="e.g. Sri Lakshmi Convention Hall"
                  className="input-field mt-1"
                />
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">Primary Service Category *</label>
                <select
                  value={draft.primaryCategoryId || categoriesQ.data?.[0]?.id || ""}
                  onChange={(e) => setField("primaryCategoryId", e.target.value)}
                  className="input-field mt-1"
                >
                  {(categoriesQ.data ?? []).map((c) => (
                    <option key={c.id} value={c.id}>{c.name}</option>
                  ))}
                </select>
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">Tagline</label>
                <input
                  value={draft.tagline}
                  onChange={(e) => setField("tagline", e.target.value)}
                  placeholder="Short one-line summary"
                  className="input-field mt-1"
                />
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">Description</label>
                <textarea
                  rows={3}
                  value={draft.description}
                  onChange={(e) => setField("description", e.target.value)}
                  placeholder="Describe your venue, experience, halls, or services…"
                  className="input-field mt-1"
                />
              </div>
            </div>
          )}

          {draft.step === 2 && (
            <div className="grid gap-4 sm:grid-cols-2">
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">City *</label>
                <input value={draft.city} onChange={(e) => setField("city", e.target.value)} className="input-field mt-1" />
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">State</label>
                <input value={draft.state} onChange={(e) => setField("state", e.target.value)} className="input-field mt-1" />
              </div>
              <div className="sm:col-span-2">
                <label className="text-xs font-semibold text-[#3f3a45]">Street Address</label>
                <input value={draft.addressLine} onChange={(e) => setField("addressLine", e.target.value)} className="input-field mt-1" />
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">Postal Code</label>
                <input value={draft.postalCode} onChange={(e) => setField("postalCode", e.target.value)} className="input-field mt-1" />
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">Max Guest Capacity</label>
                <input type="number" min={0} value={draft.maxGuestCapacity} onChange={(e) => setField("maxGuestCapacity", e.target.value)} className="input-field mt-1" />
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">Contact Email</label>
                <input type="email" value={draft.contactEmail} onChange={(e) => setField("contactEmail", e.target.value)} className="input-field mt-1" />
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">Contact Phone</label>
                <input value={draft.contactPhone} onChange={(e) => setField("contactPhone", e.target.value)} className="input-field mt-1" />
              </div>
            </div>
          )}

          {draft.step === 3 && (
            <div className="space-y-4">
              <div className="rounded-xl border border-[#e6decb] bg-[#faf7f0] p-4 text-sm">
                <p className="font-display text-xl font-semibold text-[#141118]">{draft.businessName}</p>
                <p className="mt-1 text-xs text-[#5a5361]">
                  {draft.city}, {draft.state} · Up to {draft.maxGuestCapacity || 0} guests
                </p>
                {draft.tagline && <p className="mt-2 text-xs text-[#4c4552]">{draft.tagline}</p>}
              </div>
              <div>
                <label className="text-xs font-semibold text-[#3f3a45]">GSTIN (optional)</label>
                <input value={draft.gstin} onChange={(e) => setField("gstin", e.target.value)} placeholder="Optional business tax ID" className="input-field mt-1" />
              </div>
              <div className="flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs text-emerald-900">
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
                <span>Free plan activated automatically (₹0/month). No payment information required. Your profile enters admin review upon submission.</span>
              </div>
            </div>
          )}

          <div className="mt-7 flex flex-wrap items-center justify-between gap-3 border-t border-[#efe9df] pt-5">
            {draft.step > 1 ? (
              <button
                type="button"
                onClick={() => setField("step", draft.step - 1)}
                className="btn-secondary inline-flex items-center gap-1.5 px-4 py-2 text-sm"
              >
                <ArrowLeft className="h-4 w-4" /> Back
              </button>
            ) : (
              <span />
            )}

            {draft.step < 3 ? (
              <button
                type="button"
                disabled={(draft.step === 1 && !canNext1) || (draft.step === 2 && !canNext2)}
                onClick={() => setField("step", draft.step + 1)}
                className="btn-primary inline-flex items-center gap-1.5 px-5 py-2 text-sm"
              >
                Continue <ArrowRight className="h-4 w-4" />
              </button>
            ) : (
              <button
                type="button"
                disabled={submitMut.isPending}
                onClick={() => submitMut.mutate()}
                className="btn-primary inline-flex items-center gap-1.5 px-5 py-2 text-sm"
              >
                {submitMut.isPending ? "Submitting…" : "Submit for Verification"}
                <CheckCircle2 className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
