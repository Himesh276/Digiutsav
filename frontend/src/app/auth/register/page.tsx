"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { UserPlus } from "lucide-react";
import { api, saveSession } from "@/lib/api";
import type { AuthTokens } from "@/types/api";

const schema = z.object({
  fullName: z.string().min(2, "Full name is required"),
  email: z.string().email("Valid email required"),
  phone: z.string().optional(),
  password: z.string().min(8, "Password must be at least 8 characters"),
  accountType: z.enum(["CUSTOMER", "VENDOR", "PLANNER"]),
});

type FormValues = z.infer<typeof schema>;

export default function RegisterPage() {
  const router = useRouter();
  const [error, setError] = useState<string | null>(null);
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { accountType: "CUSTOMER" },
  });

  const onSubmit = async (values: FormValues) => {
    setError(null);
    try {
      const tokens = await api.post<AuthTokens>("/auth/register", values);
      saveSession(tokens);
      router.push(values.accountType === "VENDOR" ? "/vendor" : values.accountType === "PLANNER" ? "/planner" : "/customer");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Registration failed.");
    }
  };

  return (
    <div className="mx-auto max-w-md px-4 py-14">
      <div className="card-elevated p-8">
        <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-[#ecf6f3] text-[#0f5c4d]">
          <UserPlus className="h-5 w-5" />
        </div>
        <h1 className="font-display mt-4 text-3xl font-semibold text-[#18151c]">Create account</h1>
        <p className="mt-1 text-sm text-[#5f5966]">
          Free onboarding for customers, vendors, and event planners.
        </p>

        {error && (
          <div className="mt-4 rounded-xl border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">{error}</div>
        )}

        <form onSubmit={handleSubmit(onSubmit)} className="mt-6 space-y-4">
          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#5f5966]">I am joining as</label>
            <select {...register("accountType")} className="input-field mt-1">
              <option value="CUSTOMER">Customer / Family</option>
              <option value="VENDOR">Event Service Vendor (Free Listing)</option>
              <option value="PLANNER">Professional Event Planner</option>
            </select>
          </div>
          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#5f5966]">Full Name</label>
            <input {...register("fullName")} className="input-field mt-1" placeholder="e.g. Karthik Rao" />
            {errors.fullName && <p className="mt-1 text-xs text-rose-600">{errors.fullName.message}</p>}
          </div>
          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#5f5966]">Email</label>
            <input {...register("email")} type="email" className="input-field mt-1" placeholder="you@example.com" />
            {errors.email && <p className="mt-1 text-xs text-rose-600">{errors.email.message}</p>}
          </div>
          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#5f5966]">Phone (optional)</label>
            <input {...register("phone")} className="input-field mt-1" placeholder="+91 98XXXXXXXX" />
          </div>
          <div>
            <label className="text-xs font-semibold uppercase tracking-wider text-[#5f5966]">Password</label>
            <input {...register("password")} type="password" className="input-field mt-1" placeholder="Minimum 8 characters" />
            {errors.password && <p className="mt-1 text-xs text-rose-600">{errors.password.message}</p>}
          </div>
          <button type="submit" disabled={isSubmitting} className="btn-primary w-full py-2.5 text-sm">
            {isSubmitting ? "Creating account…" : "Create free account"}
          </button>
        </form>

        <p className="mt-5 text-center text-sm text-[#5f5966]">
          Already registered? <Link href="/auth/login" className="font-semibold text-[#c2621a] hover:underline">Sign in</Link>
        </p>
      </div>
    </div>
  );
}
