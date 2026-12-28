package com.eventplatform.ledger;

import com.eventplatform.shared.AppException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LedgerService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcClient jdbc;

    public LedgerService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record JournalLineInput(String accountCode, UUID vendorId, String direction, long amountPaise, String memo) {}

    public record JournalEntryDto(
            UUID id, String entryReference, String entryType, String referenceType,
            UUID referenceId, UUID vendorId, String description, Instant postedAt,
            List<JournalLineDto> lines
    ) {}

    public record JournalLineDto(
            UUID id, String accountCode, UUID vendorId, String direction, long amountPaise, String memo
    ) {}

    public record SettlementDto(
            UUID id, String settlementReference, UUID vendorId, String vendorName,
            UUID bookingId, UUID paymentId, String provider, String providerTransferId,
            boolean sandboxMode, long amountPaise, String currency, String status,
            Instant scheduledFor, Instant settledAt, String failureReason, int retryCount, Instant createdAt
    ) {}

    public record TrialBalanceRow(String accountCode, String accountName, String accountType, long totalDebitPaise, long totalCreditPaise) {}

    /**
     * Posts a balanced double-entry journal entry. Throws if total debits != total credits.
     * Database triggers guarantee immutability (no UPDATE or DELETE permitted on posted rows).
     */
    @Transactional
    public UUID postBalancedEntry(String entryType, String referenceType, UUID referenceId,
                                  UUID vendorId, String description, List<JournalLineInput> lines, UUID createdBy) {
        if (lines == null || lines.size() < 2) {
            throw AppException.badRequest("INVALID_JOURNAL", "A journal entry requires at least two lines.");
        }
        long debits = 0;
        long credits = 0;
        for (JournalLineInput line : lines) {
            if (line.amountPaise() <= 0) {
                throw AppException.badRequest("INVALID_AMOUNT", "Journal line amount must be positive.");
            }
            if ("DEBIT".equals(line.direction())) {
                debits = Math.addExact(debits, line.amountPaise());
            } else if ("CREDIT".equals(line.direction())) {
                credits = Math.addExact(credits, line.amountPaise());
            } else {
                throw AppException.badRequest("INVALID_DIRECTION", "Journal line direction must be DEBIT or CREDIT.");
            }
        }
        if (debits != credits) {
            throw new IllegalStateException("Unbalanced journal entry rejected: debits=" + debits + " credits=" + credits);
        }

        UUID entryId = UUID.randomUUID();
        String ref = "JE-" + (100000 + RANDOM.nextInt(900000)) + "-" + Long.toString(System.currentTimeMillis() % 10000, 36).toUpperCase();

        jdbc.sql("""
                INSERT INTO journal_entries (id, entry_reference, entry_type, reference_type, reference_id, vendor_id, description, created_by)
                VALUES (:id, :ref, :type, :refType, :refId, :vid, :desc, :by)
                """)
                .param("id", entryId).param("ref", ref).param("type", entryType)
                .param("refType", referenceType).param("refId", referenceId)
                .param("vid", vendorId).param("desc", description).param("by", createdBy)
                .update();

        for (JournalLineInput line : lines) {
            jdbc.sql("""
                    INSERT INTO journal_lines (id, entry_id, account_code, vendor_id, direction, amount_paise, memo)
                    VALUES (:id, :entryId, :acct, :vid, :dir, :amt, :memo)
                    """)
                    .param("id", UUID.randomUUID()).param("entryId", entryId)
                    .param("acct", line.accountCode()).param("vid", line.vendorId())
                    .param("dir", line.direction()).param("amt", line.amountPaise()).param("memo", line.memo())
                    .update();
        }
        return entryId;
    }

    @Transactional
    public void postBookingPaymentCapture(UUID paymentId, UUID bookingId, UUID vendorId,
                                          long totalChargedPaise, long vendorNetPayablePaise,
                                          long platformFeeExGstPaise, long gstPaise,
                                          long vendorCommissionPaise, UUID actorId) {
        var lines = new java.util.ArrayList<JournalLineInput>();
        lines.add(new JournalLineInput("CASH_CLEARING", null, "DEBIT", totalChargedPaise, "Customer booking payment captured"));
        if (vendorNetPayablePaise > 0) {
            lines.add(new JournalLineInput("VENDOR_PAYABLE", vendorId, "CREDIT", vendorNetPayablePaise, "Vendor payable for booking"));
        }
        long netPlatformRev = Math.addExact(platformFeeExGstPaise, vendorCommissionPaise);
        if (netPlatformRev > 0) {
            lines.add(new JournalLineInput("PLATFORM_FEE_REVENUE", null, "CREDIT", netPlatformRev, "Convenience fee revenue (ex-GST)"));
        }
        if (gstPaise > 0) {
            lines.add(new JournalLineInput("GST_OUTPUT_LIABILITY", null, "CREDIT", gstPaise, "Output GST on convenience fee"));
        }
        postBalancedEntry("PAYMENT_CAPTURE", "BOOKING_PAYMENT", paymentId, vendorId,
                "Captured booking payment for booking " + bookingId, lines, actorId);
    }

    @Transactional
    public SettlementDto createScheduledSettlement(UUID vendorId, UUID bookingId, UUID paymentId,
                                                   String provider, String transferRef,
                                                   boolean sandboxMode, long amountPaise) {
        UUID id = UUID.randomUUID();
        String ref = "STL-" + (100000 + RANDOM.nextInt(900000)) + "-" + Long.toString(System.currentTimeMillis() % 10000, 36).toUpperCase();
        OffsetDateTime scheduledFor = OffsetDateTime.now(ZoneOffset.UTC).plusDays(2);
        jdbc.sql("""
                INSERT INTO vendor_settlements (
                    id, settlement_reference, vendor_id, booking_id, payment_id, provider,
                    provider_transfer_id, sandbox_mode, amount_paise, status, scheduled_for
                ) VALUES (
                    :id, :ref, :vid, :bid, :pid, :prov, :tref, :sandbox, :amt, 'SCHEDULED', :sched
                )
                """)
                .param("id", id).param("ref", ref).param("vid", vendorId).param("bid", bookingId)
                .param("pid", paymentId).param("prov", provider).param("tref", transferRef)
                .param("sandbox", sandboxMode).param("amt", amountPaise).param("sched", scheduledFor)
                .update();
        return getSettlement(id);
    }

    @Transactional
    public SettlementDto markSettlementSettled(UUID settlementId, UUID actorId) {
        SettlementDto s = getSettlement(settlementId);
        if ("SETTLED".equals(s.status())) {
            return s;
        }
        jdbc.sql("UPDATE vendor_settlements SET status = 'SETTLED', settled_at = NOW(), updated_at = NOW() WHERE id = :id")
                .param("id", settlementId).update();
        postBalancedEntry("VENDOR_SETTLEMENT", "VENDOR_SETTLEMENT", settlementId, s.vendorId(),
                "Settled payout " + s.settlementReference() + (s.sandboxMode() ? " [SANDBOX]" : ""),
                List.of(
                        new JournalLineInput("VENDOR_PAYABLE", s.vendorId(), "DEBIT", s.amountPaise(), "Settlement released to vendor"),
                        new JournalLineInput("CASH_CLEARING", null, "CREDIT", s.amountPaise(), "Gateway split payout settled")
                ), actorId);
        return getSettlement(settlementId);
    }

    @Transactional
    public void postRefundEntry(UUID refundId, UUID vendorId, long totalRefundPaise,
                                long vendorPortionPaise, long feeExGstPaise, long gstPaise, UUID actorId) {
        var lines = new java.util.ArrayList<JournalLineInput>();
        if (vendorPortionPaise > 0) {
            lines.add(new JournalLineInput("VENDOR_PAYABLE", vendorId, "DEBIT", vendorPortionPaise, "Refund vendor portion"));
        }
        if (feeExGstPaise > 0) {
            lines.add(new JournalLineInput("PLATFORM_FEE_REVENUE", null, "DEBIT", feeExGstPaise, "Refund convenience fee ex-GST"));
        }
        if (gstPaise > 0) {
            lines.add(new JournalLineInput("GST_OUTPUT_LIABILITY", null, "DEBIT", gstPaise, "Reverse GST on refunded fee"));
        }
        lines.add(new JournalLineInput("CASH_CLEARING", null, "CREDIT", totalRefundPaise, "Customer refund issued"));
        postBalancedEntry("REFUND", "REFUND", refundId, vendorId, "Processed customer refund " + refundId, lines, actorId);
    }

    public List<TrialBalanceRow> getTrialBalance() {
        return jdbc.sql("""
                SELECT la.code, la.name, la.account_type,
                       COALESCE(SUM(CASE WHEN jl.direction = 'DEBIT' THEN jl.amount_paise ELSE 0 END), 0) AS debits,
                       COALESCE(SUM(CASE WHEN jl.direction = 'CREDIT' THEN jl.amount_paise ELSE 0 END), 0) AS credits
                FROM ledger_accounts la
                LEFT JOIN journal_lines jl ON jl.account_code = la.code
                GROUP BY la.code, la.name, la.account_type
                ORDER BY la.account_type, la.code
                """)
                .query((rs, rn) -> new TrialBalanceRow(
                        rs.getString("code"), rs.getString("name"), rs.getString("account_type"),
                        rs.getLong("debits"), rs.getLong("credits")))
                .list();
    }

    public Map<String, Object> getReconciliationSummary() {
        List<TrialBalanceRow> tb = getTrialBalance();
        long totalDebits = tb.stream().mapToLong(TrialBalanceRow::totalDebitPaise).sum();
        long totalCredits = tb.stream().mapToLong(TrialBalanceRow::totalCreditPaise).sum();
        return Map.of(
                "totalDebitsPaise", totalDebits,
                "totalCreditsPaise", totalCredits,
                "balanced", totalDebits == totalCredits,
                "accounts", tb
        );
    }

    public List<SettlementDto> listSettlementsForVendor(UUID vendorId) {
        return jdbc.sql(settlementSelect() + " WHERE s.vendor_id = :vid ORDER BY s.created_at DESC")
                .param("vid", vendorId).query(this::mapSettlement).list();
    }

    public List<SettlementDto> listAllSettlements() {
        return jdbc.sql(settlementSelect() + " ORDER BY s.created_at DESC LIMIT 200")
                .query(this::mapSettlement).list();
    }

    public SettlementDto getSettlement(UUID id) {
        return jdbc.sql(settlementSelect() + " WHERE s.id = :id")
                .param("id", id).query(this::mapSettlement).optional()
                .orElseThrow(() -> AppException.notFound("Settlement"));
    }

    public List<JournalEntryDto> listRecentEntries(int limit) {
        int safe = Math.min(Math.max(limit, 1), 100);
        List<JournalEntryDto> entries = jdbc.sql("""
                SELECT id, entry_reference, entry_type, reference_type, reference_id, vendor_id, description, posted_at
                FROM journal_entries ORDER BY posted_at DESC LIMIT :lim
                """)
                .param("lim", safe)
                .query((rs, rn) -> new JournalEntryDto(
                        rs.getObject("id", UUID.class), rs.getString("entry_reference"),
                        rs.getString("entry_type"), rs.getString("reference_type"),
                        rs.getObject("reference_id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getString("description"),
                        rs.getObject("posted_at", OffsetDateTime.class).toInstant(), List.of()))
                .list();
        return entries.stream().map(e -> {
            List<JournalLineDto> lines = jdbc.sql("""
                    SELECT id, account_code, vendor_id, direction, amount_paise, memo
                    FROM journal_lines WHERE entry_id = :eid ORDER BY direction DESC, account_code
                    """)
                    .param("eid", e.id())
                    .query((rs, rn) -> new JournalLineDto(
                            rs.getObject("id", UUID.class), rs.getString("account_code"),
                            rs.getObject("vendor_id", UUID.class), rs.getString("direction"),
                            rs.getLong("amount_paise"), rs.getString("memo")))
                    .list();
            return new JournalEntryDto(e.id(), e.entryReference(), e.entryType(), e.referenceType(),
                    e.referenceId(), e.vendorId(), e.description(), e.postedAt(), lines);
        }).toList();
    }

    private String settlementSelect() {
        return """
                SELECT s.id, s.settlement_reference, s.vendor_id, v.business_name AS vendor_name,
                       s.booking_id, s.payment_id, s.provider, s.provider_transfer_id, s.sandbox_mode,
                       s.amount_paise, s.currency, s.status, s.scheduled_for, s.settled_at,
                       s.failure_reason, s.retry_count, s.created_at
                FROM vendor_settlements s
                JOIN vendors v ON v.id = s.vendor_id
                """;
    }

    private SettlementDto mapSettlement(java.sql.ResultSet rs, int rn) throws java.sql.SQLException {
        OffsetDateTime sched = rs.getObject("scheduled_for", OffsetDateTime.class);
        OffsetDateTime settled = rs.getObject("settled_at", OffsetDateTime.class);
        return new SettlementDto(
                rs.getObject("id", UUID.class), rs.getString("settlement_reference"),
                rs.getObject("vendor_id", UUID.class), rs.getString("vendor_name"),
                rs.getObject("booking_id", UUID.class), rs.getObject("payment_id", UUID.class),
                rs.getString("provider"), rs.getString("provider_transfer_id"),
                rs.getBoolean("sandbox_mode"), rs.getLong("amount_paise"),
                rs.getString("currency"), rs.getString("status"),
                sched != null ? sched.toInstant() : null,
                settled != null ? settled.toInstant() : null,
                rs.getString("failure_reason"), rs.getInt("retry_count"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
