package com.eventplatform.payment;

import com.eventplatform.ledger.LedgerService;
import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.CurrentUserService;
import com.eventplatform.shared.MoneyUtils;
import com.eventplatform.shared.PlatformConfigService;
import com.eventplatform.vendor.VendorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class PaymentController {

    private final PaymentService paymentService;
    private final LedgerService ledgerService;
    private final VendorService vendorService;
    private final PlatformConfigService configService;
    private final CurrentUserService currentUserService;

    public PaymentController(PaymentService paymentService,
                             LedgerService ledgerService,
                             VendorService vendorService,
                             PlatformConfigService configService,
                             CurrentUserService currentUserService) {
        this.paymentService = paymentService;
        this.ledgerService = ledgerService;
        this.vendorService = vendorService;
        this.configService = configService;
        this.currentUserService = currentUserService;
    }

    public record CreateOrderRequest(
            @NotNull UUID bookingId,
            @NotBlank String paymentType,
            @Min(0) long vendorPortionPaise
    ) {}

    public record RefundRequest(
            @Min(1) long vendorPortionPaise,
            @NotBlank String reason
    ) {}

    @GetMapping("/api/v1/public/fee-preview")
    public ApiResponse<MoneyUtils.FeeBreakdown> feePreview(@RequestParam long vendorAmountPaise) {
        return ApiResponse.ok(configService.calculateBookingFees(vendorAmountPaise));
    }

    @PostMapping("/api/v1/payments/orders")
    public ResponseEntity<ApiResponse<PaymentService.PaymentDto>> createOrder(
            @Valid @RequestBody CreateOrderRequest req,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        var order = paymentService.createOrder(
                currentUserService.requireUser(), req.bookingId(), req.paymentType(),
                req.vendorPortionPaise(), idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(order));
    }

    @PostMapping("/api/v1/payments/{paymentId}/sandbox-capture")
    public ApiResponse<PaymentService.PaymentDto> sandboxCapture(@PathVariable UUID paymentId) {
        return ApiResponse.ok(paymentService.captureSandboxPayment(currentUserService.requireUser(), paymentId),
                "Sandbox payment captured, booking confirmed, ledger posted, and split settlement scheduled.");
    }

    @PostMapping("/api/v1/payments/webhooks/{provider}")
    public ApiResponse<Map<String, String>> webhook(
            @PathVariable String provider,
            @RequestHeader("X-Webhook-Event-Id") String eventId,
            @RequestHeader(value = "X-Webhook-Event-Type", defaultValue = "payment.captured") String eventType,
            @RequestHeader("X-Webhook-Signature") String signature,
            @RequestBody String rawPayload) {
        String outcome = paymentService.processWebhook(provider, eventId, eventType, rawPayload, signature);
        return ApiResponse.ok(Map.of("outcome", outcome));
    }

    @GetMapping("/api/v1/payments/mine")
    public ApiResponse<List<PaymentService.PaymentDto>> myPayments() {
        return ApiResponse.ok(paymentService.listForCustomer(currentUserService.requireUserId()));
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @PostMapping("/api/v1/admin/payments/{paymentId}/refund")
    public ApiResponse<PaymentService.RefundDto> refund(
            @PathVariable UUID paymentId, @Valid @RequestBody RefundRequest req) {
        return ApiResponse.ok(paymentService.requestAndProcessRefund(
                currentUserService.requireUser(), paymentId, req.vendorPortionPaise(), req.reason()));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/settlements")
    public ApiResponse<List<LedgerService.SettlementDto>> vendorSettlements(@RequestParam(required = false) UUID vendorId) {
        UUID owned = vendorService.requireOwnedVendorId(currentUserService.requireUser(), vendorId);
        return ApiResponse.ok(ledgerService.listSettlementsForVendor(owned));
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/payments")
    public ApiResponse<List<PaymentService.PaymentDto>> adminPayments() {
        return ApiResponse.ok(paymentService.listAllForAdmin());
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/settlements")
    public ApiResponse<List<LedgerService.SettlementDto>> adminSettlements() {
        return ApiResponse.ok(ledgerService.listAllSettlements());
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @PostMapping("/api/v1/admin/settlements/{settlementId}/settle")
    public ApiResponse<LedgerService.SettlementDto> settle(@PathVariable UUID settlementId) {
        return ApiResponse.ok(ledgerService.markSettlementSettled(settlementId, currentUserService.requireUserId()));
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/ledger/reconciliation")
    public ApiResponse<Map<String, Object>> reconciliation() {
        return ApiResponse.ok(ledgerService.getReconciliationSummary());
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/ledger/entries")
    public ApiResponse<List<LedgerService.JournalEntryDto>> entries(@RequestParam(defaultValue = "30") int limit) {
        return ApiResponse.ok(ledgerService.listRecentEntries(limit));
    }
}
