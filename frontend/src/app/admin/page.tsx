"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { ShieldCheck, CheckCircle2, AlertCircle } from "lucide-react";
import { api } from "@/lib/api";
import { useAuthUser } from "@/lib/use-auth-user";
import { formatDateTime } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";
import type { VendorSummary } from "@/types/api";

export default function AdminPortalPage() {
  const qc = useQueryClient();
  const { user, ready } = useAuthUser();
  const [tab, setTab] = useState<"overview" | "vendors" | "config" | "audit">("overview");
  const [msg, setMsg] = useState<{ kind: "ok" | "err"; text: string } | null>(null);

  const isAdmin = Boolean(user?.roles.some((r) => r === "ROLE_ADMIN" || r === "ROLE_FINANCE_ADMIN"));

  const overviewQ = useQuery({
    queryKey: ["admin-overview"],
    enabled: isAdmin,
    queryFn: () => api.get<Record<string, number>>("/admin/overview"),
  });

  const vendorsQ = useQuery({
    queryKey: ["admin-vendors"],
    enabled: isAdmin,
    queryFn: () => api.get<VendorSummary[]>("/admin/vendors"),
  });

  const configQ = useQuery({
    queryKey: ["admin-config"],
    enabled: isAdmin,
    queryFn: () => api.get<Array<{ config_key: string; config_value: string; description: string }>>("/admin/config"),
  });

  const auditQ = useQuery({
    queryKey: ["admin-audit"],
    enabled: isAdmin,
    queryFn: () => api.get<Array<{ id: string; actor_email: string; action: string; entity_type: string; summary: string; created_at: string }>>("/admin/audit-logs?limit=50"),
  });

  const verifyMut = useMutation({
    mutationFn: ({ id, status }: { id: string; status: string }) =>
      api.post(`/admin/vendors/${id}/verify`, { status, notes: `Admin updated status to ${status}` }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Vendor verification updated and audit log recorded." });
      qc.invalidateQueries({ queryKey: ["admin-vendors"] });
      qc.invalidateQueries({ queryKey: ["admin-overview"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not update vendor." }),
  });

  if (!ready) {
    return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-[#5f5966]">Loading admin console…</div>;
  }

  if (!isAdmin) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-20 text-center">
        <div className="card-elevated p-10">
          <ShieldCheck className="mx-auto h-10 w-10 text-[#c2621a]" />
          <h1 className="font-display mt-3 text-3xl font-semibold">Administration Console</h1>
          <p className="mt-2 text-sm text-[#5f5966]">Restricted to authorised administrators and finance admins.</p>
          <Link href="/auth/login" className="btn-primary mt-6 inline-block px-6 py-2.5 text-sm">Sign in as Admin</Link>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      <div>
        <p className="text-xs font-semibold uppercase tracking-widest text-[#c2621a]">Platform Governance</p>
        <h1 className="font-display mt-1 text-3xl font-semibold">Administration &amp; Moderation</h1>
        <p className="mt-1 text-xs text-[#5f5966]">Financial &amp; payout dashboards are hidden in the UI until live payment-gateway integration is enabled.</p>
      </div>

      {msg && (
        <div
          className={`mt-4 flex items-center justify-between rounded-xl border px-4 py-3 text-sm ${
            msg.kind === "ok"
              ? "border-emerald-200 bg-emerald-50 text-emerald-900"
              : "border-rose-200 bg-rose-50 text-rose-800"
          }`}
        >
          <span className="inline-flex items-center gap-2">
            {msg.kind === "ok" ? <CheckCircle2 className="h-4 w-4" /> : <AlertCircle className="h-4 w-4" />}
            {msg.text}
          </span>
          <button onClick={() => setMsg(null)} className="text-xs font-semibold underline">Dismiss</button>
        </div>
      )}

      <div className="mt-6 flex flex-wrap gap-2 border-b border-[#e8e1d5] pb-3">
        {(
          [
            ["overview", "Overview"],
            ["vendors", "Vendor Verification"],
            ["config", "Platform Config"],
            ["audit", "Audit Logs"],
          ] as const
        ).map(([k, lbl]) => (
          <button
            key={k}
            onClick={() => setTab(k)}
            className={`rounded-xl px-4 py-2 text-sm font-semibold ${tab === k ? "bg-[#18151c] text-white" : "text-[#5f5966] hover:bg-[#f4efe6]"}`}
          >
            {lbl}
          </button>
        ))}
      </div>

      {tab === "overview" && overviewQ.data && (
        <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Total Users</p><p className="mt-1 text-2xl font-bold">{overviewQ.data.totalUsers}</p></div>
          <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Total Vendors ({overviewQ.data.pendingVendors} pending)</p><p className="mt-1 text-2xl font-bold">{overviewQ.data.totalVendors}</p></div>
          <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Confirmed Bookings</p><p className="mt-1 text-2xl font-bold">{overviewQ.data.confirmedBookings} / {overviewQ.data.totalBookings}</p></div>
          <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Active Ad Campaigns</p><p className="mt-1 text-2xl font-bold">{overviewQ.data.activeAdCampaigns}</p></div>
          <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Open Disputes</p><p className="mt-1 text-2xl font-bold">{overviewQ.data.openDisputes}</p></div>
        </div>
      )}

      {tab === "vendors" && (
        <div className="mt-6 space-y-3">
          {(vendorsQ.data ?? []).map((v) => (
            <div key={v.id} className="card-elevated flex flex-wrap items-center justify-between gap-4 p-4 text-sm">
              <div>
                <p className="font-semibold">{v.businessName}</p>
                <p className="text-xs text-[#5f5966]">{v.categoryName} · {v.city} · KYC: {v.kycStatus}</p>
              </div>
              <div className="flex items-center gap-2">
                <StatusBadge status={v.verificationStatus} />
                {v.verificationStatus !== "APPROVED" && (
                  <button onClick={() => verifyMut.mutate({ id: v.id, status: "APPROVED" })} disabled={verifyMut.isPending} className="btn-primary px-3 py-1.5 text-xs">Approve</button>
                )}
                {v.verificationStatus !== "SUSPENDED" && (
                  <button onClick={() => verifyMut.mutate({ id: v.id, status: "SUSPENDED" })} disabled={verifyMut.isPending} className="btn-secondary px-3 py-1.5 text-xs text-rose-700">Suspend</button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {tab === "config" && (
        <div className="mt-6 card-elevated overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-[#e8e1d5] bg-[#f7f3ec] text-xs uppercase text-[#6f6876]">
              <tr><th className="p-3">Config Key</th><th className="p-3">Description</th></tr>
            </thead>
            <tbody>
              {(configQ.data ?? []).map((c) => (
                <tr key={c.config_key} className="border-b border-[#efe9df]">
                  <td className="p-3 font-mono text-xs font-semibold">{c.config_key}</td>
                  <td className="p-3 text-xs text-[#5f5966]">{c.description}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === "audit" && (
        <div className="mt-6 space-y-2">
          {(auditQ.data ?? []).map((a) => (
            <div key={a.id} className="card-elevated flex flex-wrap items-center justify-between gap-2 p-3 text-xs">
              <div>
                <span className="font-mono font-bold text-[#c2621a]">{a.action}</span>
                <span className="mx-2 text-[#a8a0af]">·</span>
                <span className="text-[#18151c]">{a.summary}</span>
                <p className="mt-0.5 text-[#6f6876]">Actor: {a.actor_email || "system"} ({a.entity_type})</p>
              </div>
              <span className="text-[#6f6876]">{formatDateTime(a.created_at)}</span>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
