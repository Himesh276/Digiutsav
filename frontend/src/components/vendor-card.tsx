"use client";

import Link from "next/link";
import { MapPin, Users, ShieldCheck, Megaphone, Star, ArrowUpRight } from "lucide-react";
import type { VendorSummary } from "@/types/api";
import { BRAND } from "@/lib/brand";
import { formatINR } from "@/lib/format";
import { api } from "@/lib/api";
import { TiltCard } from "@/components/ui/tilt-card";

export function VendorCard({ vendor }: { vendor: VendorSummary }) {
  const handleClick = () => {
    if (vendor.isSponsored && vendor.activeCampaignId) {
      api.post(`/discovery/ads/${vendor.activeCampaignId}/track`, { eventType: "CLICK" }).catch(() => {});
    }
  };

  return (
    <TiltCard maxDeg={4.5} className="card-elevated group flex flex-col">
      <Link
        href={`/vendors/${vendor.slug}`}
        onClick={handleClick}
        className="flex h-full flex-col"
      >
        <div className="relative h-52 w-full overflow-hidden bg-[#efe8da]">
          {vendor.coverImageUrl ? (
            <img
              src={vendor.coverImageUrl}
              alt={vendor.businessName}
              className="h-full w-full object-cover transition-transform duration-500 ease-out group-hover:scale-105"
            />
          ) : (
            <div className="bg-arch-grid-light flex h-full items-center justify-center text-sm text-[#7a7380]">
              No photo uploaded yet
            </div>
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[#141118]/55 via-transparent to-transparent" />
          <div className="absolute left-3 top-3 flex flex-wrap gap-1.5">
            {vendor.isSponsored && (
              <span className="inline-flex items-center gap-1 rounded-full bg-[#141118]/85 px-2.5 py-1 text-[10px] font-semibold uppercase tracking-wider text-amber-300 backdrop-blur-md">
                <Megaphone className="h-3 w-3" />
                Sponsored
              </span>
            )}
            {vendor.verificationStatus === "APPROVED" && (
              <span className="inline-flex items-center gap-1 rounded-full bg-[#0d5a4b]/92 px-2.5 py-1 text-[10px] font-semibold uppercase tracking-wider text-white backdrop-blur-md">
                <ShieldCheck className="h-3 w-3" />
                Verified
              </span>
            )}
          </div>
          <span className="absolute bottom-3 left-3 rounded-full border border-white/40 bg-white/92 px-2.5 py-1 text-[11px] font-semibold text-[#141118] shadow-sm backdrop-blur-sm">
            {vendor.categoryName}
          </span>
        </div>

        <div className="flex flex-1 flex-col p-5">
          <div className="flex items-start justify-between gap-2">
            <h3 className="font-display text-lg font-semibold leading-snug text-[#141118] transition-colors group-hover:text-[#c25c16]">
              {vendor.businessName}
            </h3>
            {vendor.reviewCount > 0 ? (
              <span className="inline-flex shrink-0 items-center gap-1 rounded-md bg-[#fdf2e8] px-2 py-0.5 text-xs font-bold text-[#c25c16]">
                <Star className="h-3 w-3 fill-[#c25c16]" />
                {Number(vendor.ratingAvg).toFixed(1)}
              </span>
            ) : (
              <span className="shrink-0 rounded-md border border-[#e6decb] bg-[#f8f5ef] px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-[#6b6472]">
                New
              </span>
            )}
          </div>

          <p className="mt-1.5 line-clamp-2 text-sm leading-relaxed text-[#5a5361]">
            {vendor.tagline || "Verified event service provider."}
          </p>

          <div className="mt-4 flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-[#5a5361]">
            <span className="inline-flex items-center gap-1">
              <MapPin className="h-3.5 w-3.5 text-[#c25c16]" />
              {vendor.city}, {vendor.state}
            </span>
            {vendor.maxGuestCapacity > 0 && (
              <span className="inline-flex items-center gap-1">
                <Users className="h-3.5 w-3.5 text-[#0d5a4b]" />
                Up to {vendor.maxGuestCapacity.toLocaleString("en-IN")} guests
              </span>
            )}
          </div>

          <div className="mt-auto flex items-end justify-between border-t border-[#efe9df] pt-4">
            {BRAND.showPricing ? (
              <div>
                <p className="text-[10px] font-semibold uppercase tracking-wider text-[#7a7380]">Starting from</p>
                <p className="text-lg font-bold text-[#141118]">
                  {formatINR(vendor.startingPricePaise)}
                </p>
              </div>
            ) : (
              <div>
                <p className="text-[10px] font-semibold uppercase tracking-wider text-[#7a7380]">Quotation</p>
                <p className="text-sm font-semibold text-[#141118]">Price on request</p>
              </div>
            )}
            <span className="inline-flex items-center gap-1 text-xs font-semibold text-[#c25c16] transition-transform group-hover:translate-x-0.5">
              Live calendar <ArrowUpRight className="h-3.5 w-3.5" />
            </span>
          </div>
        </div>
      </Link>
    </TiltCard>
  );
}
