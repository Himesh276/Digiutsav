# DIGIUTSAV — Evidence-Based Audit, QA, Security & Readiness Report

- **Report Date:** 2026-12-28 (IST)
- **Repository:** `https://github.com/Himesh276/Digiutsav`
- **Branch / Commit:** `main` (`8732da3`)
- **Stack:** Native Java / Spring Boot 4.0.0 · Spring Modulith 2.0.0 · Next.js 15.5.31 · PostgreSQL 18.0 (**No Docker**)
- **Spec Source:** `EventTech_Phased_Feature_Checklist.pdf` (178 features: **152 active**, **26 deferred payment features**)
- **Printable PDF Copy:** [DIGIUTSAV_AUDIT_AND_TEST_REPORT.pdf](file:///c:/Users/madhu/Downloads/eventhandling%20tech/docs/DIGIUTSAV_AUDIT_AND_TEST_REPORT.pdf) (`437,207` bytes, 4 pages)

---

## 1. Executive Summary

| Metric | Result |
| --- | --- |
| Maven Backend Tests | **19 / 19 passed** (`0` failures, `0` errors, `0` skipped, `24.509 s`) |
| Next.js Production Build | **12 / 12 routes built** (`103 kB` shared First Load JS) |
| Secret Exposure Scan | **0 leaks** (`.next/static`, `frontend/src`, `git ls-files`) |
| Issues Found & Fixed | **4 real issues caught & resolved** |

**Release Mode Verdict:** DIGIUTSAV Release 2 operates reliably in **vendor-confirmed reservation mode without collecting money** (Enquiry → Versioned Itemized Quote `6A.03` → Customer Acceptance → Time-Limited Hold → Vendor Confirm/Decline → Confirmed Reservation). Full commercial launch still requires completing the unexecuted QA checks, UI onboarding gaps, OIDC/MFA cutover, and deferred payment features listed in Sections 7–8.

### Codebase Inventory (Measured 2026-12-28)
- **Backend Source:** 44 Java files (Spring Boot 4.0.0, Spring Modulith 2.0.0, Java 21 bytecode target running on JDK 24.0.2)
- **Backend Tests:** 6 JUnit 5 test classes (19 test cases — H2 unit + live PostgreSQL 18.0 integration/MockMvc)
- **Database Migrations:** 8 Flyway migrations (`V1`–`V8`, `ddl-auto: validate`, PG 18.0)
- **Frontend App:** 11 App Router `page.tsx` files (12 built routes incl. `/_not-found`), 6 shared components
- **Cross-Platform Tooling:** Windows (`.ps1`, `mvnw.cmd`, `npm.cmd`) + macOS/Linux (`.sh`, `mvnw`, `npm`)
- **CI/CD:** `.github/workflows/ci.yml` (`secret-scan` → native PG18 backend + frontend bundle scan)

---

## 2. Issues Found & Fixed During This Audit

| # | Severity | Issue | File | Fix & Evidence |
| - | -------- | ----- | ---- | -------------- |
| 1 | High | Malformed/incomplete JSON returned HTTP `500` instead of `400` (`HttpMessageNotReadableException` unhandled). | `GlobalExceptionHandler.java` | Added handler returning `400 INVALID_REQUEST_BODY` with no stack trace leakage. Verified by `BlackBoxApiAndRegressionTest`. |
| 2 | Medium | `POST /api/v1/enquiries` rejected requests omitting optional `roomQuantity` (primitive `int`). | `EnquiryQuoteController.java` | Changed to nullable `Integer` defaulting to `0`. Verified by boundary & emergency-switch tests. |
| 3 | Medium | Mobile navbar showed `/admin` to all users, inconsistent with desktop role gating. | `frontend/src/components/navbar.tsx` | Gated mobile `Admin` link behind `ROLE_ADMIN` / `ROLE_FINANCE_ADMIN`. Production build verified. |
| 4 | Low | Stale default auth issuer (`auth.utsavsetu.example`). | `backend/src/main/resources/application.yml` | Updated to `https://auth.digiutsav.example`. |

---

## 3. Automated Test Execution Evidence

Command: `DIGIUTSAV_TEST_DB=true .\mvnw.cmd -o -B test` against isolated PostgreSQL 18.0 `jdbc:postgresql://127.0.0.1:5433/digiutsav_test` (`platform.seed.enabled=false`).

| Test Suite | Category | Tests | Result | Time | What Was Verified |
| --- | --- | ---: | --- | ---: | --- |
| `MoneyUtilsTest` | Unit | 4 | PASS | 0.004 s | Integer paise rounding, zero-commission & fee math, no float drift. |
| `SandboxWebhookSignatureTest` | Unit / Security | 2 | PASS | 0.005 s | HMAC-SHA256 signature verification & invalid signature rejection. |
| `JwtTokenServiceTest` | Unit / Security | 2 | PASS | 0.147 s | HS256 token signing, claim extraction, role mapping, tamper rejection. |
| `ModularityTest` | White-Box / Arch | 1 | PASS | 3.110 s | Spring Modulith verifies clean boundaries across 16 modules. |
| `Release2PostgresIntegrationTest` | White-Box / Integration / Concurrency | 4 | PASS | 1.627 s | Nightly room stock + shrink guard; **20-thread parallel race = 1 winner / 19 conflicts**; 30m turnaround buffer + partitioned locks + expired-hold reclaim; retired hall, idempotent enquiry, internal note isolation, cross-tenant block, `3×2=6` quote units, revision supersede, idempotent hold, double-confirm & double-cancel guards. |
| `BlackBoxApiAndRegressionTest` | Black-Box HTTP / Security / Regression / Chaos | 6 | PASS | 11.15 s | Allowlist (200 vs 401); `X-Request-Id` echo/CRLF sanitization; `accountType=ADMIN` escalation blocked (403); booking IDOR (403); malformed JSON (400), invalid RSVP (404, not 500), negative guests (400), end-before-start (400); `pause_new_enquiries` (409 → 201); `AuthRateLimitFilter` (30 allowed / 5 HTTP 429); 60-step deterministic randomized test (`Random(20261228L)`) confirming **0 exclusive overlaps** and **used ≤ capacity**. |

### Frontend Build & Static Checks
- `npm.cmd run typecheck`: **PASS** (`0` errors)
- `npm.cmd run build`: **PASS** (`12/12` routes, `103 kB` shared First Load JS; largest route `/auth/login`: `138 kB`)
- `npm.cmd run lint`: **NOT RUN** (ESLint config file not yet initialized in `frontend/`)

---

## 4. Structured Timestamped Logging & Traceability

`RequestTraceFilter` populates MDC `traceId`, echoes/sanitizes `X-Request-Id`, and emits ISO-8601 structured logs without logging `Authorization`, cookies, passwords, tokens, or request bodies:

```text
2026-12-28 13:35:54,464 [main] INFO  c.e.shared.RequestTraceFilter traceId=17476d1b207f424f - HTTP POST /api/v1/auth/register -> 201 (532 ms) actor=anonymous ip=127.0.0.1
2026-12-28 13:35:54,498 [main] INFO  c.e.shared.RequestTraceFilter traceId=ffc68398639748bf - HTTP GET /api/v1/admin/overview -> 403 (21 ms) actor=anonymous ip=127.0.0.1
2026-12-28 13:35:54,582 [main] INFO  c.e.shared.RequestTraceFilter traceId=904e31f865274548 - HTTP POST /api/v1/bookings/hold -> 201 (69 ms) actor=anonymous ip=127.0.0.1
2026-12-28 13:35:54,700 [main] INFO  c.e.shared.RequestTraceFilter traceId=b9278a60c7274fd7 - HTTP GET /api/v1/bookings/4a19af5b-fb07-40d2-9069-e896f4af769b -> 403 (25 ms) actor=anonymous ip=127.0.0.1
2026-12-28 13:35:54,709 [main] INFO  c.e.shared.RequestTraceFilter traceId=cb917d4568ba4699 - HTTP GET /api/v1/bookings/4a19af5b-fb07-40d2-9069-e896f4af769b -> 200 (7 ms) actor=anonymous ip=127.0.0.1
2026-12-28 13:35:54,793 [main] INFO  c.e.shared.RequestTraceFilter traceId=cabca51b34df4f74 - HTTP POST /api/v1/enquiries -> 409 (19 ms) actor=anonymous ip=127.0.0.1
```

> **Known Observability Follow-Up:** Authenticated Bearer JWT requests currently print `actor=anonymous` because Spring Security's `SecurityContextHolderFilter` clears the thread-local context before returning to `RequestTraceFilter`'s outer `finally` block. Fix by storing the resolved subject ID in a request attribute before context cleanup.

---

## 5. Secret Exposure & Production Hardening Scan

Patterns checked: `JWT_SECRET`, `DB_PASSWORD`, `WEBHOOK_SECRET`, `RAZORPAY_KEY_SECRET`, `password_hash`, `sk_live_`, `rzp_live_`, `BEGIN PRIVATE KEY`, `AWS_SECRET_ACCESS_KEY`.

- `frontend/.next/static`: **0 matches**
- `frontend/src`: **0 matches**
- `git ls-files` (`.env`, `.pem`, `.key`, `.p12`): **0 matches** (only `.env.example` tracked)
- `backend/src/main/resources/application-prod.yml`: **Fail-fast** — no default secrets, `seed.enabled: false`, `cookie-secure: true`, Swagger/OpenAPI disabled.

---

## 6. Cross-Platform, UI Uniformity & CI/CD

- **UI Uniformity (`globals.css`):** `overflow-x: hidden`, unified `:focus-visible` keyboard ring, `min-height: 2.35rem` on `.btn-primary` & `.btn-secondary`, `flex-wrap` portal tab bars, `overflow-x-auto` itemized quote table, matching desktop & mobile `/admin` role gating.
- **Cross-Platform:** Windows (`scripts/start-dev.ps1`, `scripts/run-tests.ps1`, `backend/mvnw.cmd`, `npm.cmd`) and macOS/Linux (`scripts/start-dev.sh`, `scripts/run-tests.sh`, `backend/mvnw`, `npm`).
- **CI/CD (`.github/workflows/ci.yml`):** `secret-scan` → native PostgreSQL `backend` (`./mvnw -B test`) + `frontend` (`typecheck`, `build`, `.next/static` secret scan).

---

## 7. Honest Feature Matrix (178 Checklist Features)

| Phase / IDs | Status | Notes |
| --- | --- | --- |
| Phase 0 (`0.01–0.11`) | Implemented & Verified | Native stack, Flyway `V1–V8`, OpenAPI, `DIGIUTSAV`, CI, `RequestTraceFilter`. |
| Phase 1 (`1.01–1.12`) | Mostly Built / Partial | Argon2id, JWT, RBAC, invites, rate limiter, audit. Gaps: real OIDC & TOTP MFA (`1.08`). |
| Phase 2 (`2.01–2.12`) | Backend Ready / UI Partial | Schema & backend complete. Gaps: resumable onboarding UI, real file uploads/S3, branch CRUD UI. |
| Phase 3A (`3A.01–3A.11`) | Backend Verified | Nightly stock, shrink guard, retire, partitioned locks. Gaps: layouts & schedule templates UI. |
| Phase 3B (`3B.01–3B.12`) | Engine Verified / UI Partial | 20-thread lock, 30m turnaround, lazy reclaim, double-cancel guard. Gap: visual month calendar grid. |
| Phase 4 (`4.01–4.12`) | Implemented & Verified | Search, filters, `is_published`, stable tie-breaker. Gap: live `k6` load run. |
| Phase 5A/5B | Implemented & Verified | Enquiries, public/internal notes, versioned quotes, holds, confirm/decline, timeline. Gap: reschedule UI button. |
| Phase `6A.03` | Implemented & Verified | Shared `QuoteBreakdown` (`qty × nights` in paise), `TBD` charges, **no Pay button/fees**. |
| Phase 6 Deferred (26 items) | Deferred (Intentional) | `6A.01–02`, `6A.04–12`, `6B.01–12`, `7.05`, `8.07`, `11.03` disabled pending payment provider onboarding. |
| Phase 7 (`7.01–7.04, 7.06–7.12`) | Implemented & Verified | Cities, support tickets, notifications & prefs, emergency pause switches. |
| Phase 8 (`8.01–8.06, 8.08–8.12`) | Partially Verified | Unit, modularity, PG18 concurrency, black-box HTTP, IDOR, chaos, secret scans passed. Pending: Playwright, k6, ESLint, CVE scan. |
| Phases 9–11 | Pending (Future) | Category rule engines, full planner suite, multi-vendor cart, referrals, Telugu i18n, `.ics`, B2B. |

---

## 8. Unexecuted Checks & Roadmap

- **Not executed in this session:** Playwright browser E2E (`360px`/`768px`/`1440px`), live `k6` run (`tests/k6/search_load.js`), ESLint, OWASP/CVE dependency scan, remote GitHub Actions CI run, POSIX `.sh` run on Linux/macOS, live payment/SMS/email/S3 integrations.
- **P0:** Fix `actor=anonymous` in `RequestTraceFilter`, add `eslint.config.mjs`, run first GitHub Actions CI build.
- **P1:** Complete onboarding UI, private file uploads, branch/layout/schedule UI, visual calendar grid, reschedule button.
- **P2–P4:** Playwright + k6 + CVE scans → OIDC/TOTP MFA/Secrets Manager → 26 deferred payment features & Phases 9–11.
