# Security Architecture

1. **Authentication**
   - Single architecture: OAuth 2.0 Resource Server JWT access tokens (`30 min` default TTL) + database-persisted opaque refresh sessions (`14 days`, rotated on every refresh, SHA-256 hashed at rest).
   - Switchable `AUTH_MODE=oidc` uses external identity provider JWKS URI (`OIDC_JWK_SET_URI`) without rewriting controllers.
   - Internal credentials hashed with **Argon2id** (`Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`, memory=16MB, iterations=2, parallelism=1 via BouncyCastle).
   - Brute-force lockout tracking (`failed_login_attempts`, `locked_until` on `users`).
   - MFA columns (`mfa_enabled`, `mfa_secret_encrypted`) prepared for privileged admin enforcement.

2. **Authorisation & Tenant Isolation**
   - Role-based access control: `ROLE_CUSTOMER`, `ROLE_VENDOR`, `ROLE_PLANNER`, `ROLE_ADMIN`, `ROLE_FINANCE_ADMIN`.
   - Service-layer resource ownership checks verify `vendor.ownerUserId == currentUserId` (or active `vendor_staff` membership) on every vendor-scoped read/write.
   - Customer events/bookings/payments verify `customerUserId == currentUserId` or collaborator permission.

3. **OWASP Protections**
   - Parameterized queries everywhere via Spring Data JPA and Spring JDBC (`NamedParameterJdbcTemplate`).
   - Strict Bean Validation (`@Valid`) on all request DTOs; immutable Java `record` DTOs prevent mass assignment.
   - Stateless Bearer authentication disables CSRF surface for API; explicit CORS allowlist (`CORS_ALLOWED_ORIGINS`).
   - Security headers: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy`, CSP.
   - No stack traces, SQL, or internal error messages leaked in HTTP error responses (`GlobalExceptionHandler`).
   - HMAC-SHA256 webhook signature verification using constant-time comparison (`MessageDigest.isEqual`).
   - Sensitive fields excluded from logs (`passwordHash`, tokens, bank account refs).

4. **Known Production Requirements**
   - Move `JWT_SECRET` / RS256 signing key to AWS Secrets Manager or external OIDC provider (Keycloak / Cognito / Auth0).
   - Enable Redis-backed distributed rate limiting at API Gateway / Cloudflare WAF.
   - Enable TOTP MFA enforcement for all `ROLE_ADMIN` / `ROLE_FINANCE_ADMIN` accounts before launch.
   - Complete OWASP dependency-check & SAST scans in CI pipeline.
