"use client";

import { useState, type MouseEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { ArrowRight, Briefcase, Calendar, Compass, Lock, Shield, Store } from "lucide-react";
import { api, saveSession } from "@/lib/api";
import { BRAND } from "@/lib/brand";
import type { AuthTokens } from "@/types/api";

type PortalKey = "customer" | "vendor" | "planner" | "admin";

interface PortalDef {
  key: PortalKey;
  label: string;
  note: string;
  href: string;
  requiredRoles: string[];
  Icon: typeof Calendar;
}

const PORTALS: PortalDef[] = [
  {
    key: "customer",
    label: "Customer",
    note: "Events, date holds & itemized quotes",
    href: "/customer",
    requiredRoles: ["ROLE_CUSTOMER"],
    Icon: Calendar,
  },
  {
    key: "vendor",
    label: "Vendor",
    note: "Calendar, bookings, layouts & team",
    href: "/vendor",
    requiredRoles: ["ROLE_VENDOR", "ROLE_ADMIN"],
    Icon: Store,
  },
  {
    key: "planner",
    label: "Planner",
    note: "Client events & vendor sourcing",
    href: "/planner",
    requiredRoles: ["ROLE_PLANNER", "ROLE_ADMIN"],
    Icon: Briefcase,
  },
  {
    key: "admin",
    label: "Admin",
    note: "Verification, support & controls",
    href: "/admin",
    requiredRoles: ["ROLE_ADMIN", "ROLE_FINANCE_ADMIN"],
    Icon: Shield,
  },
];

const schema = z.object({
  email: z.string().email("Enter a valid email address"),
  password: z.string().min(6, "Enter your password"),
});

type FormValues = z.infer<typeof schema>;

function resolveRedirect(selected: PortalDef, roles: string[]): string {
  if (roles.some((r) => selected.requiredRoles.includes(r))) {
    return selected.href;
  }
  if (roles.includes("ROLE_ADMIN") || roles.includes("ROLE_FINANCE_ADMIN")) return "/admin";
  if (roles.includes("ROLE_VENDOR")) return "/vendor";
  if (roles.includes("ROLE_PLANNER")) return "/planner";
  return "/customer";
}

export default function LoginPage() {
  const router = useRouter();
  const [selectedKey, setSelectedKey] = useState<PortalKey>("customer");
  const [error, setError] = useState<string | null>(null);
  const [tilt, setTilt] = useState({ rx: 0, ry: 0, gx: 50, gy: 50, active: false });

  const selected = PORTALS.find((p) => p.key === selectedKey) ?? PORTALS[0];

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { email: "", password: "" },
  });

  const handleMove = (e: MouseEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect();
    const x = (e.clientX - r.left) / r.width;
    const y = (e.clientY - r.top) / r.height;
    setTilt({
      rx: (0.5 - y) * 5,
      ry: (x - 0.5) * 6,
      gx: Math.round(x * 100),
      gy: Math.round(y * 100),
      active: true,
    });
  };

  const onSubmit = async (values: FormValues) => {
    setError(null);
    try {
      const tokens = await api.post<AuthTokens>("/auth/login", values);
      saveSession(tokens);
      router.push(resolveRedirect(selected, tokens.user.roles));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Invalid email or password.");
    }
  };

  return (
    <div className="bg-arch-grid-light relative min-h-[calc(100vh-4rem)] overflow-hidden px-4 py-12 sm:px-6 lg:px-8 lg:py-20">
      <div className="animate-orb pointer-events-none absolute -top-24 left-1/4 h-72 w-72 rounded-full bg-[#c25c16]/12 blur-[100px]" />
      <div className="animate-orb pointer-events-none absolute bottom-0 right-1/4 h-80 w-80 rounded-full bg-[#0d5a4b]/12 blur-[100px]" />

      <div className="stage-3d relative mx-auto grid max-w-5xl overflow-hidden rounded-3xl border border-[#dfd6c4] bg-white shadow-[0_30px_70px_-32px_rgba(20,17,24,0.36)] lg:grid-cols-12">
        {/* Left: Architectural Motion-Gradient Portal Selector */}
        <div className="bg-motion-hero relative flex flex-col justify-between overflow-hidden border-b border-[#2e2835] p-8 text-[#f5f0e6] lg:col-span-5 lg:border-b-0 lg:border-r lg:p-10">
          <div className="bg-arch-grid pointer-events-none absolute inset-0 opacity-65" />
          <div className="relative">
            <div className="flex items-center gap-2.5">
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-[#c25c16] text-white">
                <Compass className="h-4 w-4" />
              </span>
              <p className="font-display text-2xl font-semibold tracking-tight text-white">
                {BRAND.name}
              </p>
            </div>
            <h1 className="font-display mt-8 text-3xl font-semibold leading-tight text-white">
              Select a workspace &amp; sign in.
            </h1>
            <p className="mt-3 text-sm leading-relaxed text-[#c6bdd0]">
              Role-verified routing sends you directly to the portal your account owns.
            </p>

            <div className="mt-7 space-y-2">
              {PORTALS.map((portal) => {
                const Icon = portal.Icon;
                const active = portal.key === selected.key;
                return (
                  <button
                    key={portal.key}
                    type="button"
                    onClick={() => {
                      setSelectedKey(portal.key);
                      setError(null);
                    }}
                    className={`group flex w-full items-center gap-3.5 rounded-xl border px-3.5 py-3 text-left transition-all ${
                      active
                        ? "border-[#e07b2c]/60 bg-white/[0.11] shadow-[0_8px_24px_-12px_rgba(224,123,44,0.45)]"
                        : "border-white/10 bg-white/[0.02] hover:border-white/20 hover:bg-white/[0.06]"
                    }`}
                  >
                    <span
                      className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg transition-colors ${
                        active
                          ? "bg-gradient-to-br from-[#c25c16] to-[#e07b2c] text-white"
                          : "border border-white/15 text-[#cfc8bb]"
                      }`}
                    >
                      <Icon className="h-4 w-4" />
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block text-sm font-semibold text-white">
                        {portal.label}
                      </span>
                      <span className="block truncate text-xs text-[#b8aebf]">
                        {portal.note}
                      </span>
                    </span>
                    <span
                      className={`h-2 w-2 rounded-full transition ${
                        active ? "bg-[#e07b2c] shadow-[0_0_10px_#e07b2c]" : "bg-white/15"
                      }`}
                    />
                  </button>
                );
              })}
            </div>
          </div>

          <p className="relative mt-8 text-xs text-[#a59cae]">
            New to {BRAND.name}?{" "}
            <Link
              href="/auth/register"
              className="font-semibold text-[#f3cfa9] underline-offset-4 hover:underline"
            >
              Create an account
            </Link>
          </p>
        </div>

        {/* Right: Crisp 3D Tactile Sign-In Surface */}
        <div
          onMouseMove={handleMove}
          onMouseLeave={() => setTilt({ rx: 0, ry: 0, gx: 50, gy: 50, active: false })}
          className="relative flex flex-col justify-center bg-gradient-to-br from-[#fdfcfa] to-[#f4efe6] p-8 lg:col-span-7 lg:p-14"
        >
          <div
            style={{
              transform: `rotateX(${tilt.rx.toFixed(2)}deg) rotateY(${tilt.ry.toFixed(2)}deg) translateZ(10px)`,
            }}
            className="card-3d relative mx-auto w-full max-w-sm overflow-hidden rounded-2xl border border-[#e6decb] bg-white p-7 shadow-[0_1px_0_rgba(255,255,255,0.95)_inset,0_12px_0_-6px_#ece4d5,0_28px_50px_-24px_rgba(20,17,24,0.28)]"
          >
            <div
              aria-hidden="true"
              className="pointer-events-none absolute inset-0 transition-opacity duration-200"
              style={{
                opacity: tilt.active ? 1 : 0,
                background: `radial-gradient(280px circle at ${tilt.gx}% ${tilt.gy}%, rgba(194,92,22,0.09), transparent 65%)`,
              }}
            />
            <div className="relative">
              <div className="flex items-center justify-between">
                <h2 className="font-display text-2xl font-semibold text-[#141118]">
                  {selected.label} sign in
                </h2>
                <span className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-[#f6f2ea] text-[#0d5a4b]">
                  <Lock className="h-4 w-4" />
                </span>
              </div>
              <p className="mt-1 text-sm text-[#665f56]">{selected.note}</p>

              {error && (
                <div className="mt-5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-800">
                  {error}
                </div>
              )}

              <form onSubmit={handleSubmit(onSubmit)} className="mt-6 space-y-4">
                <div>
                  <label htmlFor="login-email" className="block text-xs font-semibold text-[#3f3a35]">
                    Email
                  </label>
                  <input
                    id="login-email"
                    {...register("email")}
                    type="email"
                    autoComplete="email"
                    placeholder="you@example.com"
                    className="input-field mt-1.5"
                  />
                  {errors.email && (
                    <p className="mt-1 text-xs text-rose-700">{errors.email.message}</p>
                  )}
                </div>

                <div>
                  <label htmlFor="login-password" className="block text-xs font-semibold text-[#3f3a35]">
                    Password
                  </label>
                  <input
                    id="login-password"
                    {...register("password")}
                    type="password"
                    autoComplete="current-password"
                    placeholder="••••••••"
                    className="input-field mt-1.5"
                  />
                  {errors.password && (
                    <p className="mt-1 text-xs text-rose-700">{errors.password.message}</p>
                  )}
                </div>

                <button
                  type="submit"
                  disabled={isSubmitting}
                  className="btn-primary mt-2 flex w-full items-center justify-center gap-2 px-4 py-2.5 text-sm"
                >
                  {isSubmitting ? "Signing in…" : `Sign in to ${selected.label}`}
                  <ArrowRight className="h-4 w-4" />
                </button>
              </form>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
