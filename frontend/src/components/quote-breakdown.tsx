import { AlertTriangle, CheckCircle2, Clock } from "lucide-react";
import { formatINR, formatDateTime } from "@/lib/format";
import { StatusBadge } from "@/components/status-badge";
import type { Quote } from "@/types/api";

/**
 * Feature 6A.03: Shared itemized quotation summary rendered identically for
 * customers and vendors. Explicitly shows NO Pay button and NO platform fees.
 */
export function QuoteBreakdown({
  quote,
  action,
}: {
  quote: Quote;
  action?: React.ReactNode;
}) {
  return (
    <div className="rounded-xl border border-[#e6dfd2] bg-[#fcfbf8] p-4 sm:p-5">
      <div className="flex flex-wrap items-start justify-between gap-2 border-b border-[#efe9df] pb-3">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <span className="font-mono text-xs font-bold text-[#6f6876]">
              {quote.quoteReference}
            </span>
            <span className="rounded-md bg-stone-100 px-2 py-0.5 text-[11px] font-semibold text-stone-700">
              v{quote.versionNumber}
            </span>
            <StatusBadge status={quote.status} />
          </div>
          <p className="mt-1 text-xs text-[#6f6876] inline-flex items-center gap-1">
            <Clock className="h-3.5 w-3.5" /> Valid until {formatDateTime(quote.validUntil)} · Does not reserve inventory until held
          </p>
        </div>
        <div className="text-right">
          <p className="text-[11px] uppercase tracking-wider text-[#7a7380]">Agreed Subtotal</p>
          <p className="text-lg font-bold text-[#18151c]">{formatINR(quote.subtotalPaise)}</p>
        </div>
      </div>

      <div className="mt-3 overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead className="border-b border-[#efe9df] text-[11px] uppercase text-[#6f6876]">
            <tr>
              <th className="py-2 pr-3">Item</th>
              <th className="py-2 pr-3">Type</th>
              <th className="py-2 pr-3 text-right">Units (Qty × Nights)</th>
              <th className="py-2 pr-3 text-right">Unit Rate</th>
              <th className="py-2 text-right">Line Total</th>
            </tr>
          </thead>
          <tbody>
            {quote.lineItems.map((li) => (
              <tr key={li.id} className="border-b border-[#f3ede3] last:border-b-0">
                <td className="py-2 pr-3 font-medium text-[#18151c]">{li.label}</td>
                <td className="py-2 pr-3 text-[#6f6876]">{li.itemType.replaceAll("_", " ")}</td>
                <td className="py-2 pr-3 text-right text-[#4f4957]">
                  {li.computedUnits} ({li.quantity} × {li.nights})
                </td>
                <td className="py-2 pr-3 text-right text-[#4f4957]">
                  {li.itemType === "UNKNOWN_CHARGE"
                    ? "TBD"
                    : li.itemType === "EXCLUSION"
                    ? "Excluded"
                    : li.unitPricePaise !== null && li.unitPricePaise !== undefined
                    ? formatINR(li.unitPricePaise)
                    : "Quote only"}
                </td>
                <td className="py-2 text-right font-semibold text-[#18151c]">
                  {li.itemType === "UNKNOWN_CHARGE"
                    ? "Unknown"
                    : li.itemType === "EXCLUSION"
                    ? "—"
                    : formatINR(li.lineTotalPaise)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {quote.hasUnknownCharges && (
        <div className="mt-3 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
          <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
          <span>Includes unpriced / variable charges marked TBD. Confirm final terms directly with the vendor.</span>
        </div>
      )}

      {(quote.exclusionsSummary || quote.cancellationTerms || quote.changeSummary) && (
        <div className="mt-3 space-y-1 text-xs text-[#5f5966]">
          {quote.changeSummary && (
            <p><span className="font-semibold text-[#18151c]">Revision note:</span> {quote.changeSummary}</p>
          )}
          {quote.exclusionsSummary && (
            <p><span className="font-semibold text-[#18151c]">Exclusions:</span> {quote.exclusionsSummary}</p>
          )}
          {quote.cancellationTerms && (
            <p><span className="font-semibold text-[#18151c]">Cancellation terms:</span> {quote.cancellationTerms}</p>
          )}
        </div>
      )}

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-[#efe9df] pt-3 text-xs">
        <span className="inline-flex items-center gap-1.5 text-[#0f5c4d]">
          <CheckCircle2 className="h-3.5 w-3.5" /> No online payment collected — reservation confirmed by vendor.
        </span>
        {action}
      </div>
    </div>
  );
}
