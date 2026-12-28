# DIGIUTSAV — Decision Log (Feature 0.11)

**Date**: 28 December 2026  
**Release**: Part 1 / Release 2 — Vendor-Confirmed Reservations

## Active Architectural & Product Decisions

| ID | Decision | Rationale | Status |
|---|---|---|---|
| D-01 | **Brand Name**: `DIGIUTSAV` (configurable via `BRAND_NAME` / `NEXT_PUBLIC_BRAND_NAME`) | Official platform identity; easily overridable via env & `platform_config`. | Active |
| D-02 | **Confirmation Model**: Vendor-confirmed reservations **without collecting money** | Enquiry → Versioned Itemized Quote → Customer Acceptance → Time-Limited Hold → Vendor `Confirm`/`Decline` → Confirmed Reservation. Zero payment keys, checkout UI, or fake callbacks. | Active |
| D-03 | **Single Authoritative Backend**: Java / Spring Boot 4.0 + Spring Modulith 2.0 + PostgreSQL | Next.js renders UI and proxies `/api/v1/*` on one origin (`localhost:3000`); Spring Boot owns permissions, quotes, inventory, and reservations. | Active |
| D-04 | **Native Runtime (No Docker)** | PostgreSQL 18 + Maven Wrapper (`mvnw` / `mvnw.cmd`) + `npm`. Stateless & env-configured so containerization remains optional later. | Active |
| D-05 | **Pilot Inventory Units** | Exclusive physical halls/lawns (with structured seated/standing layouts + optional partition parent links) and nightly room-type pools (deducted once per booked night, checkout date excluded). | Active |
| D-06 | **Concurrency & Deadlock Strategy** | Lock all requested `availability_resources` rows in **sorted UUID order** (`FOR UPDATE`), lazily clear expired holds under lock, recount capacity (including buffers), and enforce PostgreSQL `btree_gist` exclusion constraint backstop on exclusive allocations. | Active |
| D-07 | **Hold Expiry** | Configurable server-side TTL (`booking_hold_minutes`, default 15 mins; pilot configurable). Browser timer is display-only and cannot extend or release stock. | Active |
| D-08 | **Deferred Scope (26 features)** | `6A.01–02`, `6A.04–12`, `6B.01–12`, `7.05`, `8.07`, `11.03` remain explicitly deferred and guarded off until payment aggregator onboarding & legal sign-off. `6A.03` (itemized quotation total, NO Pay button) IS in scope. | Active |
| D-09 | **Environment Separation (`0.08`)** | Dev DB (`utsavsetu` on `:5433`) is never written by integration tests. Automated PG18 verification runs against an isolated test DB (`digiutsav_test`). | Active |
| D-10 | **No Fabricated Data** | Demo listings remain explicitly tagged `[DEMO]`. Ratings, reviews, completed booking counts, and availability statuses come strictly from verified database rows. | Active |
