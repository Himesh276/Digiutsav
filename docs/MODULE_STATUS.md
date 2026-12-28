# Module-Wise Implementation Status

| Module | Status | Verification | Notes |
|---|---|---|---|
| `shared` (MoneyUtils, Audit, Config, Exceptions) | Implemented | Unit tested (`MoneyUtilsTest`) | Integer paise, zero float math, dynamic fee/GST config |
| `iam` (Argon2id, JWT/OIDC resource server, RBAC, Sessions) | Implemented | Unit tested (`JwtTokenServiceTest`) | Lockout, refresh rotation, switchable `AUTH_MODE=oidc` |
| `catalog` (22 dynamic categories + Telugu labels + attributes) | Implemented | Flyway V2/V6 + API | Admin can create categories & attributes dynamically |
| `vendor` (Onboarding, KYC workflow, branches, staff, expenses, shortlist) | Implemented | Compiled & API ready | Strict owner/tenant isolation on all mutations |
| `discovery` (FTS + date availability + sponsored slot mixing) | Implemented | Compiled & API ready | Ads only appear if vendor matches search + availability |
| `availability` (Resources, buffers, `FOR UPDATE` + `btree_gist` excl., hold expiry) | Implemented | Flyway V3/V7 + Live PG18 verified (409 on overlap) | Online & offline bookings share the exact same table |
| `booking` (Holds, offline sync, cancel + restore, quotations, reverse briefs) | Implemented | Compiled & API ready | State machine rejects confirming expired/cancelled bookings |
| `payment` (Sandbox Razorpay Route adapter, webhook HMAC, idempotency, refunds) | Implemented | Unit tested (`SandboxWebhookSignatureTest`) | Live payouts disabled; sandbox clearly labelled |
| `ledger` (Append-only double-entry journal, DB immutability triggers, settlements) | Implemented | Compiled + Trial balance UI | Corrections via reversal/adjustment only |
| `monetisation` (SaaS plans ₹0/499/999/2499, coupons, Ads ₹99/499/1499) | Implemented | Compiled & API ready | Basic calendar remains free on all plans |
| `event` (Multi-day events, ceremonies, tasks, expenses, guests, RSVP, planner view) | Implemented | Compiled & API ready | Public token RSVP endpoint included |
| `review` (Verified booking reviews, disputes, admin resolution) | Implemented | Compiled & API ready | Zero fabricated ratings or reviews |
| `admin` (Overview KPIs, verification, config, flags, audit logs) | Implemented | Compiled & API ready | Privileged actions write immutable audit records |
| `notification` (Schema + sandbox logging) | Schema / Stub | Pending external provider keys | Email/SMS/WhatsApp providers require credentials |
| B2B vendor marketplace & AI event assistant | Planned (Phase 6) | Feature-flagged off | Disabled via `feature_flags` until Phase 6 |
