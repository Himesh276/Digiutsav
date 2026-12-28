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

export interface Enquiry {
  id: string;
  enquiryReference: string;
  eventId?: string | null;
  customerUserId: string;
  customerName: string;
  vendorId: string;
  vendorName: string;
  resourceId?: string | null;
  resourceName?: string | null;
  eventStartAt: string;
  eventEndAt: string;
  slotLabel?: string | null;
  roomQuantity: number;
  guestCount: number;
  notes?: string | null;
  status: string;
  declineReason?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface EnquiryMessage {
  id: string;
  enquiryId: string;
  senderId: string;
  senderName: string;
  visibility: "PUBLIC_REPLY" | "INTERNAL_NOTE";
  body: string;
  createdAt: string;
}

export interface QuoteLineItem {
  id: string;
  itemType: "HALL_RENT" | "ROOM_NIGHT" | "EXTRA" | "EXCLUSION" | "UNKNOWN_CHARGE";
  resourceId?: string | null;
  label: string;
  quantity: number;
  nights: number;
  computedUnits: number;
  unitPricePaise?: number | null;
  lineTotalPaise: number;
  priceBasis: string;
}

export interface Quote {
  id: string;
  quoteReference: string;
  enquiryId: string;
  vendorId: string;
  vendorName: string;
  versionNumber: number;
  status: string;
  eventStartAt: string;
  eventEndAt: string;
  validUntil: string;
  subtotalPaise: number;
  hasUnknownCharges: boolean;
  exclusionsSummary?: string | null;
  cancellationTerms?: string | null;
  changeSummary?: string | null;
  currency: string;
  acceptedAt?: string | null;
  createdAt: string;
  lineItems: QuoteLineItem[];
}

export interface StayAvailability {
  resourceId: string;
  resourceName: string;
  checkIn: string;
  checkOut: string;
  nights: number;
  requestedRooms: number;
  minAvailableAcrossStay: number;
  limitingNight: string;
  available: boolean;
  staleCalendar: boolean;
  lastVerifiedAt: string;
  revision: number;
  nightlyBreakdown: Array<{
    night: string;
    totalStock: number;
    committed: number;
    freeUnits: number;
  }>;
}

export interface ResourceLayout {
  id: string;
  resourceId: string;
  name: string;
  style: string;
  seatedCapacity: number;
  standingCapacity: number;
  accessible: boolean;
}

export interface HistoryEvent {
  id: string;
  bookingId: string;
  actorRole?: string | null;
  eventType: string;
  fromStatus?: string | null;
  toStatus?: string | null;
  reason?: string | null;
  visibility: string;
  createdAt: string;
}

export interface InAppNotification {
  id: string;
  category: string;
  title: string;
  body: string;
  link_url?: string | null;
  is_read: boolean;
  created_at: string;
}

export interface SupportTicket {
  id: string;
  ticket_reference: string;
  booking_id?: string | null;
  reporter?: string;
  category: string;
  priority: string;
  subject: string;
  status: string;
  resolution_text?: string | null;
  created_at: string;
}

export interface StaffInvitation {
  id: string;
  contact_email: string;
  role_title: string;
  status: string;
  expires_at: string;
  created_at: string;
}

export interface CityRow {
  slug: string;
  name: string;
  state: string;
}

export interface PublicSlotProjection {
  startAt: string;
  endAt: string;
  status: string;
  quantity: number;
  holdExpiresAt?: string | null;
}

export interface PublicResourceProjection {
  resourceId: string;
  resourceName: string;
  resourceType: string;
  exclusive: boolean;
  totalCapacity: number;
  lifecycleStatus: string;
  staleCalendar: boolean;
  lastVerifiedAt: string;
  revision: number;
  occupiedSlots: PublicSlotProjection[];
}
