package com.eventplatform.iam;

import com.eventplatform.shared.PlatformProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class JwtTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final PlatformProperties properties;

    public JwtTokenService(PlatformProperties properties) {
        this.properties = properties;
    }

    public record IssuedAccessToken(String token, Instant expiresAt) {}

    public IssuedAccessToken issueAccessToken(UUID userId, String email, String fullName, List<String> roles) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(properties.auth().accessTokenTtlMinutes(), ChronoUnit.MINUTES);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(properties.auth().issuer())
                .subject(userId.toString())
                .claim("email", email)
                .claim("name", fullName)
                .claim("roles", roles)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiresAt))
                .jwtID(UUID.randomUUID().toString())
                .build();

        try {
            SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            byte[] secretBytes = properties.auth().jwtSecret().getBytes(StandardCharsets.UTF_8);
            signedJWT.sign(new MACSigner(secretBytes));
            return new IssuedAccessToken(signedJWT.serialize(), expiresAt);
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign access token", e);
        }
    }

    public String generateOpaqueRefreshToken() {
        byte[] bytes = new byte[48];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashToken(String rawToken) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
