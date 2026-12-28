import Link from "next/link";
import { Compass } from "lucide-react";
import { BRAND } from "@/lib/brand";

export function Footer() {
  return (
    <footer className="relative mt-20 overflow-hidden border-t border-[#2d2734] bg-motion-hero text-[#e5dfd5]">
      <div className="bg-arch-grid pointer-events-none absolute inset-0 opacity-60" />
      <div className="relative mx-auto grid max-w-7xl gap-10 px-4 py-14 sm:grid-cols-2 sm:px-6 lg:grid-cols-4 lg:px-8">
        <div>
          <div className="flex items-center gap-2.5">
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-[#c25c16] text-white">
              <Compass className="h-4 w-4" />
            </span>
            <p className="font-display text-2xl font-semibold text-white">{BRAND.name}</p>
          </div>
          <p className="mt-3 text-sm leading-relaxed text-[#bdb5c4]">
            {BRAND.tagline}. Real-time resource availability, instant date holds, and versioned itemized quotes in one trusted platform.
          </p>
        </div>
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#e09356]">Marketplace</p>
          <ul className="mt-3 space-y-2 text-sm text-[#d4ccd8]">
            <li><Link href="/search" className="transition hover:text-white">Explore Vendors</Link></li>
            <li><Link href="/search?category=function-halls" className="transition hover:text-white">Function Halls</Link></li>
            <li><Link href="/search?category=catering" className="transition hover:text-white">Catering Services</Link></li>
            <li><Link href="/search?category=photography" className="transition hover:text-white">Photography</Link></li>
          </ul>
        </div>
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#e09356]">Portals</p>
          <ul className="mt-3 space-y-2 text-sm text-[#d4ccd8]">
            <li><Link href="/customer" className="transition hover:text-white">Customer Planning</Link></li>
            <li><Link href="/vendor" className="transition hover:text-white">Vendor SaaS Portal</Link></li>
            <li><Link href="/planner" className="transition hover:text-white">Event Planners</Link></li>
            <li><Link href="/admin" className="transition hover:text-white">Administration</Link></li>
          </ul>
        </div>
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#e09356]">Transparency</p>
          <p className="mt-3 text-sm text-[#bdb5c4]">
            Vendor-confirmed reservations without online payment collection in Release 2. Pricing is shared via itemized quotation directly by the vendor.
          </p>
          <p className="mt-3 font-mono text-xs text-[#9c93a3]">{BRAND.supportEmail}</p>
        </div>
      </div>
      <div className="relative border-t border-white/10 px-4 py-4 text-center text-xs text-[#9c93a3]">
        © {new Date().getFullYear()} {BRAND.name} · Java Spring Boot 4 + PostgreSQL 18 + Next.js 15
      </div>
    </footer>
  );
}
