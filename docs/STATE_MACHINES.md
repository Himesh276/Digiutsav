# State Machines — Bookings, Payments & Settlements

## Booking Lifecycle (Independent of Payment)
```mermaid
stateDiagram-v2
    [*] --> REQUESTED
    REQUESTED --> QUOTATION_ISSUED
    REQUESTED --> TEMPORARILY_HELD
    REQUESTED --> AWAITING_CONFIRMATION
    QUOTATION_ISSUED --> TEMPORARILY_HELD
    QUOTATION_ISSUED --> CANCELLED
    AWAITING_CONFIRMATION --> CONFIRMED
    AWAITING_CONFIRMATION --> CANCELLED
    TEMPORARILY_HELD --> CONFIRMED: Valid payment verified
    TEMPORARILY_HELD --> EXPIRED: Hold TTL elapsed
    TEMPORARILY_HELD --> CANCELLED: Customer cancels
    CONFIRMED --> IN_PROGRESS
    CONFIRMED --> CANCELLED: Cancellation + capacity restore
    IN_PROGRESS --> COMPLETED
    COMPLETED --> [*]
    CANCELLED --> [*]
    EXPIRED --> [*]
    FAILED --> [*]
```

- **Critical invariant**: A payment webhook can **never** silently transition an `EXPIRED` or `CANCELLED` booking into `CONFIRMED`. If payment arrives after hold expiry, the booking enters manual/automated recovery review (refund or re-allocate if still free).
- **Offline bookings** entered by vendors create `CONFIRMED` bookings with `source = 'OFFLINE'` and insert directly into `resource_allocations`.

## Payment Lifecycle
`CREATED` → `AUTHORIZED` → `CAPTURED` → (`PARTIALLY_REFUNDED` | `REFUNDED`)
Failure branches: `CREATED` → `FAILED` | `EXPIRED`

## Settlement Lifecycle
`PENDING` → `SCHEDULED` → `PROCESSING` → `SETTLED`
Failure recovery: `PROCESSING` → `FAILED` → `SCHEDULED` (retry with exponential backoff)

## Vendor Verification Lifecycle
`PENDING_REVIEW` → `APPROVED` | `CHANGES_REQUESTED` | `REJECTED` | `SUSPENDED`
