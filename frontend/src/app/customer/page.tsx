"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import {
  Bell,
  CalendarDays,
  CheckCircle2,
  Heart,
  LifeBuoy,
  MessageSquare,
  Plus,
  Send,
  XCircle,
  AlertCircle,
  History,
} from "lucide-react";
import { api } from "@/lib/api";
import { useAuthUser } from "@/lib/use-auth-user";
import { formatDate, formatDateTime } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";
import { QuoteBreakdown } from "@/components/quote-breakdown";
import type {
  Booking,
  Enquiry,
  EnquiryMessage,
  HistoryEvent,
  InAppNotification,
  Quote,
  SupportTicket,
  VendorSummary,
} from "@/types/api";

export default function CustomerPortalPage() {
  const qc = useQueryClient();
  const { user, ready } = useAuthUser();
  const [tab, setTab] = useState<"bookings" | "enquiries" | "events" | "inbox" | "support" | "shortlist">("enquiries");
  const [msg, setMsg] = useState<{ kind: "ok" | "err"; text: string } | null>(null);

  const [activeEnquiryId, setActiveEnquiryId] = useState<string | null>(null);
  const [replyText, setReplyText] = useState("");
  const [historyBookingId, setHistoryBookingId] = useState<string | null>(null);

  // Event workspace creation
  const [evTitle, setEvTitle] = useState("");
  const [evCity, setEvCity] = useState("Hyderabad");
  const [evStart, setEvStart] = useState(() => new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10));
  const [evGuests, setEvGuests] = useState("300");

  // Support ticket creation
  const [tkCategory, setTkCategory] = useState("BOOKING_HELP");
  const [tkSubject, setTkSubject] = useState("");
  const [tkBody, setTkBody] = useState("");
  const [tkBookingId, setTkBookingId] = useState("");

  const bookingsQ = useQuery({
    queryKey: ["my-bookings"],
    enabled: Boolean(user),
    queryFn: () => api.get<Booking[]>("/bookings/mine"),
  });

  const historyQ = useQuery({
    queryKey: ["booking-history", historyBookingId],
    enabled: Boolean(user && historyBookingId),
    queryFn: () => api.get<HistoryEvent[]>(`/bookings/${historyBookingId}/history`),
  });

  const enquiriesQ = useQuery({
    queryKey: ["my-enquiries"],
    enabled: Boolean(user),
    queryFn: () => api.get<Enquiry[]>("/enquiries/mine"),
  });

  const messagesQ = useQuery({
    queryKey: ["enquiry-messages", activeEnquiryId],
    enabled: Boolean(user && activeEnquiryId),
    queryFn: () => api.get<EnquiryMessage[]>(`/enquiries/${activeEnquiryId}/messages`),
  });

  const quotesQ = useQuery({
    queryKey: ["enquiry-quotes", activeEnquiryId],
    enabled: Boolean(user && activeEnquiryId),
    queryFn: () => api.get<Quote[]>(`/enquiries/${activeEnquiryId}/quotes`),
  });

  const eventsQ = useQuery({
    queryKey: ["my-events"],
    enabled: Boolean(user),
    queryFn: () =>
      api.get<Array<{ id: string; title: string; eventType: string; city: string; startDate: string; endDate: string; guestCount: number; status: string }>>("/events"),
  });

  const notificationsQ = useQuery({
    queryKey: ["my-notifications"],
    enabled: Boolean(user),
    queryFn: () => api.get<InAppNotification[]>("/notifications"),
  });

  const ticketsQ = useQuery({
    queryKey: ["my-tickets"],
    enabled: Boolean(user),
    queryFn: () => api.get<SupportTicket[]>("/support/tickets/mine"),
  });

  const shortlistQ = useQuery({
    queryKey: ["my-shortlist"],
    enabled: Boolean(user),
    queryFn: () => api.get<VendorSummary[]>("/customer/shortlist"),
  });

  const cancelMut = useMutation({
    mutationFn: (id: string) => api.post(`/bookings/${id}/cancel-idempotent`, { reason: "Cancelled by customer" }),
    onSuccess: () => {
      setMsg({ kind: "ok", text: "Booking cancelled and capacity restored." });
      qc.invalidateQueries({ queryKey: ["my-bookings"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not cancel booking." }),
  });

  const replyMut = useMutation({
    mutationFn: () => api.post(`/enquiries/${activeEnquiryId}/messages`, { visibility: "PUBLIC_REPLY", body: replyText }),
    onSuccess: () => {
      setReplyText("");
      qc.invalidateQueries({ queryKey: ["enquiry-messages", activeEnquiryId] });
      qc.invalidateQueries({ queryKey: ["my-enquiries"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not send message." }),
  });

  const acceptQuoteMut = useMutation({
    mutationFn: (quoteId: string) =>
      api.post<{ bookingReference: string }>(`/quotes/${quoteId}/accept`, undefined, {
        "Idempotency-Key": `accept-${quoteId}-${user?.id ?? "u"}`,
      }),
    onSuccess: (res) => {
      setMsg({
        kind: "ok",
        text: `Quote accepted — temporary hold ${res.bookingReference} created. Awaiting vendor confirmation (no online payment collected).`,
      });
      qc.invalidateQueries({ queryKey: ["enquiry-quotes", activeEnquiryId] });
      qc.invalidateQueries({ queryKey: ["my-enquiries"] });
      qc.invalidateQueries({ queryKey: ["my-bookings"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not accept quote." }),
  });

  const createEventMut = useMutation({
    mutationFn: () =>
      api.post("/events", {
        title: evTitle,
        eventType: "Wedding",
        city: evCity,
        startDate: evStart,
        endDate: evStart,
        guestCount: Math.max(1, Number(evGuests) || 100),
        totalBudgetPaise: 0,
        plannerManaged: false,
      }),
    onSuccess: () => {
      setEvTitle("");
      setMsg({ kind: "ok", text: "Event workspace created." });
      qc.invalidateQueries({ queryKey: ["my-events"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not create event." }),
  });

  const readNotifMut = useMutation({
    mutationFn: (id: string) => api.post(`/notifications/${id}/read`),
    onSuccess: () => qc.invalidateQueries({ queryKey: ["my-notifications"] }),
  });

  const ticketMut = useMutation({
    mutationFn: () =>
      api.post("/support/tickets", {
        bookingId: tkBookingId || undefined,
        category: tkCategory,
        subject: tkSubject,
        body: tkBody,
      }),
    onSuccess: () => {
      setTkSubject("");
      setTkBody("");
      setMsg({ kind: "ok", text: "Support ticket submitted." });
      qc.invalidateQueries({ queryKey: ["my-tickets"] });
    },
    onError: (e) => setMsg({ kind: "err", text: e instanceof Error ? e.message : "Could not create ticket." }),
  });

  if (!ready) {
    return <div className="mx-auto max-w-7xl px-4 py-16 text-sm text-[#5f5966]">Loading portal…</div>;
  }

  if (!user) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-20 text-center">
        <div className="card-elevated p-10">
          <h1 className="font-display text-3xl font-semibold">Customer Portal</h1>
          <p className="mt-2 text-sm text-[#5f5966]">Sign in to view your enquiries, itemized quotes, reservations, notifications, and support requests.</p>
          <Link href="/auth/login" className="btn-primary mt-6 inline-block px-6 py-2.5 text-sm">Sign in</Link>
        </div>
      </div>
    );
  }

  const unreadCount = (notificationsQ.data ?? []).filter((n) => !n.is_read).length;

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
      <div className="bg-motion-hero relative overflow-hidden rounded-3xl border border-[#2c2533] p-6 text-white shadow-xl sm:p-8">
        <div className="bg-arch-grid pointer-events-none absolute inset-0 opacity-55" />
        <div className="relative flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-[#f0a569]">Customer Portal</p>
            <h1 className="font-display mt-1 text-3xl font-semibold text-white">Welcome, {user.fullName}</h1>
            <p className="mt-1 text-sm text-[#cfc6d6]">Track enquiries, itemized quote revisions, holds, event workspaces &amp; support cases.</p>
          </div>
          <Link href="/search" className="btn-primary inline-flex items-center px-4 py-2 text-sm">Browse venues &amp; services</Link>
        </div>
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
            ["enquiries", "Enquiries & Quotes"],
            ["bookings", "Reservations"],
            ["events", "Events"],
            ["inbox", unreadCount > 0 ? `Inbox (${unreadCount})` : "Inbox"],
            ["support", "Support"],
            ["shortlist", "Shortlist"],
          ] as const
        ).map(([k, label]) => (
          <button
            key={k}
            onClick={() => setTab(k)}
            className={`rounded-xl px-4 py-2 text-sm font-semibold transition-colors ${
              tab === k ? "bg-[#18151c] text-white" : "text-[#5f5966] hover:bg-[#f4efe6]"
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {/* Enquiries & Itemized Quotes (5A + 6A.03) */}
      {tab === "enquiries" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-12">
          <div className="space-y-3 lg:col-span-5">
            {(enquiriesQ.data ?? []).length === 0 ? (
              <div className="card-elevated p-8 text-center text-sm text-[#5f5966]">
                No enquiries yet. Open any venue listing and submit an enquiry to receive itemized quotes.
              </div>
            ) : (
              enquiriesQ.data?.map((e) => (
                <button
                  key={e.id}
                  type="button"
                  onClick={() => setActiveEnquiryId(e.id)}
                  className={`card-elevated w-full p-4 text-left transition-all ${
                    activeEnquiryId === e.id ? "border-[#c2621a] ring-2 ring-[#c2621a]/20" : "hover:border-[#d6cbb8]"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs font-bold text-[#6f6876]">{e.enquiryReference}</span>
                    <StatusBadge status={e.status} />
                  </div>
                  <p className="mt-1 font-semibold text-[#18151c]">{e.vendorName}</p>
                  <p className="text-xs text-[#5f5966]">
                    {formatDate(e.eventStartAt)} · {e.guestCount} guests {e.roomQuantity > 0 ? `· ${e.roomQuantity} rooms` : ""}
                  </p>
                  {e.declineReason && (
                    <p className="mt-1 text-xs text-rose-700">Declined: {e.declineReason}</p>
                  )}
                </button>
              ))
            )}
          </div>

          <div className="space-y-5 lg:col-span-7">
            {!activeEnquiryId ? (
              <div className="card-elevated p-10 text-center text-sm text-[#5f5966]">
                <MessageSquare className="mx-auto mb-2 h-6 w-6 text-[#c2621a]" />
                Select an enquiry on the left to view messages and itemized quote revisions.
              </div>
            ) : (
              <>
                <div className="card-elevated p-5">
                  <h3 className="font-display text-xl font-semibold">Itemized Quote Revisions</h3>
                  <p className="mt-0.5 text-xs text-[#6f6876]">
                    Accepting the latest valid quote creates a time-limited hold awaiting vendor confirmation.
                  </p>
                  <div className="mt-4 space-y-3">
                    {(quotesQ.data ?? []).length === 0 ? (
                      <p className="text-sm text-[#5f5966]">Waiting for the vendor to send an itemized quote.</p>
                    ) : (
                      quotesQ.data?.map((q) => (
                        <QuoteBreakdown
                          key={q.id}
                          quote={q}
                          action={
                            q.status === "SENT" ? (
                              <button
                                onClick={() => acceptQuoteMut.mutate(q.id)}
                                disabled={acceptQuoteMut.isPending}
                                className="btn-primary px-4 py-1.5 text-xs"
                              >
                                {acceptQuoteMut.isPending ? "Holding…" : "Accept Terms & Hold Date"}
                              </button>
                            ) : null
                          }
                        />
                      ))
                    )}
                  </div>
                </div>

                <div className="card-elevated p-5">
                  <h3 className="font-display text-xl font-semibold">Conversation</h3>
                  <div className="mt-3 max-h-64 space-y-2.5 overflow-y-auto pr-1">
                    {(messagesQ.data ?? []).length === 0 ? (
                      <p className="text-xs text-[#6f6876]">No messages yet.</p>
                    ) : (
                      messagesQ.data?.map((m) => (
                        <div key={m.id} className="rounded-lg bg-[#f7f3ec] p-3 text-xs">
                          <div className="flex justify-between font-semibold text-[#18151c]">
                            <span>{m.senderName}</span>
                            <span className="font-normal text-[#6f6876]">{formatDateTime(m.createdAt)}</span>
                          </div>
                          <p className="mt-1 text-[#3f3a45]">{m.body}</p>
                        </div>
                      ))
                    )}
                  </div>
                  <div className="mt-4 flex gap-2">
                    <input
                      value={replyText}
                      onChange={(e) => setReplyText(e.target.value)}
                      placeholder="Write a message to the vendor…"
                      className="input-field"
                    />
                    <button
                      onClick={() => replyMut.mutate()}
                      disabled={!replyText.trim() || replyMut.isPending}
                      className="btn-primary inline-flex shrink-0 items-center gap-1.5 px-4 text-xs"
                    >
                      <Send className="h-3.5 w-3.5" /> Send
                    </button>
                  </div>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* Reservations & Timeline (5B) */}
      {tab === "bookings" && (
        <div className="mt-6 space-y-4">
          <div className="rounded-xl border border-[#e8e1d5] bg-[#f7f3ec] p-3.5 text-xs text-[#5f5966]">
            Reservations are confirmed by the vendor — no online payment collection or paid receipts in this release.
          </div>
          {(bookingsQ.data ?? []).length === 0 ? (
            <div className="card-elevated p-10 text-center text-sm text-[#5f5966]">No reservations yet.</div>
          ) : (
            bookingsQ.data?.map((b) => (
              <div key={b.id} className="card-elevated p-5">
                <div className="flex flex-wrap items-center justify-between gap-4">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-bold text-[#6f6876]">{b.bookingReference}</span>
                      <StatusBadge status={b.status} />
                    </div>
                    <h3 className="font-display mt-1 text-xl font-semibold">{b.vendorName}</h3>
                    <p className="text-sm text-[#5f5966]">
                      {b.resourceName} · {formatDateTime(b.startAt)} ({b.slotLabel || "Custom"})
                    </p>
                    {b.status === "TEMPORARILY_HELD" && b.holdExpiresAt && (
                      <p className="mt-1 text-xs font-medium text-amber-800">
                        Pending vendor decision · Hold deadline: {formatDateTime(b.holdExpiresAt)}
                      </p>
                    )}
                  </div>
                  <div className="flex items-center gap-2">
                    <button
                      onClick={() => setHistoryBookingId(historyBookingId === b.id ? null : b.id)}
                      className="btn-secondary inline-flex items-center gap-1 px-3 py-1.5 text-xs"
                    >
                      <History className="h-3.5 w-3.5" /> Timeline
                    </button>
                    {["TEMPORARILY_HELD", "CONFIRMED"].includes(b.status) && (
                      <button
                        onClick={() => cancelMut.mutate(b.id)}
                        disabled={cancelMut.isPending}
                        className="btn-secondary inline-flex items-center gap-1 px-3 py-1.5 text-xs text-rose-700"
                      >
                        <XCircle className="h-3.5 w-3.5" /> Cancel
                      </button>
                    )}
                  </div>
                </div>
                {historyBookingId === b.id && (
                  <div className="mt-4 space-y-2 border-t border-[#efe9df] pt-3">
                    {(historyQ.data ?? []).length === 0 ? (
                      <p className="text-xs text-[#6f6876]">No recorded timeline events yet.</p>
                    ) : (
                      historyQ.data?.map((h) => (
                        <div key={h.id} className="flex flex-wrap justify-between gap-2 text-xs">
                          <span>
                            <span className="font-semibold text-[#18151c]">{h.eventType.replaceAll("_", " ")}</span>
                            {h.toStatus ? ` → ${h.toStatus}` : ""}
                            {h.reason ? ` — ${h.reason}` : ""}
                          </span>
                          <span className="text-[#6f6876]">{formatDateTime(h.createdAt)}</span>
                        </div>
                      ))
                    )}
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      )}

      {/* Events */}
      {tab === "events" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-3">
          <div className="card-elevated h-fit p-5">
            <h3 className="font-display text-xl font-semibold inline-flex items-center gap-2"><Plus className="h-4 w-4 text-[#c2621a]" /> New Event Workspace</h3>
            <div className="mt-4 space-y-3">
              <input value={evTitle} onChange={(e) => setEvTitle(e.target.value)} placeholder="Event title" className="input-field" />
              <input value={evCity} onChange={(e) => setEvCity(e.target.value)} placeholder="City" className="input-field" />
              <input type="date" value={evStart} onChange={(e) => setEvStart(e.target.value)} className="input-field" />
              <input type="number" min={1} value={evGuests} onChange={(e) => setEvGuests(e.target.value)} placeholder="Estimated guests" className="input-field" />
              <button onClick={() => createEventMut.mutate()} disabled={!evTitle || createEventMut.isPending} className="btn-primary w-full py-2 text-sm">
                Create Workspace
              </button>
            </div>
          </div>
          <div className="space-y-4 lg:col-span-2">
            {(eventsQ.data ?? []).map((ev) => (
              <div key={ev.id} className="card-elevated p-5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-2">
                      <CalendarDays className="h-4 w-4 text-[#c2621a]" />
                      <h3 className="font-display text-xl font-semibold">{ev.title}</h3>
                    </div>
                    <p className="mt-1 text-sm text-[#5f5966]">{ev.eventType} · {ev.city} · {formatDate(ev.startDate)} · {ev.guestCount} guests</p>
                  </div>
                  <StatusBadge status={ev.status} />
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Notifications Inbox (7.08) */}
      {tab === "inbox" && (
        <div className="mt-6 space-y-3">
          {(notificationsQ.data ?? []).length === 0 ? (
            <div className="card-elevated p-10 text-center text-sm text-[#5f5966]">
              <Bell className="mx-auto mb-2 h-6 w-6 text-[#c2621a]" /> No notifications yet.
            </div>
          ) : (
            notificationsQ.data?.map((n) => (
              <div key={n.id} className={`card-elevated flex flex-wrap items-center justify-between gap-3 p-4 text-sm ${n.is_read ? "opacity-75" : "border-[#c2621a]/50"}`}>
                <div>
                  <p className="font-semibold text-[#18151c]">{n.title}</p>
                  <p className="text-xs text-[#5f5966]">{n.body}</p>
                  <p className="mt-1 text-[11px] text-[#7a7380]">{formatDateTime(n.created_at)}</p>
                </div>
                {!n.is_read && (
                  <button onClick={() => readNotifMut.mutate(n.id)} className="btn-secondary px-3 py-1.5 text-xs">
                    Mark read
                  </button>
                )}
              </div>
            ))
          )}
        </div>
      )}

      {/* Support Tickets (7.06) */}
      {tab === "support" && (
        <div className="mt-6 grid gap-6 lg:grid-cols-3">
          <div className="card-elevated h-fit space-y-3 p-5">
            <h3 className="font-display text-xl font-semibold inline-flex items-center gap-2"><LifeBuoy className="h-4 w-4 text-[#c2621a]" /> Open Support Case</h3>
            <select value={tkBookingId} onChange={(e) => setTkBookingId(e.target.value)} className="input-field">
              <option value="">No specific booking</option>
              {(bookingsQ.data ?? []).map((b) => (
                <option key={b.id} value={b.id}>{b.bookingReference} — {b.vendorName}</option>
              ))}
            </select>
            <select value={tkCategory} onChange={(e) => setTkCategory(e.target.value)} className="input-field">
              <option value="BOOKING_HELP">Booking Help</option>
              <option value="AVAILABILITY">Availability Issue</option>
              <option value="CANCELLATION">Cancellation</option>
              <option value="OTHER">Other</option>
            </select>
            <input value={tkSubject} onChange={(e) => setTkSubject(e.target.value)} placeholder="Subject" className="input-field" />
            <textarea rows={3} value={tkBody} onChange={(e) => setTkBody(e.target.value)} placeholder="Describe your issue…" className="input-field" />
            <button onClick={() => ticketMut.mutate()} disabled={!tkSubject || !tkBody || ticketMut.isPending} className="btn-primary w-full py-2 text-sm">
              Submit Ticket
            </button>
          </div>
          <div className="space-y-3 lg:col-span-2">
            {(ticketsQ.data ?? []).length === 0 ? (
              <div className="card-elevated p-8 text-center text-sm text-[#5f5966]">No support tickets opened yet.</div>
            ) : (
              ticketsQ.data?.map((t) => (
                <div key={t.id} className="card-elevated p-4 text-sm">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs font-bold text-[#6f6876]">{t.ticket_reference}</span>
                    <StatusBadge status={t.status} />
                  </div>
                  <p className="mt-1 font-semibold">{t.subject}</p>
                  <p className="text-xs text-[#5f5966]">{t.category} · {formatDateTime(t.created_at)}</p>
                  {t.resolution_text && <p className="mt-2 rounded bg-emerald-50 p-2 text-xs text-emerald-900">{t.resolution_text}</p>}
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {/* Shortlist */}
      {tab === "shortlist" && (
        <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {(shortlistQ.data ?? []).length === 0 ? (
            <div className="card-elevated col-span-full p-10 text-center text-sm text-[#5f5966]">
              <Heart className="mx-auto mb-2 h-6 w-6 text-[#c2621a]" /> No shortlisted vendors yet.
            </div>
          ) : (
            shortlistQ.data?.map((v) => (
              <Link key={v.id} href={`/vendors/${v.slug}`} className="card-elevated p-4 hover:border-[#c2621a]">
                <p className="text-xs font-semibold text-[#c2621a]">{v.categoryName}</p>
                <p className="font-display mt-1 text-lg font-semibold">{v.businessName}</p>
                <p className="mt-1 text-xs text-[#5f5966]">{v.city} · Quote on request</p>
              </Link>
            ))
          )}
        </div>
      )}
    </div>
  );
}
