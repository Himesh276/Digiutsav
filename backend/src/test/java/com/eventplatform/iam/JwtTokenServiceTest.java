package com.eventplatform.iam;

import com.eventplatform.shared.PlatformProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenServiceTest {

    @Test
    void issuesSignedJwtAndHashesRefreshTokensDeterministically() {
        var props = new PlatformProperties(
                new PlatformProperties.Brand("UtsavSetu", "Tagline", "support@example.com", "INR", "en-IN", "en-IN,te-IN", "Asia/Kolkata"),
                new PlatformProperties.Auth("local", "https://auth.example", "s".repeat(64), 30, 14, "", false),
                new PlatformProperties.Cors(List.of("http://localhost:3000")),
                new PlatformProperties.Payments("sandbox_razorpay_route", "secret", true),
                new PlatformProperties.Booking(15, 30000, 72),
                new PlatformProperties.Storage("local", "", "ap-south-1"),
                new PlatformProperties.Notifications("sandbox")
        );
        var service = new JwtTokenService(props);
        var issued = service.issueAccessToken(UUID.randomUUID(), "user@example.com", "Test User", List.of("ROLE_CUSTOMER"));

        assertNotNull(issued.token());
        assertEquals(3, issued.token().split("\\.").length);

        String r1 = service.generateOpaqueRefreshToken();
        String r2 = service.generateOpaqueRefreshToken();
        assertNotEquals(r1, r2);
        assertEquals(service.hashToken(r1), service.hashToken(r1));
        assertEquals(64, service.hashToken(r1).length());
    }

    @Test
    void argon2idHashesAndVerifiesPasswordsSecurely() {
        var encoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
        String hash = encoder.encode("StrongP@ssword!23");
        assertTrue(hash.startsWith("$argon2id$"));
        assertTrue(encoder.matches("StrongP@ssword!23", hash));
        assertFalse(encoder.matches("WrongPassword", hash));
    }
}
