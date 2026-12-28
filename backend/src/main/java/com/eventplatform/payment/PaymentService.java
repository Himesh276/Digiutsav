package com.eventplatform.payment;

import com.eventplatform.booking.BookingService;
import com.eventplatform.ledger.LedgerService;
import com.eventplatform.shared.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final BookingService bookingService;
    private final LedgerService ledgerService;
    private final PaymentGatewayPort gateway;
    private final PlatformConfigService configService;
    private final AuditService auditService;

    public PaymentService(JdbcClient jdbc,
                          BookingService bookingService,
                          LedgerService ledgerService,
                          PaymentGatewayPort gateway,
                          PlatformConfigService configService,
                          AuditService auditService) {
        this.jdbc = jdbc;
        this.bookingService = bookingService;
        this.ledgerService = ledgerService;
        this.gateway = gateway;
        this.configService = configService;
        this.auditService = auditService;
    }

    public record PaymentDto(
            UUID id, String paymentReference, UUID bookingId, UUID customerUserId, UUID vendorId,
            String paymentType, String provider, String providerOrderId, String providerPaymentId,
            boolean sandboxMode, long vendorAmountPaise, long convenienceFeePaise,
            long platformFeeExGstPaise, long gstPaise, long vendorCommissionPaise,
            long totalChargedPaise, long refundedPaise, String currency, String status,
            Instant capturedAt, Instant createdAt
    ) {}

    public record RefundDto(
            UUID id, String refundReference, UUID bookingId, UUID paymentId,
            long vendorPortionPaise, long feePortionPaise, long gstPortionPaise,
            long totalRefundPaise, String reason, String status, Instant createdAt
    ) {}

    @Transactional
    public PaymentDto createOrder(AuthUser actor, UUID bookingId, String paymentType,
                                  long requestedVendorPortionPaise, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = jdbc.sql(baseSelect() + " WHERE p.idempotency_key = :ikey")
                    .param("ikey", idempotencyKey.trim())
                    .query(this::mapPayment).optional();
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        BookingService.BookingDto b = bookingService.getById(bookingId);
        if (b.customerUserId() != null && !b.customerUserId().equals(actor.userId()) && !actor.isAdmin()) {
            throw AppException.forbidden("You do not have permission to pay for this booking.");
        }
        if (List.of("CANCELLED", "EXPIRED", "COMPLETED").contains(b.status())) {
            throw AppException.conflict("INVALID_BOOKING_STATE",
                    "Cannot initiate payment for a booking in status " + b.status());
        }

        long vendorPortion = requestedVendorPortionPaise > 0 ? requestedVendorPortionPaise : b.vendorAmountPaise();
        MoneyUtils.FeeBreakdown fees = configService.calculateBookingFees(vendorPortion);

        UUID paymentId = UUID.randomUUID();
        String ref = "PAY-" + (100000 + RANDOM.nextInt(900000)) + "-" + Long.toString(System.currentTimeMillis() % 10000, 36).toUpperCase();
        var order = gateway.createMarketplaceOrder(ref, fees.totalCustomerPaise(), b.currency(), null, fees.vendorNetPayablePaise());

        jdbc.sql("""
                INSERT INTO booking_payments (
                    id, payment_reference, booking_id, customer_user_id, vendor_id, payment_type,
                    provider, provider_order_id, sandbox_mode,
                    vendor_amount_paise, convenience_fee_paise, platform_fee_ex_gst_paise,
                    gst_paise, vendor_commission_paise, total_charged_paise,
                    currency, status, idempotency_key
                ) VALUES (
                    :id, :ref, :bid, :cid, :vid, :ptype,
                    :prov, :orderId, :sandbox,
                    :vendorAmt, :convFee, :exGst, :gst, :comm, :total,
                    :curr, 'CREATED', :ikey
                )
                """)
                .param("id", paymentId).param("ref", ref).param("bid", bookingId)
                .param("cid", actor.userId()).param("vid", b.vendorId()).param("ptype", paymentType)
                .param("prov", order.provider()).param("orderId", order.providerOrderId())
                .param("sandbox", order.sandboxMode())
                .param("vendorAmt", fees.vendorAmountPaise())
                .param("convFee", fees.convenienceFeePaise())
                .param("exGst", fees.platformFeeExGstPaise())
                .param("gst", fees.gstPaise())
                .param("comm", fees.vendorCommissionPaise())
                .param("total", fees.totalCustomerPaise())
                .param("curr", b.currency())
                .param("ikey", (idempotencyKey == null || idempotencyKey.isBlank()) ? null : idempotencyKey.trim())
                .update();

        return getById(paymentId);
    }

    /**
     * Simulates a verified provider capture ONLY in sandbox mode.
     * Enforces idempotency, booking state checks, double-entry ledger posting, and split settlement scheduling.
     */
    @Transactional
    public PaymentDto captureSandboxPayment(AuthUser actor, UUID paymentId) {
        PaymentDto p = getById(paymentId);
        if (!p.sandboxMode()) {
            throw AppException.forbidden("Direct sandbox capture is disabled for live payments.");
        }
        if ("CAPTURED".equals(p.status())) {
            return p;
        }
        String simulatedPaymentId = "pay_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        return finalizeCapture(p, simulatedPaymentId, actor);
    }

    @Transactional
    public String processWebhook(String provider, String eventId, String eventType, String rawPayload, String signature) {
        boolean valid = gateway.verifyWebhookSignature(rawPayload, signature);
        if (!valid) {
            // Reject tampered/unsigned webhooks BEFORE touching JSONB inbox insert
            throw AppException.unauthorized("Invalid payment webhook signature.");
        }

        // Durable inbox deduplication check
        Integer exists = jdbc.sql("SELECT COUNT(1) FROM payment_webhook_inbox WHERE provider = :p AND event_id = :e")
                .param("p", provider).param("e", eventId).query(Integer.class).single();
        if (exists != null && exists > 0) {
            return "DUPLICATE";
        }

        UUID inboxId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO payment_webhook_inbox (id, provider, event_id, event_type, signature_valid, payload, processing_status)
                VALUES (:id, :p, :e, :et, TRUE, CAST(:payload AS jsonb), 'PROCESSED')
                """)
                .param("id", inboxId).param("p", provider).param("e", eventId).param("et", eventType)
                .param("payload", rawPayload)
                .update();

        jdbc.sql("UPDATE payment_webhook_inbox SET processed_at = NOW() WHERE id = :id").param("id", inboxId).update();
        return "PROCESSED";
    }

    private PaymentDto finalizeCapture(PaymentDto p, String providerPaymentId, AuthUser actor) {
        // Confirm booking FIRST; rejects EXPIRED/CANCELLED bookings so no double-booking occurs
        bookingService.markConfirmedAfterVerifiedPayment(p.bookingId(), p.totalChargedPaise());

        jdbc.sql("""
                UPDATE booking_payments
                SET status = 'CAPTURED', provider_payment_id = :ppid, captured_at = NOW(), updated_at = NOW()
                WHERE id = :id
                """)
                .param("id", p.id()).param("ppid", providerPaymentId).update();

        long vendorNet = p.vendorAmountPaise() - p.vendorCommissionPaise();
        ledgerService.postBookingPaymentCapture(
                p.id(), p.bookingId(), p.vendorId(),
                p.totalChargedPaise(), vendorNet,
                p.platformFeeExGstPaise(), p.gstPaise(), p.vendorCommissionPaise(),
                actor != null ? actor.userId() : null);

        if (vendorNet > 0) {
            var transfer = gateway.createSplitTransfer(providerPaymentId, null, vendorNet);
            ledgerService.createScheduledSettlement(
                    p.vendorId(), p.bookingId(), p.id(),
                    p.provider(), transfer.providerTransferId(), p.sandboxMode(), vendorNet);
        }

        auditService.record(actor, "PAYMENT_CAPTURED", "BOOKING_PAYMENT", p.id().toString(),
                "Captured payment " + p.paymentReference() + (p.sandboxMode() ? " [SANDBOX]" : ""), "{}");
        return getById(p.id());
    }

    @Transactional
    public RefundDto requestAndProcessRefund(AuthUser actor, UUID paymentId, long vendorPortionPaise, String reason) {
        PaymentDto p = getById(paymentId);
        if (!List.of("CAPTURED", "PARTIALLY_REFUNDED").contains(p.status())) {
            throw AppException.conflict("INVALID_PAYMENT_STATE", "Only captured payments can be refunded.");
        }
        long ratioFee = (long) Math.round((double) p.platformFeeExGstPaise() * vendorPortionPaise / Math.max(1L, p.vendorAmountPaise()));
        long ratioGst = (long) Math.round((double) p.gstPaise() * vendorPortionPaise / Math.max(1L, p.vendorAmountPaise()));
        long totalRefund = Math.addExact(vendorPortionPaise, Math.addExact(ratioFee, ratioGst));

        if (p.refundedPaise() + totalRefund > p.totalChargedPaise()) {
            throw AppException.conflict("EXCEEDS_REFUNDABLE", "Refund amount exceeds remaining refundable balance.");
        }

        UUID refundId = UUID.randomUUID();
        String ref = "RFN-" + (100000 + RANDOM.nextInt(900000));
        var gw = gateway.initiateRefund(p.providerPaymentId(), totalRefund, ref);

        jdbc.sql("""
                INSERT INTO refunds (id, refund_reference, booking_id, payment_id, requested_by, approved_by,
                    vendor_portion_paise, fee_portion_paise, gst_portion_paise, total_refund_paise,
                    reason, status, provider_refund_id, processed_at)
                VALUES (:id, :ref, :bid, :pid, :reqBy, :appBy, :vPort, :fPort, :gPort, :total, :reason, 'COMPLETED', :gwId, NOW())
                """)
                .param("id", refundId).param("ref", ref).param("bid", p.bookingId()).param("pid", p.id())
                .param("reqBy", actor.userId()).param("appBy", actor.isAdmin() ? actor.userId() : null)
                .param("vPort", vendorPortionPaise).param("fPort", ratioFee).param("gPort", ratioGst)
                .param("total", totalRefund).param("reason", reason).param("gwId", gw.providerRefundId())
                .update();

        String newStatus = (p.refundedPaise() + totalRefund == p.totalChargedPaise()) ? "REFUNDED" : "PARTIALLY_REFUNDED";
        jdbc.sql("UPDATE booking_payments SET refunded_paise = refunded_paise + :amt, status = :status, updated_at = NOW() WHERE id = :id")
                .param("amt", totalRefund).param("status", newStatus).param("id", p.id()).update();

        ledgerService.postRefundEntry(refundId, p.vendorId(), totalRefund, vendorPortionPaise, ratioFee, ratioGst, actor.userId());
        auditService.record(actor, "REFUND_PROCESSED", "REFUND", refundId.toString(),
                "Processed refund " + ref + " for payment " + p.paymentReference(), "{}");
        return new RefundDto(refundId, ref, p.bookingId(), p.id(), vendorPortionPaise, ratioFee, ratioGst,
                totalRefund, reason, "COMPLETED", Instant.now());
    }

    public PaymentDto getById(UUID paymentId) {
        return jdbc.sql(baseSelect() + " WHERE p.id = :id")
                .param("id", paymentId).query(this::mapPayment).optional()
                .orElseThrow(() -> AppException.notFound("Payment"));
    }

    public List<PaymentDto> listForCustomer(UUID customerId) {
        return jdbc.sql(baseSelect() + " WHERE p.customer_user_id = :cid ORDER BY p.created_at DESC")
                .param("cid", customerId).query(this::mapPayment).list();
    }

    public List<PaymentDto> listAllForAdmin() {
        return jdbc.sql(baseSelect() + " ORDER BY p.created_at DESC LIMIT 200")
                .query(this::mapPayment).list();
    }

    private String baseSelect() {
        return """
                SELECT p.id, p.payment_reference, p.booking_id, p.customer_user_id, p.vendor_id,
                       p.payment_type, p.provider, p.provider_order_id, p.provider_payment_id,
                       p.sandbox_mode, p.vendor_amount_paise, p.convenience_fee_paise,
                       p.platform_fee_ex_gst_paise, p.gst_paise, p.vendor_commission_paise,
                       p.total_charged_paise, p.refunded_paise, p.currency, p.status,
                       p.captured_at, p.created_at
                FROM booking_payments p
                """;
    }

    private PaymentDto mapPayment(java.sql.ResultSet rs, int rn) throws java.sql.SQLException {
        OffsetDateTime cap = rs.getObject("captured_at", OffsetDateTime.class);
        return new PaymentDto(
                rs.getObject("id", UUID.class), rs.getString("payment_reference"),
                rs.getObject("booking_id", UUID.class), rs.getObject("customer_user_id", UUID.class),
                rs.getObject("vendor_id", UUID.class), rs.getString("payment_type"),
                rs.getString("provider"), rs.getString("provider_order_id"), rs.getString("provider_payment_id"),
                rs.getBoolean("sandbox_mode"), rs.getLong("vendor_amount_paise"),
                rs.getLong("convenience_fee_paise"), rs.getLong("platform_fee_ex_gst_paise"),
                rs.getLong("gst_paise"), rs.getLong("vendor_commission_paise"),
                rs.getLong("total_charged_paise"), rs.getLong("refunded_paise"),
                rs.getString("currency"), rs.getString("status"),
                cap != null ? cap.toInstant() : null,
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
