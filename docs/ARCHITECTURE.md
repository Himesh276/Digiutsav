# System Architecture — UtsavSetu (Configurable Brand)

## Architectural Style
Domain-oriented **Modular Monolith** built on **Java (21 bytecode target / 25 LTS container runtime)**, **Spring Boot 4.0**, **Spring Modulith 2.0**, and **PostgreSQL** as the single authoritative source of truth.

## Frontend / Backend Separation
- **Backend (`/backend`)**: Sole authoritative backend for business logic, security, availability locking, payments, ledger accounting, and persistence.
- **Frontend (`/frontend`)**: Next.js (App Router, TypeScript strict, Tailwind CSS) UI across Customer, Vendor, Admin, and Planner portals. No duplicated business logic or direct database access.

## Spring Modulith Modules
| Module | Package | Responsibilities |
|---|---|---|
| `shared` | `com.eventplatform.shared` | API envelopes, error handling, monetary utilities (integer paise), audit primitives, security context |
| `iam` | `com.eventplatform.iam` | Users, roles, Argon2id credentials, JWT issuance (HS256 local / OIDC JWKS pluggable), refresh sessions, MFA readiness |
| `vendor` | `com.eventplatform.vendor` | Vendor profiles, branches, verification workflow, KYC status, staff, expenses, reliability metrics |
| `catalog` | `com.eventplatform.catalog` | Dynamic categories, JSON-schema attribute definitions, service packages, media metadata |
| `discovery` | `com.eventplatform.discovery` | Full-text + trigram + Haversine/PostGIS-ready search, filters, sponsored slot mixing, recommendations |
| `availability` | `com.eventplatform.availability` | Resources, capacities, setup/teardown buffers, maintenance blocks, `btree_gist` exclusion constraints, atomic allocation |
| `booking` | `com.eventplatform.booking` | Quotations, temporary holds, hold expiry job, online & offline bookings, booking state machine |
| `event` | `com.eventplatform.event` | Multi-day events, ceremonies, budgets, expenses, tasks, guests, RSVP, shared collaborators, reverse briefs |
| `payment` | `com.eventplatform.payment` | Convenience fee & tax engine, payment intents, sandbox Razorpay Route adapter, webhook inbox, idempotency |
| `ledger` | `com.eventplatform.ledger` | Append-only double-entry journal, vendor payables, split settlements, refunds, reconciliation |
| `monetisation` | `com.eventplatform.monetisation` | SaaS subscriptions, feature entitlements, coupons, sponsored ad campaigns, impression/click/lead analytics |
| `review` | `com.eventplatform.review` | Verified booking reviews, reliability recalculation, complaints & disputes |
| `notification` | `com.eventplatform.notification` | Pluggable email/SMS/WhatsApp adapter (sandbox mode by default) |
| `admin` | `com.eventplatform.admin` | Dynamic platform configuration (fees, taxes, feature flags), audit log explorer, analytics |

## Key Design Invariants
1. **Booking correctness over speed**: PostgreSQL transactions, `SELECT ... FOR UPDATE`, and `EXCLUDE USING gist` prevent double-booking across concurrent requests and across online + offline bookings.
2. **Financial integrity**: All amounts stored in integer paise (`BIGINT`). Zero floating-point math. Double-entry append-only ledger (`SUM(debit_paise) == SUM(credit_paise)`). Corrections only via reversal/adjustment entries.
3. **Strict tenant isolation**: Every vendor mutation checks `vendor_id` ownership against the authenticated user's vendor membership.
4. **Progressive native-first infrastructure**: Development, testing, and deployment run natively with PostgreSQL, Maven Wrapper (`mvnw` / `mvnw.cmd`), and `npm`. Environment-based configuration, externalised secrets, and stateless service design keep future containerization (Docker), Redis caching, and cloud hosting optional without architectural rewrites.
