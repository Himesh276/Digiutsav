export const BRAND = {
  name: process.env.NEXT_PUBLIC_BRAND_NAME || "UtsavSetu",
  tagline: "One trusted platform for every celebration",
  currency: "INR",
  locale: "en-IN",
  supportEmail: "support@utsavsetu.example",
  apiBaseUrl: process.env.NEXT_PUBLIC_API_URL || "/api/v1",
  // Keep false until a live payment gateway (Razorpay Route / Cashfree Easy Split) is integrated.
  showPricing: false,
  paymentsEnabled: false,
  previewMode: true,
} as const;
