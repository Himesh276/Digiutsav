# Entity Relationship Diagram

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    USERS ||--o{ REFRESH_SESSIONS : owns
    USERS ||--o{ VENDORS : manages
    USERS ||--o{ EVENTS : creates
    USERS ||--o{ BOOKINGS : places

    CATEGORIES ||--o{ CATEGORY_ATTRIBUTES : defines
    CATEGORIES ||--o{ VENDORS : classifies
    CATEGORIES ||--o{ SERVICE_PACKAGES : categorizes

    VENDORS ||--o{ VENDOR_BRANCHES : operates
    VENDORS ||--o{ VENDOR_STAFF : employs
    VENDORS ||--o{ SERVICE_PACKAGES : offers
    VENDORS ||--o{ AVAILABILITY_RESOURCES : owns
    VENDORS ||--o{ VENDOR_SUBSCRIPTIONS : subscribes
    VENDORS ||--o{ AD_CAMPAIGNS : runs
    VENDORS ||--o{ VENDOR_SETTLEMENTS : receives

    AVAILABILITY_RESOURCES ||--o{ RESOURCE_ALLOCATIONS : tracks
    BOOKINGS ||--o{ RESOURCE_ALLOCATIONS : reserves

    EVENTS ||--o{ EVENT_CEREMONIES : contains
    EVENTS ||--o{ EVENT_TASKS : tracks
    EVENTS ||--o{ EVENT_EXPENSES : logs
    EVENTS ||--o{ EVENT_GUESTS : invites
    EVENTS ||--o{ EVENT_COLLABORATORS : shares
    EVENTS ||--o{ BOOKINGS : groups

    BOOKINGS ||--o{ BOOKING_PAYMENTS : collects
    BOOKINGS ||--o{ REFUNDS : refunds
    BOOKINGS ||--o{ REVIEWS : receives
    BOOKINGS ||--o{ DISPUTES : escalates

    QUOTATION_REQUESTS ||--o{ QUOTATION_RESPONSES : receives

    BOOKING_PAYMENTS ||--o{ PAYMENT_WEBHOOK_INBOX : triggers
    JOURNAL_ENTRIES ||--|{ JOURNAL_LINES : balances
    SUBSCRIPTION_PLANS ||--o{ VENDOR_SUBSCRIPTIONS : defines
```
