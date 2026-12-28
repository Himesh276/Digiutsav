"use client";

import { useState } from "react";
import { useParams } from "next/navigation";
import { useQuery, useMutation } from "@tanstack/react-query";
import { CheckCircle2, MailOpen } from "lucide-react";
import { api } from "@/lib/api";
import { formatDate } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";

export default function RsvpPage() {
  const { token } = useParams<{ token: string }>();
  const [saved, setSaved] = useState(false);

  const inviteQ = useQuery({
    queryKey: ["rsvp", token],
    queryFn: () =>
      api.get<{ full_name: string; party_size: number; rsvp_status: string; event_title: string; start_date: string; city: string }>(
        `/events/rsvp/${token}`
      ),
  });

  const respondMut = useMutation({
    mutationFn: (status: string) => api.post(`/events/rsvp/${token}`, { status }),
    onSuccess: () => {
      setSaved(true);
      inviteQ.refetch();
    },
  });

  if (inviteQ.isLoading) return <div className="mx-auto max-w-md px-4 py-20 text-center text-sm">Loading invitation…</div>;
  if (inviteQ.isError || !inviteQ.data) return <div className="mx-auto max-w-md px-4 py-20 text-center text-sm text-rose-700">Invitation not found.</div>;

  const inv = inviteQ.data;
  return (
    <div className="mx-auto max-w-lg px-4 py-16">
      <div className="card-elevated p-8 text-center">
        <MailOpen className="mx-auto h-10 w-10 text-[#c2621a]" />
        <p className="mt-3 text-xs font-semibold uppercase tracking-widest text-[#7a7380]">You are invited to</p>
        <h1 className="font-display mt-2 text-3xl font-semibold">{inv.event_title}</h1>
        <p className="mt-2 text-sm text-[#5f5966]">{inv.city} · {formatDate(inv.start_date)}</p>
        <p className="mt-4 text-sm font-medium">Dear {inv.full_name} (Party of {inv.party_size})</p>
        <div className="mt-3"><StatusBadge status={inv.rsvp_status} /></div>

        {saved && (
          <p className="mt-4 inline-flex items-center gap-1.5 text-sm text-emerald-700">
            <CheckCircle2 className="h-4 w-4" /> Your RSVP has been recorded!
          </p>
        )}

        <div className="mt-6 flex justify-center gap-3">
          <button onClick={() => respondMut.mutate("ACCEPTED")} className="btn-primary px-5 py-2 text-sm">Accept</button>
          <button onClick={() => respondMut.mutate("TENTATIVE")} className="btn-secondary px-5 py-2 text-sm">Tentative</button>
          <button onClick={() => respondMut.mutate("DECLINED")} className="btn-secondary px-5 py-2 text-sm text-rose-700">Decline</button>
        </div>
      </div>
    </div>
  );
}
