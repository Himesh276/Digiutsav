"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { ShieldCheck, CheckCircle2, AlertCircle, Power } from "lucide-react";
import { api } from "@/lib/api";
import { useAuthUser } from "@/lib/use-auth-user";
import { formatDateTime } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";
import type { CityRow, SupportTicket, VendorSummary } from "@/types/api";

export default function AdminPortalPage() {
  const qc = useQueryClient();
  const { user, ready } = useAuthUser();
  const [tab, setTab] = useState<"overview" | "vendors" | "support" | "controls" | "audit">("overview");
  const [msg, setMsg] = useState<{ kind: "ok" | "err"; text: string } | null>(null);
  const [replyText, setReplyText] = useState<Record<string, string>>({});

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

  const ticketsQ = useQuery({
    queryKey: ["admin-tickets"],
    enabled: isAdmin,
    queryFn: () => api.get<SupportTicket[]>("/admin/support/tickets"),
  });

  const configQ = useQuery({
    queryKey: ["admin-config"],
    enabled: isAdmin,
    queryFn: () => api.get<Array<{ config_key: string; config_value: string; description: string }>>("/admin/config"),
  });

  const citiesQ = useQuery({
    queryKey: ["public-cities"],
    queryFn: () => api.get<CityRow[]>("/public/cities"),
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

  const switchMut = useMutation({
    mutationFn: ({ key, value }: { key: string; value: string }) =>
      api.put(`/admin/config/${key}`, { value }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Emergency / operational switch updated." });
      qc.invalidateQueries({ queryKey: ["admin-config"] });
      qc.invalidateQueries({ queryKey: ["admin-audit"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not update switch." }),
  });

  const cityMut = useMutation({
    mutationFn: ({ slug, active }: { slug: string; active: boolean }) =>
      api.put(`/admin/cities/${slug}`, { active }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "City activation updated." });
      qc.invalidateQueries({ queryKey: ["public-cities"] });
      qc.invalidateQueries({ queryKey: ["admin-audit"] });
    },
  });

  const replyTicketMut = useMutation({
    mutationFn: ({ id, body, visibility }: { id: string; body: string; visibility: string }) =>
      api.post(`/support/tickets/${id}/messages`, { body, visibility }),
    onSuccess: (_, vars) => {
      setReplyText({ ...replyText, [vars.id]: "" });
      setMsg({ kind: "ok", text: `Posted ${vars.visibility === "INTERNAL_NOTE" ? "internal note" : "public reply"}.` });
    },
  });

  if (!ready) return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-[#5f5966]">Loading admin console…</div>;

  if (!isAdmin) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-20 text-center">
        <div className="card-elevated p-10">
          <ShieldCheck className="mx-auto h-10 w-10 text-[#c2621a]" />
          <h1 className="font-display mt-3 text-3xl font-semibold">Administration Console</h1>
          <p className="mt-2 text-sm text-[#5f5966]">Restricted to authorised operations administrators.</p>
          <Link href="/auth/login" className="btn-primary mt-6 inline-block px-6 py-2.5 text-sm">Sign in as Admin</Link>
        </div>
      </div>
    );
  }

  const emergencyKeys = ["pause_new_holds", "pause_new_enquiries", "pause_outgoing_notifications"];

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      <div className="bg-motion-hero relative overflow-hidden rounded-3xl border border-[#2c2533] p-6 text-white shadow-xl sm:p-8">
        <div className="bg-arch-grid pointer-events-none absolute inset-0 opacity-55" />
        <div className="relative">
          <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#f0a569]">DIGIUTSAV Operations</p>
          <h1 className="font-display mt-1 text-3xl font-semibold text-white">Administration &amp; Moderation</h1>
          <p className="mt-1 text-xs text-[#cfc6d6]">Vendor verification, support moderation, city activation, audit logs &amp; emergency switches.</p>
        </div>
      </div>

      {msg && (
        <div className={`mt-4 flex items-center justify-between rounded-xl border px-4 py-3 text-sm ${msg.kind === "ok" ? "border-emerald-200 bg-emerald-50 text-emerald-900" : "border-rose-200 bg-rose-50 text-rose-800"}`}>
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
            ["support", "Support Queue"],
            ["controls", "Cities & Controls"],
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
          <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Vendors ({overviewQ.data.pendingVendors} pending)</p><p className="mt-1 text-2xl font-bold">{overviewQ.data.totalVendors}</p></div>
          <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Confirmed Reservations</p><p className="mt-1 text-2xl font-bold">{overviewQ.data.confirmedBookings} / {overviewQ.data.totalBookings}</p></div>
          <div className="card-elevated p-5"><p className="text-xs text-[#6f6876]">Open Support Cases</p><p className="mt-1 text-2xl font-bold">{(ticketsQ.data ?? []).filter((t) => t.status === "OPEN").length}</p></div>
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

      {tab === "support" && (
        <div className="mt-6 space-y-3">
          {(ticketsQ.data ?? []).length === 0 ? (
            <div className="card-elevated p-8 text-center text-sm text-[#5f5966]">No support tickets in queue.</div>
          ) : (
            ticketsQ.data?.map((t) => (
              <div key={t.id} className="card-elevated p-5 text-sm">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <span className="font-mono text-xs font-bold text-[#6f6876]">{t.ticket_reference}</span>
                    <span className="ml-2 font-semibold">{t.subject}</span>
                    <p className="text-xs text-[#5f5966]">Reported by {t.reporter} · {t.category} · {formatDateTime(t.created_at)}</p>
                  </div>
                  <StatusBadge status={t.status} />
                </div>
                <div className="mt-3 flex flex-wrap gap-2">
                  <input
                    value={replyText[t.id] || ""}
                    onChange={(e) => setReplyText({ ...replyText, [t.id]: e.target.value })}
                    placeholder="Write response or internal note…"
                    className="input-field flex-1 text-xs"
                  />
                  <button
                    onClick={() => replyTicketMut.mutate({ id: t.id, body: replyText[t.id] || "", visibility: "PUBLIC_REPLY" })}
                    disabled={!replyText[t.id]}
                    className="btn-primary px-3 py-1.5 text-xs"
                  >
                    Public Reply
                  </button>
                  <button
                    onClick={() => replyTicketMut.mutate({ id: t.id, body: replyText[t.id] || "", visibility: "INTERNAL_NOTE" })}
                    disabled={!replyText[t.id]}
                    className="btn-secondary px-3 py-1.5 text-xs"
                  >
                    Internal Note
                  </button>
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {tab === "controls" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-2">
          <div className="card-elevated p-5">
            <h3 className="font-display text-xl font-semibold inline-flex items-center gap-2"><Power className="h-4 w-4 text-[#c2621a]" /> Emergency Switches (7.12)</h3>
            <p className="mt-1 text-xs text-[#5f5966]">Pause new holds or enquiries safely while keeping existing reservations visible.</p>
            <div className="mt-4 space-y-3">
              {(configQ.data ?? [])
                .filter((c) => emergencyKeys.includes(c.config_key))
                .map((c) => {
                  const isPaused = c.config_value === "true";
                  return (
                    <div key={c.config_key} className="flex items-center justify-between gap-3 rounded-xl border border-[#efe9df] p-3">
                      <div>
                        <p className="font-mono text-xs font-semibold">{c.config_key}</p>
                        <p className="text-xs text-[#5f5966]">{c.description}</p>
                      </div>
                      <button
                        onClick={() => switchMut.mutate({ key: c.config_key, value: isPaused ? "false" : "true" })}
                        className={isPaused ? "btn-primary px-3 py-1.5 text-xs" : "btn-secondary px-3 py-1.5 text-xs text-rose-700"}
                      >
                        {isPaused ? "Resume" : "Pause"}
                      </button>
                    </div>
                  );
                })}
            </div>
          </div>

          <div className="card-elevated p-5">
            <h3 className="font-display text-xl font-semibold">Active Cities (7.03)</h3>
            <div className="mt-4 space-y-2">
              {(citiesQ.data ?? []).map((c) => (
                <div key={c.slug} className="flex items-center justify-between rounded-xl border border-[#efe9df] p-3 text-sm">
                  <span>{c.name}, <span className="text-xs text-[#6f6876]">{c.state}</span></span>
                  <button
                    onClick={() => cityMut.mutate({ slug: c.slug, active: false })}
                    className="btn-secondary px-3 py-1 text-xs"
                  >
                    Disable
                  </button>
                </div>
              ))}
            </div>
          </div>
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
