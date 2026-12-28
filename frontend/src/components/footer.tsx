import Link from "next/link";
import { BRAND } from "@/lib/brand";

export function Footer() {
  return (
    <footer className="mt-20 border-t border-[#e8e1d5] bg-[#18151c] text-[#e5dfd5]">
      <div className="mx-auto grid max-w-7xl gap-10 px-4 py-14 sm:grid-cols-2 sm:px-6 lg:grid-cols-4 lg:px-8">
        <div>
          <p className="font-display text-2xl font-semibold text-white">{BRAND.name}</p>
          <p className="mt-3 text-sm leading-relaxed text-[#b8b0be]">
            {BRAND.tagline}. Real-time resource availability, instant date holds, and quote-based enquiries in one trusted platform.
          </p>
        </div>
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-[#d9772b]">Marketplace</p>
          <ul className="mt-3 space-y-2 text-sm text-[#d4ccd8]">
            <li><Link href="/search" className="hover:text-white">Search Vendors</Link></li>
            <li><Link href="/search?category=function-halls" className="hover:text-white">Function Halls</Link></li>
            <li><Link href="/search?category=catering" className="hover:text-white">Catering Services</Link></li>
            <li><Link href="/search?category=photography" className="hover:text-white">Photography</Link></li>
          </ul>
        </div>
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-[#d9772b]">Portals</p>
          <ul className="mt-3 space-y-2 text-sm text-[#d4ccd8]">
            <li><Link href="/customer" className="hover:text-white">Customer Planning</Link></li>
            <li><Link href="/vendor" className="hover:text-white">Vendor SaaS Portal</Link></li>
            <li><Link href="/planner" className="hover:text-white">Event Planners</Link></li>
            <li><Link href="/admin" className="hover:text-white">Administration</Link></li>
          </ul>
        </div>
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-[#d9772b]">Transparency</p>
          <p className="mt-3 text-sm text-[#b8b0be]">
            Configurable brand identity. Pricing is shared on request — online payments will be activated after payment-gateway integration and compliance sign-off.
          </p>
          <p className="mt-3 text-xs text-[#9c93a3]">{BRAND.supportEmail}</p>
        </div>
      </div>
      <div className="border-t border-white/10 px-4 py-4 text-center text-xs text-[#9c93a3]">
        © {new Date().getFullYear()} {BRAND.name} (Temporary Brand) · Powered by Java Spring Boot 4 + PostgreSQL
      </div>
    </footer>
  );
}
