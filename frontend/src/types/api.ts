export interface ApiEnvelope<T> {
  success: boolean;
  data: T;
  message?: string | null;
  timestamp: string;
}

export interface UserProfile {
  id: string;
  email: string;
  phone?: string | null;
  fullName: string;
  preferredLocale: string;
  status: string;
  mfaEnabled: boolean;
  roles: string[];
  vendorId?: string | null;
}

export interface AuthTokens {
  accessToken: string;
  expiresAt: string;
  refreshToken: string;
  user: UserProfile;
}

export interface Category {
  id: string;
  slug: string;
  name: string;
  nameTe?: string | null;
  description?: string | null;
  iconName?: string | null;
  defaultResourceType: string;
  pricingModel: string;
  supportsMultiDay: boolean;
  supportsPartialQty: boolean;
  defaultBufferMins: number;
  vendorCount: number;
  active: boolean;
}

export interface VendorSummary {
  id: string;
  slug: string;
  businessName: string;
  tagline?: string | null;
  categorySlug: string;
  categoryName: string;
  city: string;
  state: string;
  startingPricePaise: number;
  maxGuestCapacity: number;
  coverImageUrl?: string | null;
  verificationStatus: string;
  kycStatus: string;
  ratingAvg: number;
  reviewCount: number;
  reliabilityScore: number;
  completedBookingsCount: number;
  isDemo: boolean;
  amenitiesJson?: string | null;
  isSponsored: boolean;
  activeCampaignId?: string | null;
}

export interface ServicePackage {
  id: string;
  vendorId: string;
  categoryId: string;
  name: string;
  description?: string | null;
  pricingModel: string;
  pricePaise: number;
  minGuests?: number | null;
  maxGuests?: number | null;
  durationHours?: number | null;
  inclusionsJson?: string | null;
  popular: boolean;
}

export interface VendorDetail extends VendorSummary {
  ownerUserId: string;
  description?: string | null;
  primaryCategoryId: string;
  addressLine?: string | null;
  contactEmail?: string | null;
  contactPhone?: string | null;
  gstin?: string | null;
  virtualTourUrl?: string | null;
  responseTimeMins?: number | null;
  cancellationRatePct: number;
  branches: Array<{
    id: string;
    name: string;
    city: string;
    state: string;
    addressLine: string;
    phone?: string | null;
    primary: boolean;
  }>;
  packages: ServicePackage[];
  media: Array<{ id: string; mediaType: string; title?: string; url: string }>;
}

export interface AvailabilityResource {
  id: string;
  vendorId: string;
  categoryId: string;
  name: string;
  resourceType: string;
  description?: string | null;
  totalCapacity: number;
  exclusive: boolean;
  seatingCapacity?: number | null;
  diningCapacity?: number | null;
  unitPricePaise: number;
  pricingModel: string;
  setupBufferMinutes: number;
  teardownBufferMinutes: number;
  lastConfirmedAt: string;
}

export interface AvailabilityCheck {
  resourceId: string;
  resourceName: string;
  exclusive: boolean;
  totalCapacity: number;
  allocatedQuantity: number;
  remainingCapacity: number;
  available: boolean;
  staleAvailabilityWarning: boolean;
  lastConfirmedAt: string;
}

export interface FeeBreakdown {
  vendorAmountPaise: number;
  convenienceFeePaise: number;
  platformFeeExGstPaise: number;
  gstPaise: number;
  vendorCommissionPaise: number;
  totalCustomerPaise: number;
  vendorNetPayablePaise: number;
  convenienceFeeBps: number;
  gstBps: number;
  vendorCommissionBps: number;
  inclusiveTax: boolean;
}

export interface Booking {
  id: string;
  bookingReference: string;
  eventId?: string | null;
  customerUserId?: string | null;
  vendorId: string;
  vendorName: string;
  resourceId: string;
  resourceName: string;
  source: string;
  status: string;
  startAt: string;
  endAt: string;
  slotLabel?: string | null;
  requestedQuantity: number;
  guestCount?: number | null;
  offlineCustomerName?: string | null;
  offlineCustomerPhone?: string | null;
  vendorAmountPaise: number;
  convenienceFeePaise: number;
  convenienceFeeGstPaise: number;
  platformFeeExGstPaise: number;
  totalCustomerPaise: number;
  paidPaise: number;
  currency: string;
  holdExpiresAt?: string | null;
  specialRequests?: string | null;
  createdAt: string;
}

export interface PaymentRecord {
  id: string;
  paymentReference: string;
  bookingId: string;
  vendorId: string;
  paymentType: string;
  provider: string;
  providerOrderId?: string | null;
  providerPaymentId?: string | null;
  sandboxMode: boolean;
  vendorAmountPaise: number;
  convenienceFeePaise: number;
  platformFeeExGstPaise: number;
  gstPaise: number;
  totalChargedPaise: number;
  refundedPaise: number;
  status: string;
  capturedAt?: string | null;
  createdAt: string;
}

export interface SettlementRecord {
  id: string;
  settlementReference: string;
  vendorId: string;
  vendorName: string;
  bookingId?: string | null;
  provider: string;
  providerTransferId?: string | null;
  sandboxMode: boolean;
  amountPaise: number;
  status: string;
  scheduledFor?: string | null;
  settledAt?: string | null;
  createdAt: string;
}
