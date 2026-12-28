package com.eventplatform.payment;

import com.eventplatform.shared.PlatformProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Clearly marked SANDBOX adapter modelling Razorpay Route split-payment & HMAC-SHA256 webhooks.
 * Never performs live fund movement or real payouts.
 */
@Component
public class SandboxRazorpayRouteAdapter implements PaymentGatewayPort {

    private final PlatformProperties properties;

    public SandboxRazorpayRouteAdapter(PlatformProperties properties) {
        this.properties = properties;
    }

    @Override
    public String providerCode() {
        return "sandbox_razorpay_route";
    }

    @Override
    public OrderResult createMarketplaceOrder(String paymentReference, long totalPaise, String currency,
                                              String vendorPayoutRef, long vendorSharePaise) {
        String orderId = "order_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        return new OrderResult(providerCode(), orderId, true);
    }

    @Override
    public TransferResult createSplitTransfer(String providerPaymentId, String vendorPayoutRef, long vendorSharePaise) {
        String transferId = "trf_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        return new TransferResult(transferId, true);
    }

    @Override
    public RefundResult initiateRefund(String providerPaymentId, long amountPaise, String refundReference) {
        String refundId = "rfnd_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        return new RefundResult(refundId, true);
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String providedSignature) {
        if (rawPayload == null || providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        String expected = computeHmacSha256(rawPayload, properties.payments().webhookSecret());
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                providedSignature.trim().getBytes(StandardCharsets.UTF_8));
    }

    public String computeHmacSha256(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC computation failed", e);
        }
    }
}
