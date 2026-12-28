export const BRAND = {
  name: process.env.NEXT_PUBLIC_BRAND_NAME || "DIGIUTSAV",
  tagline: "One trusted platform for every celebration",
  currency: "INR",
  locale: "en-IN",
  supportEmail: "support@digiutsav.example",
  apiBaseUrl: process.env.NEXT_PUBLIC_API_URL || "/api/v1",
  // Payment collection & checkout remain disabled in the Vendor-Confirmed Reservations release (6A.01–02, 6A.04–12, 6B deferred).
  showPricing: false,
  paymentsEnabled: false,
  previewMode: true,
} as const;
