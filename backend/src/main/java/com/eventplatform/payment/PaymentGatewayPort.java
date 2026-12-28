package com.eventplatform.payment;

/**
 * Provider-agnostic marketplace split-payment gateway port (Razorpay Route / Cashfree Easy Split).
 */
public interface PaymentGatewayPort {

    record OrderResult(String provider, String providerOrderId, boolean sandboxMode) {}

    record TransferResult(String providerTransferId, boolean sandboxMode) {}

    record RefundResult(String providerRefundId, boolean sandboxMode) {}

    String providerCode();

    OrderResult createMarketplaceOrder(String paymentReference, long totalPaise, String currency, String vendorPayoutRef, long vendorSharePaise);

    TransferResult createSplitTransfer(String providerPaymentId, String vendorPayoutRef, long vendorSharePaise);

    RefundResult initiateRefund(String providerPaymentId, long amountPaise, String refundReference);

    boolean verifyWebhookSignature(String rawPayload, String providedSignature);
}
