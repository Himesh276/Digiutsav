# DIGIUTSAV — Release 2 Feature Checklist Progress

Source: **Core Marketplace — Part 1 / Release 2 (Phases 0–11, 178 features: 152 active, 26 deferred)**

## Current Release Scope (Vendor-Confirmed Reservations — Zero Payment Collection)
- **Deferred (26 items — intentionally disabled)**: `6A.01–02`, `6A.04–12`, `6B.01–12`, `7.05`, `8.07`, `11.03`.
- **In Scope & Active**: `0.01–5B.12`, **`6A.03` (itemized quotation total, NO Pay button)**, `7.01–7.04`, `7.06–7.12`, `8.01–8.06`, `8.08–8.12`.

## Verified Core Milestones
- [x] `0.01–0.02` Native monorepo (Spring Boot 4 + Next.js 15 + PostgreSQL 18 + Maven Wrapper + npm, no Docker)
- [x] `0.03–0.05` Responsive layout, explicit Home nav, reusable UI components, error/empty/loading states
- [x] `0.06–0.08` Flyway V1–V8 migrations, `ddl-auto: validate`, OpenAPI v1, isolated `digiutsav_test` DB
- [x] `0.09–0.11` Spring Security allowlist, native CI workflow, `docs/DECISION_LOG.md`, brand renamed to **DIGIUTSAV**
- [x] `1.07` Single-use expiring staff invitations & revocation (`vendor_staff_invitations`)
- [x] `1.09–1.12` Strict tenant isolation, booking/enquiry/quote ownership, auth rate limiter, audit trail
- [x] `2.01–2.12` Schema & backend support for onboarding revisions, private docs, publish toggle, quote-only packages (`price_paise` nullable)
- [x] `3A.02–3A.11` Layouts, nightly room stock (checkout excluded, limiting night), stock shrink guard, resource retirement, partitioned parent/child locking
- [x] `3B.05–3B.12` Atomic reschedule, idempotent double-cancel, privacy-safe public calendar projection, turnaround buffers, 20-thread race protection, lazy hold expiry, `last_verified_at` & `revision`
- [x] `4.01–4.12` Date/location/guest discovery, `is_published` visibility predicate, stable ID tie-breaker ranking
- [x] `5A.01–5A.12` Idempotent enquiries, `PUBLIC_REPLY` vs `INTERNAL_NOTE` thread, immutable versioned itemized quotes, expiry enforcement
- [x] `5B.01–5B.12` Idempotent quote accept → temporary hold → vendor `Confirm`/`Decline` (concurrency safe), idempotent cancel, atomic reschedule, append-only `booking_history`
- [x] `6A.03` Server-computed itemized quote total (`quantity × nights` in integer paise) with **no Pay button**
- [x] `7.01–7.04`, `7.06–7.12` City controls, support tickets with visibility separation, idempotent in-app notifications & preferences, emergency switches (`pause_new_holds`, `pause_new_enquiries`, `pause_outgoing_notifications`)
- [x] `8.05–8.06` Automated PG18 data isolation & 20-thread concurrency integration tests (`Release2PostgresIntegrationTest`)
