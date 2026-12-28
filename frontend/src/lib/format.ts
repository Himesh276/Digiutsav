export function formatINR(paise: number | undefined | null): string {
  const safe = Number.isFinite(Number(paise)) ? Number(paise) : 0;
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: safe % 100 === 0 ? 0 : 2,
  }).format(safe / 100);
}

export function formatDate(iso: string | undefined | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleDateString("en-IN", {
    day: "numeric",
    month: "short",
    year: "numeric",
  });
}

export function formatDateTime(iso: string | undefined | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString("en-IN", {
    day: "numeric",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function safeJsonArray(raw: string | undefined | null): string[] {
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.map(String) : [];
  } catch {
    return [];
  }
}

export function statusTone(status: string): string {
  switch (status) {
    case "APPROVED":
    case "VERIFIED":
    case "CONFIRMED":
    case "CAPTURED":
    case "SETTLED":
    case "COMPLETED":
    case "ACTIVE":
    case "RESOLVED":
    case "DONE":
    case "ACCEPTED":
      return "bg-emerald-50 text-emerald-800 border-emerald-200";
    case "TEMPORARILY_HELD":
    case "PENDING_REVIEW":
    case "PENDING":
    case "SCHEDULED":
    case "QUOTED":
    case "OPEN":
    case "SUBMITTED":
    case "IN_PROGRESS":
    case "PLANNING":
      return "bg-amber-50 text-amber-800 border-amber-200";
    case "CANCELLED":
    case "EXPIRED":
    case "FAILED":
    case "REJECTED":
    case "SUSPENDED":
    case "PAUSED":
    case "DECLINED":
      return "bg-rose-50 text-rose-800 border-rose-200";
    default:
      return "bg-stone-100 text-stone-700 border-stone-200";
  }
}
