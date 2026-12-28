"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Sparkles, LogOut, Menu, X, ShieldCheck } from "lucide-react";
import { BRAND } from "@/lib/brand";
import { clearSession, getStoredUser } from "@/lib/api";
import type { UserProfile } from "@/types/api";

export function Navbar() {
  const pathname = usePathname();
  const router = useRouter();
  const [user, setUser] = useState<UserProfile | null>(null);
  const [open, setOpen] = useState(false);

  useEffect(() => {
    const sync = () => setUser(getStoredUser());
    sync();
    window.addEventListener("auth-changed", sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener("auth-changed", sync);
      window.removeEventListener("storage", sync);
    };
  }, []);

  const handleLogout = () => {
    clearSession();
    setUser(null);
    router.push("/");
  };

  const navLink = (href: string, label: string) => {
    const active = href === "/" ? pathname === "/" : pathname.startsWith(href);
    return (
      <Link
        href={href}
        onClick={() => setOpen(false)}
        className={`text-sm font-medium transition-colors ${
          active
            ? "text-[#c2621a]"
            : "text-[#3f3a45] hover:text-[#c2621a]"
        }`}
      >
        {label}
      </Link>
    );
  };

  return (
    <header className="sticky top-0 z-40 border-b border-[#e8e1d5] bg-[#fcfbf8]/92 backdrop-blur-md">
      {BRAND.previewMode && (
        <div className="bg-[#18151c] px-4 py-1 text-center text-[11px] font-medium tracking-wide text-[#f4ede2]">
          DIGIUTSAV · Vendor-Confirmed Reservations (no online payment collection in this release) · Demo listings marked [DEMO]
        </div>
      )}
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
        <Link href="/" className="flex items-center gap-2.5">
          <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-[#c2621a] text-white shadow-sm">
            <Sparkles className="h-5 w-5" />
          </span>
          <div className="leading-tight">
            <span className="font-display text-xl font-semibold tracking-tight text-[#18151c]">
              {BRAND.name}
            </span>
            <span className="hidden text-[10px] font-medium uppercase tracking-widest text-[#7a7380] sm:block">
              Event Marketplace
            </span>
          </div>
        </Link>

        <nav className="hidden items-center gap-6 md:flex">
          {navLink("/", "Home")}
          {navLink("/search", "Explore Vendors")}
          {navLink("/customer", "My Events")}
          {navLink("/vendor", "Vendor Portal")}
          {navLink("/planner", "Planners")}
          {user?.roles.some((r) => r === "ROLE_ADMIN" || r === "ROLE_FINANCE_ADMIN") &&
            navLink("/admin", "Admin")}
        </nav>

        <div className="hidden items-center gap-3 md:flex">
          {user ? (
            <>
              <span className="inline-flex items-center gap-1.5 rounded-full border border-[#e8e1d5] bg-white px-3 py-1.5 text-xs font-medium text-[#3f3a45]">
                <ShieldCheck className="h-3.5 w-3.5 text-[#0f5c4d]" />
                {user.fullName.split(" ")[0]}
              </span>
              <button
                onClick={handleLogout}
                className="btn-secondary inline-flex items-center gap-1.5 px-3 py-1.5 text-xs"
              >
                <LogOut className="h-3.5 w-3.5" />
                Sign out
              </button>
            </>
          ) : (
            <>
              <Link href="/auth/login" className="px-3 py-2 text-sm font-semibold text-[#18151c] hover:text-[#c2621a]">
                Sign in
              </Link>
              <Link href="/auth/register" className="btn-primary px-4 py-2 text-sm">
                Get started
              </Link>
            </>
          )}
        </div>

        <button
          onClick={() => setOpen((v) => !v)}
          className="rounded-lg border border-[#e8e1d5] p-2 md:hidden"
          aria-label="Toggle navigation"
        >
          {open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
        </button>
      </div>

      {open && (
        <div className="border-t border-[#e8e1d5] bg-[#fcfbf8] px-4 py-4 md:hidden">
          <div className="flex flex-col gap-3">
            {navLink("/", "Home")}
            {navLink("/search", "Explore Vendors")}
            {navLink("/customer", "My Events")}
            {navLink("/vendor", "Vendor Portal")}
            {navLink("/planner", "Planners")}
            {user?.roles.some((r) => r === "ROLE_ADMIN" || r === "ROLE_FINANCE_ADMIN") &&
              navLink("/admin", "Admin")}
            <div className="mt-2 flex gap-2 border-t border-[#e8e1d5] pt-3">
              {user ? (
                <button onClick={handleLogout} className="btn-secondary w-full py-2 text-sm">
                  Sign out ({user.fullName})
                </button>
              ) : (
                <>
                  <Link href="/auth/login" onClick={() => setOpen(false)} className="btn-secondary flex-1 py-2 text-center text-sm">
                    Sign in
                  </Link>
                  <Link href="/auth/register" onClick={() => setOpen(false)} className="btn-primary flex-1 py-2 text-center text-sm">
                    Register
                  </Link>
                </>
              )}
            </div>
          </div>
        </div>
      )}
    </header>
  );
}
