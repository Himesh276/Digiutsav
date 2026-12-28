"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { LogOut, Menu, X, ShieldCheck, Compass } from "lucide-react";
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

  const isAdmin = Boolean(
    user?.roles.some((r) => r === "ROLE_ADMIN" || r === "ROLE_FINANCE_ADMIN")
  );

  const navLink = (href: string, label: string) => {
    const active = href === "/" ? pathname === "/" : pathname.startsWith(href);
    return (
      <Link
        href={href}
        onClick={() => setOpen(false)}
        className={`relative rounded-lg px-2.5 py-1.5 text-sm font-medium transition-colors ${
          active
            ? "bg-[#fdf2e8] text-[#c25c16]"
            : "text-[#3f3a45] hover:bg-[#f4efe6] hover:text-[#141118]"
        }`}
      >
        {label}
      </Link>
    );
  };

  return (
    <header className="sticky top-0 z-40 border-b border-[#e6decb]/90 bg-[#faf8f4]/88 backdrop-blur-xl">
      {BRAND.previewMode && (
        <div className="bg-motion-accent px-4 py-1 text-center text-[11px] font-semibold tracking-wide text-white">
          DIGIUTSAV · Vendor-Confirmed Reservations (no online payment collection in Release 2) · Demo listings marked [DEMO]
        </div>
      )}
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
        <Link href="/" className="group flex items-center gap-2.5">
          <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-[#c25c16] to-[#e07b2c] text-white shadow-[0_8px_18px_-8px_rgba(194,92,22,0.75)] transition-transform duration-200 group-hover:scale-105">
            <Compass className="h-5 w-5" />
          </span>
          <div className="leading-tight">
            <span className="font-display block text-xl font-semibold tracking-tight text-[#141118]">
              {BRAND.name}
            </span>
            <span className="hidden text-[9.5px] font-semibold uppercase tracking-[0.18em] text-[#7a7380] sm:block">
              Event Marketplace
            </span>
          </div>
        </Link>

        <nav className="hidden items-center gap-1 md:flex">
          {navLink("/", "Home")}
          {navLink("/search", "Explore")}
          {navLink("/customer", "My Events")}
          {navLink("/vendor", "Vendor Portal")}
          {navLink("/planner", "Planners")}
          {isAdmin && navLink("/admin", "Admin")}
        </nav>

        <div className="hidden items-center gap-2.5 md:flex">
          {user ? (
            <>
              <span className="inline-flex items-center gap-1.5 rounded-full border border-[#e6decb] bg-white px-3 py-1.5 text-xs font-semibold text-[#2d2833] shadow-xs">
                <ShieldCheck className="h-3.5 w-3.5 text-[#0d5a4b]" />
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
              <Link href="/auth/login" className="rounded-lg px-3 py-2 text-sm font-semibold text-[#141118] transition hover:bg-[#f4efe6]">
                Sign in
              </Link>
              <Link href="/auth/register" className="btn-primary inline-flex items-center px-4 py-2 text-sm">
                Get started
              </Link>
            </>
          )}
        </div>

        <button
          onClick={() => setOpen((v) => !v)}
          className="rounded-lg border border-[#e6decb] bg-white p-2 md:hidden"
          aria-label="Toggle navigation"
        >
          {open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
        </button>
      </div>

      {open && (
        <div className="border-t border-[#e6decb] bg-[#faf8f4] px-4 py-4 md:hidden">
          <div className="flex flex-col gap-1.5">
            {navLink("/", "Home")}
            {navLink("/search", "Explore")}
            {navLink("/customer", "My Events")}
            {navLink("/vendor", "Vendor Portal")}
            {navLink("/planner", "Planners")}
            {isAdmin && navLink("/admin", "Admin")}
            <div className="mt-2 flex gap-2 border-t border-[#e6decb] pt-3">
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
