import Link from "next/link";
import { MapPin, Users, ShieldCheck, Megaphone, Star } from "lucide-react";
import type { VendorSummary } from "@/types/api";
import { BRAND } from "@/lib/brand";
import { formatINR } from "@/lib/format";
import { api } from "@/lib/api";

export function VendorCard({ vendor }: { vendor: VendorSummary }) {
  const handleClick = () => {
    if (vendor.isSponsored && vendor.activeCampaignId) {
      api.post(`/discovery/ads/${vendor.activeCampaignId}/track`, { eventType: "CLICK" }).catch(() => {});
    }
  };

  return (
    <Link
      href={`/vendors/${vendor.slug}`}
      onClick={handleClick}
      className="card-elevated group flex flex-col overflow-hidden transition-all duration-200 hover:-translate-y-0.5 hover:shadow-lg"
    >
      <div className="relative h-52 w-full overflow-hidden bg-[#f2ece1]">
        {vendor.coverImageUrl ? (
          <img
            src={vendor.coverImageUrl}
            alt={vendor.businessName}
            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full items-center justify-center text-sm text-[#7a7380]">
            No photo uploaded yet
          </div>
        )}
        <div className="absolute left-3 top-3 flex flex-wrap gap-1.5">
          {vendor.isSponsored && (
            <span className="inline-flex items-center gap-1 rounded-full bg-[#18151c]/85 px-2.5 py-1 text-[10px] font-semibold uppercase tracking-wider text-amber-300 backdrop-blur-sm">
              <Megaphone className="h-3 w-3" />
              Sponsored
            </span>
          )}
          {vendor.verificationStatus === "APPROVED" && (
            <span className="inline-flex items-center gap-1 rounded-full bg-[#0f5c4d]/90 px-2.5 py-1 text-[10px] font-semibold uppercase tracking-wider text-white backdrop-blur-sm">
              <ShieldCheck className="h-3 w-3" />
              Verified
            </span>
          )}
        </div>
        <span className="absolute bottom-3 left-3 rounded-full bg-white/95 px-2.5 py-1 text-[11px] font-semibold text-[#18151c] shadow-sm">
          {vendor.categoryName}
        </span>
      </div>

      <div className="flex flex-1 flex-col p-5">
        <div className="flex items-start justify-between gap-2">
          <h3 className="font-display text-lg font-semibold leading-snug text-[#18151c] group-hover:text-[#c2621a]">
            {vendor.businessName}
          </h3>
          {vendor.reviewCount > 0 ? (
            <span className="inline-flex shrink-0 items-center gap-1 rounded-md bg-[#fdf3ea] px-2 py-0.5 text-xs font-bold text-[#c2621a]">
              <Star className="h-3 w-3 fill-[#c2621a]" />
              {Number(vendor.ratingAvg).toFixed(1)}
            </span>
          ) : (
            <span className="shrink-0 rounded-md bg-stone-100 px-2 py-0.5 text-[11px] font-medium text-stone-600">
              New
            </span>
          )}
        </div>

        <p className="mt-1.5 line-clamp-2 text-sm text-[#5f5966]">
          {vendor.tagline || "Verified event service provider."}
        </p>

        <div className="mt-4 flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-[#5f5966]">
          <span className="inline-flex items-center gap-1">
            <MapPin className="h-3.5 w-3.5 text-[#c2621a]" />
            {vendor.city}, {vendor.state}
          </span>
          {vendor.maxGuestCapacity > 0 && (
            <span className="inline-flex items-center gap-1">
              <Users className="h-3.5 w-3.5 text-[#0f5c4d]" />
              Up to {vendor.maxGuestCapacity.toLocaleString("en-IN")} guests
            </span>
          )}
        </div>

        <div className="mt-auto flex items-end justify-between border-t border-[#efe9df] pt-4">
          {BRAND.showPricing ? (
            <div>
              <p className="text-[11px] uppercase tracking-wider text-[#7a7380]">Starting from</p>
              <p className="text-lg font-bold text-[#18151c]">
                {formatINR(vendor.startingPricePaise)}
              </p>
            </div>
          ) : (
            <div>
              <p className="text-[11px] uppercase tracking-wider text-[#7a7380]">Quotation</p>
              <p className="text-sm font-semibold text-[#18151c]">Price on request</p>
            </div>
          )}
          <span className="text-xs font-semibold text-[#c2621a] group-hover:underline">
            Check availability →
          </span>
        </div>
      </div>
    </Link>
  );
}
