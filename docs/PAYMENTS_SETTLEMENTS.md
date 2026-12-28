# Payments, Fees & Double-Entry Ledger

## Default Configurable Pricing Model (from `platform_config`)
| Parameter | Default | Notes |
|---|---|---|
| `convenience_fee_bps` | `500` (5.00%) | Customer-paid, inclusive of GST |
| `convenience_fee_gst_bps` | `1800` (18.00%) | Configurable GST rate backed out of inclusive fee |
| `vendor_commission_bps` | `0` (0.00%) | Free onboarding, zero default commission |
| `payment_gateway_fee_bps` | `200` (2.00%) | Platform expense estimate for reconciliation |

**Example (₹1,00,000 booking = 10,000,000 paise)**
- Vendor booking amount: `₹1,00,000.00` (10,000,000 paise)
- Customer convenience fee (5% inclusive of 18% GST): `₹5,000.00` (500,000 paise)
  - Platform revenue ex-GST: `round(500000 * 10000 / 11800)` = `423,729` paise (`₹4,237.29`)
  - Output GST liability: `500000 - 423729` = `76,271` paise (`₹762.71`)
- Total customer charge: `₹1,05,000.00` (10,500,000 paise)
- Vendor payable (0% commission): `₹1,00,000.00` (10,000,000 paise)

## Balanced Double-Entry Journal (on Payment Capture)
- **DR** `CASH_CLEARING` (Asset): `total_customer_paise` (10,500,000)
- **CR** `VENDOR_PAYABLE` (Liability): `vendor_amount_paise` (10,000,000)
- **CR** `PLATFORM_FEE_REVENUE` (Revenue): `platform_fee_ex_tax_paise` (423,729)
- **CR** `GST_OUTPUT_LIABILITY` (Liability): `gst_paise` (76,271)

Total DR = 10,500,000 == Total CR = 10,500,000.

## On Vendor Settlement Payout
- **DR** `VENDOR_PAYABLE`: `settlement_amount_paise`
- **CR** `CASH_CLEARING`: `settlement_amount_paise`

## On Refund (Customer Refunded Booking + Fee Portion)
Reversal entry is appended; historical rows are never mutated or deleted.

## Provider Abstraction & Sandbox Safety
- Interface: `PaymentGatewayPort`
- Active implementation: `SandboxRazorpayRouteAdapter` (clearly flagged `SANDBOX` in all responses & DB records).
- Live payouts and real payment captures are **disabled by default** (`PAYMENT_SANDBOX_MODE=true`).
