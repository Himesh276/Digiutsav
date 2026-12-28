package com.eventplatform.shared;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "platform")
public record PlatformProperties(
        Brand brand,
        Auth auth,
        Cors cors,
        Payments payments,
        Booking booking,
        Storage storage,
        Notifications notifications
) {
    public record Brand(
            String name,
            String tagline,
            String supportEmail,
            String currency,
            String defaultLocale,
            String supportedLocales,
            String defaultTimezone
    ) {}

    public record Auth(
            String mode,
            String issuer,
            String jwtSecret,
            int accessTokenTtlMinutes,
            int refreshTokenTtlDays,
            String oidcJwkSetUri,
            boolean cookieSecure
    ) {}

    public record Cors(List<String> allowedOrigins) {}

    public record Payments(
            String provider,
            String webhookSecret,
            boolean sandboxMode
    ) {}

    public record Booking(
            int holdDurationMinutes,
            long holdExpirySweepMs,
            int availabilityStaleHours
    ) {}

    public record Storage(String mode, String s3Bucket, String s3Region) {}

    public record Notifications(String mode) {}
}
