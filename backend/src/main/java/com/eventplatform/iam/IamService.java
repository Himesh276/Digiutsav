package com.eventplatform.iam;

import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuditService;
import com.eventplatform.shared.AuthUser;
import com.eventplatform.shared.PlatformProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class IamService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCKOUT_MINUTES = 15;

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AuditService auditService;
    private final PlatformProperties properties;

    public IamService(JdbcClient jdbc,
                      PasswordEncoder passwordEncoder,
                      JwtTokenService jwtTokenService,
                      AuditService auditService,
                      PlatformProperties properties) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.auditService = auditService;
        this.properties = properties;
    }

    public record UserProfileDto(
            UUID id,
            String email,
            String phone,
            String fullName,
            String preferredLocale,
            String status,
            boolean mfaEnabled,
            List<String> roles,
            UUID vendorId
    ) {}

    public record AuthTokensDto(
            String accessToken,
            Instant expiresAt,
            String refreshToken,
            UserProfileDto user
    ) {}

    public record RegisterCommand(
            String email,
            String phone,
            String fullName,
            String password,
            String accountType,
            String preferredLocale
    ) {}

    public record LoginCommand(String email, String password) {}

    @Transactional
    public AuthTokensDto register(RegisterCommand cmd, String userAgent, String ipAddress) {
        String normalizedEmail = cmd.email().trim().toLowerCase();
        String role = switch (cmd.accountType() == null ? "CUSTOMER" : cmd.accountType().toUpperCase()) {
            case "VENDOR" -> "ROLE_VENDOR";
            case "PLANNER" -> "ROLE_PLANNER";
            default -> "ROLE_CUSTOMER";
        };
        String locale = (cmd.preferredLocale() != null && !cmd.preferredLocale().isBlank())
                ? cmd.preferredLocale() : "en-IN";

        Integer exists = jdbc.sql("SELECT COUNT(1) FROM users WHERE LOWER(email) = :email")
                .param("email", normalizedEmail)
                .query(Integer.class)
                .single();
        if (exists != null && exists > 0) {
            throw AppException.conflict("EMAIL_EXISTS", "An account with this email already exists.");
        }

        UUID userId = UUID.randomUUID();
        String passwordHash = passwordEncoder.encode(cmd.password());

        jdbc.sql("""
                INSERT INTO users (id, email, phone, full_name, password_hash, preferred_locale, status, email_verified)
                VALUES (:id, :email, :phone, :fullName, :passwordHash, :locale, 'ACTIVE', FALSE)
                """)
                .param("id", userId)
                .param("email", normalizedEmail)
                .param("phone", cmd.phone())
                .param("fullName", cmd.fullName().trim())
                .param("passwordHash", passwordHash)
                .param("locale", locale)
                .update();

        jdbc.sql("INSERT INTO user_roles (user_id, role) VALUES (:userId, :role)")
                .param("userId", userId)
                .param("role", role)
                .update();

        AuthUser actor = new AuthUser(userId, normalizedEmail, cmd.fullName().trim(), Set.of(role));
        auditService.record(actor, "USER_REGISTERED", "USER", userId.toString(),
                "Registered new account as " + role, "{}");

        return createSessionAndTokens(userId, normalizedEmail, cmd.fullName().trim(), List.of(role), userAgent, ipAddress);
    }

    @Transactional
    public AuthTokensDto login(LoginCommand cmd, String userAgent, String ipAddress) {
        String normalizedEmail = cmd.email().trim().toLowerCase();
        var userOpt = jdbc.sql("""
                SELECT id, email, phone, full_name, password_hash, preferred_locale, status,
                       mfa_enabled, failed_login_attempts, locked_until
                FROM users
                WHERE LOWER(email) = :email
                """)
                .param("email", normalizedEmail)
                .query((rs, rowNum) -> new UserRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("full_name"),
                        rs.getString("password_hash"),
                        rs.getString("preferred_locale"),
                        rs.getString("status"),
                        rs.getBoolean("mfa_enabled"),
                        rs.getInt("failed_login_attempts"),
                        rs.getObject("locked_until", OffsetDateTime.class)
                ))
                .optional();

        if (userOpt.isEmpty()) {
            throw AppException.unauthorized("Invalid email or password.");
        }
        UserRow user = userOpt.get();

        if (user.lockedUntil() != null && user.lockedUntil().toInstant().isAfter(Instant.now())) {
            throw AppException.forbidden("Account is temporarily locked due to repeated failed attempts. Try again later.");
        }
        if ("SUSPENDED".equals(user.status()) || "DELETED".equals(user.status())) {
            throw AppException.forbidden("Account is not active.");
        }
        if (user.passwordHash() == null || !passwordEncoder.matches(cmd.password(), user.passwordHash())) {
            int attempts = user.failedAttempts() + 1;
            OffsetDateTime lockUntil = attempts >= MAX_FAILED_ATTEMPTS
                    ? OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(LOCKOUT_MINUTES)
                    : null;
            jdbc.sql("""
                    UPDATE users
                    SET failed_login_attempts = :attempts, locked_until = :lockUntil, updated_at = NOW()
                    WHERE id = :id
                    """)
                    .param("attempts", attempts)
                    .param("lockUntil", lockUntil)
                    .param("id", user.id())
                    .update();
            throw AppException.unauthorized("Invalid email or password.");
        }

        jdbc.sql("""
                UPDATE users
                SET failed_login_attempts = 0, locked_until = NULL, last_login_at = NOW(), updated_at = NOW()
                WHERE id = :id
                """)
                .param("id", user.id())
                .update();

        List<String> roles = findRoles(user.id());
        AuthUser actor = new AuthUser(user.id(), user.email(), user.fullName(), Set.copyOf(roles));
        auditService.record(actor, "USER_LOGIN", "USER", user.id().toString(), "User logged in", "{}");

        return createSessionAndTokens(user.id(), user.email(), user.fullName(), roles, userAgent, ipAddress);
    }

    @Transactional
    public AuthTokensDto refresh(String rawRefreshToken, String userAgent, String ipAddress) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw AppException.unauthorized("Refresh token is required.");
        }
        String tokenHash = jwtTokenService.hashToken(rawRefreshToken);
        var sessionOpt = jdbc.sql("""
                SELECT id, user_id, expires_at, revoked_at
                FROM refresh_sessions
                WHERE token_hash = :hash
                """)
                .param("hash", tokenHash)
                .query((rs, rowNum) -> new SessionRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("revoked_at", OffsetDateTime.class)
                ))
                .optional();

        if (sessionOpt.isEmpty()) {
            throw AppException.unauthorized("Invalid refresh session.");
        }
        SessionRow session = sessionOpt.get();
        if (session.revokedAt() != null || session.expiresAt().isBefore(Instant.now())) {
            throw AppException.unauthorized("Session has expired or been revoked.");
        }

        UserProfileDto profile = getProfile(session.userId());
        AuthTokensDto tokens = createSessionAndTokens(
                profile.id(), profile.email(), profile.fullName(), profile.roles(), userAgent, ipAddress);

        jdbc.sql("UPDATE refresh_sessions SET revoked_at = NOW() WHERE id = :id")
                .param("id", session.id())
                .update();
        return tokens;
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = jwtTokenService.hashToken(rawRefreshToken);
        jdbc.sql("UPDATE refresh_sessions SET revoked_at = NOW() WHERE token_hash = :hash AND revoked_at IS NULL")
                .param("hash", hash)
                .update();
    }

    public UserProfileDto getProfile(UUID userId) {
        var profile = jdbc.sql("""
                SELECT id, email, phone, full_name, preferred_locale, status, mfa_enabled
                FROM users WHERE id = :id
                """)
                .param("id", userId)
                .query((rs, rowNum) -> new UserProfileDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("full_name"),
                        rs.getString("preferred_locale"),
                        rs.getString("status"),
                        rs.getBoolean("mfa_enabled"),
                        List.of(),
                        null
                ))
                .optional()
                .orElseThrow(() -> AppException.notFound("User"));

        List<String> roles = findRoles(userId);
        UUID vendorId = jdbc.sql("SELECT id FROM vendors WHERE owner_user_id = :uid ORDER BY created_at LIMIT 1")
                .param("uid", userId)
                .query(UUID.class)
                .optional()
                .orElse(null);

        return new UserProfileDto(
                profile.id(), profile.email(), profile.phone(), profile.fullName(),
                profile.preferredLocale(), profile.status(), profile.mfaEnabled(), roles, vendorId);
    }

    @Transactional
    public UserProfileDto updateProfile(UUID userId, String fullName, String phone, String preferredLocale) {
        jdbc.sql("""
                UPDATE users
                SET full_name = COALESCE(:fullName, full_name),
                    phone = COALESCE(:phone, phone),
                    preferred_locale = COALESCE(:locale, preferred_locale),
                    updated_at = NOW()
                WHERE id = :id
                """)
                .param("id", userId)
                .param("fullName", fullName)
                .param("phone", phone)
                .param("locale", preferredLocale)
                .update();
        return getProfile(userId);
    }

    public List<String> findRoles(UUID userId) {
        return jdbc.sql("SELECT role FROM user_roles WHERE user_id = :uid ORDER BY role")
                .param("uid", userId)
                .query(String.class)
                .list();
    }

    private AuthTokensDto createSessionAndTokens(UUID userId, String email, String fullName, List<String> roles,
                                                 String userAgent, String ipAddress) {
        JwtTokenService.IssuedAccessToken access = jwtTokenService.issueAccessToken(userId, email, fullName, roles);
        String rawRefresh = jwtTokenService.generateOpaqueRefreshToken();
        String refreshHash = jwtTokenService.hashToken(rawRefresh);
        OffsetDateTime expiresAt = OffsetDateTime.now(ZoneOffset.UTC)
                .plus(properties.auth().refreshTokenTtlDays(), ChronoUnit.DAYS);

        jdbc.sql("""
                INSERT INTO refresh_sessions (id, user_id, token_hash, user_agent, ip_address, expires_at)
                VALUES (:id, :userId, :hash, :ua, :ip, :expiresAt)
                """)
                .param("id", UUID.randomUUID())
                .param("userId", userId)
                .param("hash", refreshHash)
                .param("ua", userAgent != null ? userAgent.substring(0, Math.min(userAgent.length(), 500)) : null)
                .param("ip", ipAddress)
                .param("expiresAt", expiresAt)
                .update();

        return new AuthTokensDto(access.token(), access.expiresAt(), rawRefresh, getProfile(userId));
    }

    private record UserRow(
            UUID id, String email, String phone, String fullName, String passwordHash,
            String preferredLocale, String status, boolean mfaEnabled,
            int failedAttempts, OffsetDateTime lockedUntil
    ) {}

    private record SessionRow(UUID id, UUID userId, Instant expiresAt, OffsetDateTime revokedAt) {}
}
