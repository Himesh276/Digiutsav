"use client";

import { useState, type MouseEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { ArrowRight, Briefcase, Calendar, Shield, Store } from "lucide-react";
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
    note: "Events, date holds & quotes",
    href: "/customer",
    requiredRoles: ["ROLE_CUSTOMER"],
    Icon: Calendar,
  },
  {
    key: "vendor",
    label: "Vendor",
    note: "Calendar, bookings & staff",
    href: "/vendor",
    requiredRoles: ["ROLE_VENDOR", "ROLE_ADMIN"],
    Icon: Store,
  },
  {
    key: "planner",
    label: "Planner",
    note: "Client events & sourcing",
    href: "/planner",
    requiredRoles: ["ROLE_PLANNER", "ROLE_ADMIN"],
    Icon: Briefcase,
  },
  {
    key: "admin",
    label: "Admin",
    note: "Verification & platform settings",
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
  const [tilt, setTilt] = useState({ rx: 0, ry: 0 });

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
    setTilt({ rx: (0.5 - y) * 3.5, ry: (x - 0.5) * 4 });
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
    <div className="min-h-[calc(100vh-4rem)] bg-[#f4f1ea] px-4 py-12 sm:px-6 lg:px-8 lg:py-20">
      <div className="stage-3d mx-auto grid max-w-5xl overflow-hidden rounded-2xl border border-[#ddd6c8] bg-white shadow-[0_24px_50px_-28px_rgba(24,21,28,0.32)] lg:grid-cols-12">
        {/* Left: Calm editorial portal selector */}
        <div className="flex flex-col justify-between border-b border-[#e8e1d5] bg-[#1d1a18] p-8 text-[#f5f0e6] lg:col-span-5 lg:border-b-0 lg:border-r lg:p-10">
          <div>
            <p className="font-display text-2xl font-semibold tracking-tight text-white">
              {BRAND.name}
            </p>
            <h1 className="font-display mt-8 text-3xl font-medium leading-snug text-white">
              Pick a portal and sign in.
            </h1>
            <p className="mt-3 text-sm leading-relaxed text-[#bdb5a8]">
              We route your account straight to the workspace that matches your role.
            </p>

            <div className="mt-8 divide-y divide-white/10 border-y border-white/10">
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
                    className={`flex w-full items-center gap-3.5 px-2 py-3.5 text-left transition-colors ${
                      active ? "bg-white/[0.08]" : "hover:bg-white/[0.04]"
                    }`}
                  >
                    <span
                      className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border transition-colors ${
                        active
                          ? "border-[#d9772b] bg-[#c2621a] text-white"
                          : "border-white/15 bg-transparent text-[#cfc8bb]"
                      }`}
                    >
                      <Icon className="h-4 w-4" />
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block text-sm font-semibold text-white">
                        {portal.label}
                      </span>
                      <span className="block truncate text-xs text-[#b5ada0]">
                        {portal.note}
                      </span>
                    </span>
                    <span
                      className={`h-2 w-2 rounded-full transition-colors ${
                        active ? "bg-[#d9772b]" : "bg-transparent"
                      }`}
                    />
                  </button>
                );
              })}
            </div>
          </div>

          <p className="mt-8 text-xs text-[#9c9487]">
            New to {BRAND.name}?{" "}
            <Link
              href="/auth/register"
              className="font-semibold text-[#f0d8bf] underline-offset-4 hover:underline"
            >
              Create an account
            </Link>
          </p>
        </div>

        {/* Right: Crisp tactile sign-in surface */}
        <div
          onMouseMove={handleMove}
          onMouseLeave={() => setTilt({ rx: 0, ry: 0 })}
          className="flex flex-col justify-center bg-white p-8 lg:col-span-7 lg:p-14"
        >
          <div
            style={{
              transform: `rotateX(${tilt.rx}deg) rotateY(${tilt.ry}deg)`,
            }}
            className="card-3d mx-auto w-full max-w-sm rounded-xl border border-[#e6dfd2] bg-[#fcfbf8] p-7 shadow-[0_1px_0_rgba(255,255,255,0.9)_inset,0_10px_0_-6px_#efe9dd,0_18px_36px_-20px_rgba(24,21,28,0.22)]"
          >
            <h2 className="font-display text-2xl font-semibold text-[#18151c]">
              {selected.label} sign in
            </h2>
            <p className="mt-1 text-sm text-[#665f56]">{selected.note}</p>

            {error && (
              <div className="mt-5 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-sm text-rose-800">
                {error}
              </div>
            )}

            <form onSubmit={handleSubmit(onSubmit)} className="mt-6 space-y-4">
              <div>
                <label
                  htmlFor="login-email"
                  className="block text-xs font-semibold text-[#3f3a35]"
                >
                  Email
                </label>
                <input
                  id="login-email"
                  {...register("email")}
                  type="email"
                  autoComplete="email"
                  placeholder="Email address"
                  className="mt-1.5 w-full rounded-lg border border-[#d6cfc1] bg-white px-3.5 py-2.5 text-sm text-[#18151c] outline-none transition focus:border-[#1d1a18] focus:ring-2 focus:ring-[#1d1a18]/10"
                />
                {errors.email && (
                  <p className="mt-1 text-xs text-rose-700">{errors.email.message}</p>
                )}
              </div>

              <div>
                <label
                  htmlFor="login-password"
                  className="block text-xs font-semibold text-[#3f3a35]"
                >
                  Password
                </label>
                <input
                  id="login-password"
                  {...register("password")}
                  type="password"
                  autoComplete="current-password"
                  placeholder="Password"
                  className="mt-1.5 w-full rounded-lg border border-[#d6cfc1] bg-white px-3.5 py-2.5 text-sm text-[#18151c] outline-none transition focus:border-[#1d1a18] focus:ring-2 focus:ring-[#1d1a18]/10"
                />
                {errors.password && (
                  <p className="mt-1 text-xs text-rose-700">{errors.password.message}</p>
                )}
              </div>

              <button
                type="submit"
                disabled={isSubmitting}
                className="mt-2 flex w-full items-center justify-center gap-2 rounded-lg bg-[#1d1a18] px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-[#322d29] disabled:cursor-not-allowed disabled:opacity-60"
              >
                {isSubmitting ? "Signing in…" : `Sign in to ${selected.label}`}
                <ArrowRight className="h-4 w-4" />
              </button>
            </form>
          </div>
        </div>
      </div>
    </div>
  );
}
