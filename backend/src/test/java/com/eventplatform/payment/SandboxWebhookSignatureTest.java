package com.eventplatform.payment;

import com.eventplatform.shared.PlatformProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SandboxWebhookSignatureTest {

    private PlatformProperties testProps() {
        return new PlatformProperties(
                new PlatformProperties.Brand("UtsavSetu", "Tagline", "support@example.com", "INR", "en-IN", "en-IN,te-IN", "Asia/Kolkata"),
                new PlatformProperties.Auth("local", "https://auth.example", "a".repeat(64), 30, 14, "", false),
                new PlatformProperties.Cors(List.of("http://localhost:3000")),
                new PlatformProperties.Payments("sandbox_razorpay_route", "test_webhook_secret_key", true),
                new PlatformProperties.Booking(15, 30000, 72),
                new PlatformProperties.Storage("local", "", "ap-south-1"),
                new PlatformProperties.Notifications("sandbox")
        );
    }

    @Test
    void verifiesValidHmacSha256WebhookSignature() {
        var adapter = new SandboxRazorpayRouteAdapter(testProps());
        String payload = "{\"event\":\"payment.captured\",\"order_id\":\"order_sbx_123\"}";
        String sig = adapter.computeHmacSha256(payload, "test_webhook_secret_key");

        assertTrue(adapter.verifyWebhookSignature(payload, sig));
    }

    @Test
    void rejectsTamperedPayloadOrInvalidSignature() {
        var adapter = new SandboxRazorpayRouteAdapter(testProps());
        String payload = "{\"event\":\"payment.captured\",\"amount\":100}";
        String sig = adapter.computeHmacSha256(payload, "test_webhook_secret_key");

        assertFalse(adapter.verifyWebhookSignature(payload + " ", sig));
        assertFalse(adapter.verifyWebhookSignature(payload, "deadbeef"));
        assertFalse(adapter.verifyWebhookSignature(payload, ""));
    }
}
