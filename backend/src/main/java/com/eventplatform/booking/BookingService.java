package com.eventplatform.booking;

import com.eventplatform.availability.AvailabilityService;
import com.eventplatform.shared.*;
import com.eventplatform.vendor.VendorService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class BookingService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final AvailabilityService availabilityService;
    private final PlatformConfigService configService;
    private final VendorService vendorService;
    private final AuditService auditService;

    public BookingService(JdbcClient jdbc,
                          AvailabilityService availabilityService,
                          PlatformConfigService configService,
                          VendorService vendorService,
                          AuditService auditService) {
        this.jdbc = jdbc;
        this.availabilityService = availabilityService;
        this.configService = configService;
        this.vendorService = vendorService;
        this.auditService = auditService;
    }

    public record BookingDto(
            UUID id,
            String bookingReference,
            UUID eventId,
            UUID customerUserId,
            UUID vendorId,
            String vendorName,
            UUID resourceId,
            String resourceName,
            UUID packageId,
            String source,
            String status,
            Instant startAt,
            Instant endAt,
            String slotLabel,
            int requestedQuantity,
            Integer guestCount,
            String offlineCustomerName,
            String offlineCustomerPhone,
            long vendorAmountPaise,
            long convenienceFeePaise,
            long convenienceFeeGstPaise,
            long platformFeeExGstPaise,
            long vendorCommissionPaise,
            long totalCustomerPaise,
            long paidPaise,
            String currency,
            Instant holdExpiresAt,
            String specialRequests,
            Instant createdAt
    ) {}

    public record CreateHoldCommand(
            UUID eventId, UUID resourceId, UUID packageId,
            Instant startAt, Instant endAt, String slotLabel,
            int requestedQuantity, Integer guestCount, String specialRequests
    ) {}

    public record CreateOfflineBookingCommand(
            UUID resourceId, Instant startAt, Instant endAt, String slotLabel,
            int requestedQuantity, Integer guestCount,
            String customerName, String customerPhone,
            long vendorAmountPaise, long advancePaidPaise, String notes
    ) {}

    public record QuotationRequestDto(
            UUID id, UUID customerUserId, UUID eventId, UUID vendorId, String vendorName,
            UUID categoryId, String categoryName, String title, String city, LocalDate eventDate,
            int guestCount, Long budgetPaise, String requirements, boolean reverseBrief,
            String status, Instant createdAt, List<QuotationResponseDto> responses
    ) {}

    public record QuotationResponseDto(
            UUID id, UUID requestId, UUID vendorId, String vendorName,
            long quotedAmountPaise, String scopeSummary, LocalDate validUntil, String status, Instant createdAt
    ) {}

    /**
     * Step 1 of online checkout: creates a temporary reservation hold atomically,
     * locking the resource and preventing double-booking across online & offline bookings.
     */
    @Transactional
    public BookingDto createOnlineHold(AuthUser actor, CreateHoldCommand cmd) {
        AvailabilityService.ResourceDto resource = availabilityService.getResource(cmd.resourceId());
        long vendorAmount = computeVendorAmount(resource, cmd.packageId(), cmd.startAt(), cmd.endAt(), cmd.requestedQuantity());
        MoneyUtils.FeeBreakdown fees = configService.calculateBookingFees(vendorAmount);

        int holdMinutes = configService.getInt("booking_hold_minutes", 15);
        Instant holdExpiresAt = Instant.now().plus(holdMinutes, ChronoUnit.MINUTES);
        UUID bookingId = UUID.randomUUID();
        String ref = generateRef("BK");

        jdbc.sql("""
                INSERT INTO bookings (
                    id, booking_reference, event_id, customer_user_id, vendor_id, resource_id, package_id,
                    source, status, start_at, end_at, slot_label, requested_quantity, guest_count,
                    vendor_amount_paise, convenience_fee_paise, convenience_fee_gst_paise,
                    platform_fee_ex_gst_paise, vendor_commission_paise, total_customer_paise,
                    hold_expires_at, special_requests
                ) VALUES (
                    :id, :ref, :eventId, :custId, :vid, :rid, :pkgId,
                    'ONLINE', 'TEMPORARILY_HELD', :startAt, :endAt, :slot, :qty, :guests,
                    :vendorAmt, :convFee, :gst, :exGst, :comm, :totalCust,
                    :holdExp, :req
                )
                """)
                .param("id", bookingId).param("ref", ref).param("eventId", cmd.eventId())
                .param("custId", actor.userId()).param("vid", resource.vendorId())
                .param("rid", resource.id()).param("pkgId", cmd.packageId())
                .param("startAt", cmd.startAt().atOffset(ZoneOffset.UTC))
                .param("endAt", cmd.endAt().atOffset(ZoneOffset.UTC))
                .param("slot", cmd.slotLabel()).param("qty", cmd.requestedQuantity())
                .param("guests", cmd.guestCount())
                .param("vendorAmt", fees.vendorAmountPaise())
                .param("convFee", fees.convenienceFeePaise())
                .param("gst", fees.gstPaise())
                .param("exGst", fees.platformFeeExGstPaise())
                .param("comm", fees.vendorCommissionPaise())
                .param("totalCust", fees.totalCustomerPaise())
                .param("holdExp", holdExpiresAt.atOffset(ZoneOffset.UTC))
                .param("req", cmd.specialRequests())
                .update();

        // Throws 409 CONFLICT if resource is already held, confirmed, or blocked (and rolls back booking insert!)
        availabilityService.allocateAtomically(
                resource.id(), resource.vendorId(), bookingId,
                "ONLINE_HOLD", "HELD", cmd.requestedQuantity(),
                cmd.startAt(), cmd.endAt(), holdExpiresAt,
                "Temporary online checkout hold " + ref, actor.userId());

        auditService.record(actor, "BOOKING_HELD", "BOOKING", bookingId.toString(),
                "Created temporary reservation hold " + ref, "{}");
        return getById(bookingId);
    }

    /**
     * Unified online/offline ledger: vendor offline booking blocks the exact same resource_allocations row
     * so online customers immediately see accurate real-time availability.
     */
    @Transactional
    public BookingDto createOfflineBooking(AuthUser actor, UUID vendorId, CreateOfflineBookingCommand cmd) {
        UUID ownedVendorId = vendorService.requireOwnedVendorId(actor, vendorId);
        AvailabilityService.ResourceDto resource = availabilityService.getResource(cmd.resourceId());
        if (!resource.vendorId().equals(ownedVendorId)) {
            throw AppException.forbidden("This resource does not belong to your business.");
        }

        UUID bookingId = UUID.randomUUID();
        String ref = generateRef("OFF");
        jdbc.sql("""
                INSERT INTO bookings (
                    id, booking_reference, vendor_id, resource_id, source, status,
                    start_at, end_at, slot_label, requested_quantity, guest_count,
                    offline_customer_name, offline_customer_phone,
                    vendor_amount_paise, convenience_fee_paise, total_customer_paise, paid_paise,
                    special_requests, confirmed_at
                ) VALUES (
                    :id, :ref, :vid, :rid, 'OFFLINE', 'CONFIRMED',
                    :startAt, :endAt, :slot, :qty, :guests,
                    :custName, :custPhone,
                    :amt, 0, :amt, :paid, :notes, NOW()
                )
                """)
                .param("id", bookingId).param("ref", ref).param("vid", ownedVendorId).param("rid", resource.id())
                .param("startAt", cmd.startAt().atOffset(ZoneOffset.UTC))
                .param("endAt", cmd.endAt().atOffset(ZoneOffset.UTC))
                .param("slot", cmd.slotLabel()).param("qty", cmd.requestedQuantity())
                .param("guests", cmd.guestCount()).param("custName", cmd.customerName())
                .param("custPhone", cmd.customerPhone()).param("amt", cmd.vendorAmountPaise())
                .param("paid", cmd.advancePaidPaise()).param("notes", cmd.notes())
                .update();

        availabilityService.allocateAtomically(
                resource.id(), ownedVendorId, bookingId,
                "OFFLINE_BOOKING", "CONFIRMED", cmd.requestedQuantity(),
                cmd.startAt(), cmd.endAt(), null,
                "Offline booking " + ref + " — " + cmd.customerName(), actor.userId());

        auditService.record(actor, "OFFLINE_BOOKING_CREATED", "BOOKING", bookingId.toString(),
                "Vendor recorded offline booking " + ref, "{}");
        return getById(bookingId);
    }

    @Transactional
    public BookingDto cancelBooking(AuthUser actor, UUID bookingId, String reason) {
        BookingDto b = getById(bookingId);
        boolean isCustomerOwner = b.customerUserId() != null && b.customerUserId().equals(actor.userId());
        boolean isVendorOwner = false;
        try {
            vendorService.requireOwnedVendorId(actor, b.vendorId());
            isVendorOwner = true;
        } catch (AppException ignored) {}

        if (!isCustomerOwner && !isVendorOwner && !actor.isAdmin()) {
            throw AppException.forbidden("You cannot cancel this booking.");
        }
        if (List.of("CANCELLED", "EXPIRED", "COMPLETED").contains(b.status())) {
            throw AppException.conflict("INVALID_STATE", "Booking in status " + b.status() + " cannot be cancelled.");
        }

        jdbc.sql("""
                UPDATE bookings
                SET status = 'CANCELLED', cancellation_reason = :reason, cancelled_at = NOW(), updated_at = NOW()
                WHERE id = :id
                """)
                .param("id", bookingId).param("reason", reason).update();
        availabilityService.releaseBookingAllocation(bookingId, "RELEASED");

        auditService.record(actor, "BOOKING_CANCELLED", "BOOKING", bookingId.toString(),
                "Cancelled booking " + b.bookingReference(), "{}");
        return getById(bookingId);
    }

    @Transactional
    public void markConfirmedAfterVerifiedPayment(UUID bookingId, long newlyPaidTotalCustomerPaise) {
        BookingDto b = getById(bookingId);
        if ("EXPIRED".equals(b.status()) || "CANCELLED".equals(b.status())) {
            // CRITICAL INVARIANT: never silently resurrect an expired/cancelled booking
            throw AppException.conflict("BOOKING_EXPIRED",
                    "Booking " + b.bookingReference() + " is " + b.status() + "; payment flagged for recovery/refund.");
        }
        jdbc.sql("""
                UPDATE bookings
                SET status = 'CONFIRMED',
                    paid_paise = paid_paise + :paid,
                    confirmed_at = COALESCE(confirmed_at, NOW()),
                    hold_expires_at = NULL,
                    updated_at = NOW()
                WHERE id = :id
                """)
                .param("id", bookingId).param("paid", newlyPaidTotalCustomerPaise).update();
        availabilityService.confirmBookingAllocation(bookingId);
    }

    public BookingDto getById(UUID bookingId) {
        return jdbc.sql(baseSelect() + " WHERE b.id = :id")
                .param("id", bookingId)
                .query(this::mapBooking)
                .optional()
                .orElseThrow(() -> AppException.notFound("Booking"));
    }

    public BookingDto getByIdForActor(AuthUser actor, UUID bookingId) {
        BookingDto b = getById(bookingId);
        if (actor.isAdmin()) {
            return b;
        }
        boolean isCustomerOwner = b.customerUserId() != null && b.customerUserId().equals(actor.userId());
        if (isCustomerOwner) {
            return b;
        }
        boolean isVendorOwner = false;
        try {
            vendorService.requireOwnedVendorId(actor, b.vendorId());
            isVendorOwner = true;
        } catch (AppException ignored) {}
        if (!isVendorOwner) {
            throw AppException.forbidden("You do not have permission to view this booking.");
        }
        return b;
    }

    public List<BookingDto> listForCustomer(UUID customerId) {
        return jdbc.sql(baseSelect() + " WHERE b.customer_user_id = :cid ORDER BY b.created_at DESC")
                .param("cid", customerId)
                .query(this::mapBooking)
                .list();
    }

    public List<BookingDto> listForVendor(AuthUser actor, UUID vendorId) {
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        return jdbc.sql(baseSelect() + " WHERE b.vendor_id = :vid ORDER BY b.start_at DESC")
                .param("vid", owned)
                .query(this::mapBooking)
                .list();
    }

    public List<BookingDto> listAllForAdmin() {
        return jdbc.sql(baseSelect() + " ORDER BY b.created_at DESC LIMIT 200")
                .query(this::mapBooking)
                .list();
    }

    // Quotations & Reverse Marketplace Briefs
    @Transactional
    public QuotationRequestDto createQuotationRequest(AuthUser actor, UUID eventId, UUID vendorId, UUID categoryId,
                                                      String title, String city, LocalDate eventDate,
                                                      int guestCount, Long budgetPaise, String requirements, boolean reverseBrief) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO quotation_requests (
                    id, customer_user_id, event_id, vendor_id, category_id, title, city,
                    event_date, guest_count, budget_paise, requirements, is_reverse_brief
                ) VALUES (
                    :id, :cust, :eid, :vid, :cid, :title, :city, :dt, :guests, :budget, :req, :rev
                )
                """)
                .param("id", id).param("cust", actor.userId()).param("eid", eventId).param("vid", vendorId)
                .param("cid", categoryId).param("title", title).param("city", city).param("dt", eventDate)
                .param("guests", guestCount).param("budget", budgetPaise).param("req", requirements)
                .param("rev", reverseBrief).update();
        return listCustomerQuotations(actor.userId()).stream().filter(q -> q.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public QuotationResponseDto respondToQuotation(AuthUser actor, UUID vendorId, UUID requestId,
                                                     long quotedAmountPaise, String scopeSummary, LocalDate validUntil) {
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO quotation_responses (id, request_id, vendor_id, quoted_amount_paise, scope_summary, valid_until)
                VALUES (:id, :reqId, :vid, :amt, :scope, :valid)
                """)
                .param("id", id).param("reqId", requestId).param("vid", owned)
                .param("amt", quotedAmountPaise).param("scope", scopeSummary).param("valid", validUntil)
                .update();
        jdbc.sql("UPDATE quotation_requests SET status = 'QUOTED', updated_at = NOW() WHERE id = :id")
                .param("id", requestId).update();
        String vname = jdbc.sql("SELECT business_name FROM vendors WHERE id = :vid").param("vid", owned).query(String.class).single();
        return new QuotationResponseDto(id, requestId, owned, vname, quotedAmountPaise, scopeSummary, validUntil, "SENT", Instant.now());
    }

    public List<QuotationRequestDto> listCustomerQuotations(UUID customerId) {
        return fetchQuotations("WHERE qr.customer_user_id = :id", customerId);
    }

    public List<QuotationRequestDto> listVendorQuotations(AuthUser actor, UUID vendorId) {
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        return fetchQuotations("""
                WHERE qr.vendor_id = :id
                   OR (qr.is_reverse_brief = TRUE AND qr.status IN ('OPEN','QUOTED')
                       AND qr.category_id = (SELECT primary_category_id FROM vendors WHERE id = :id))
                """, owned);
    }

    private List<QuotationRequestDto> fetchQuotations(String where, UUID paramId) {
        List<QuotationRequestDto> list = jdbc.sql("""
                SELECT qr.id, qr.customer_user_id, qr.event_id, qr.vendor_id, v.business_name AS vendor_name,
                       qr.category_id, c.name AS category_name, qr.title, qr.city, qr.event_date,
                       qr.guest_count, qr.budget_paise, qr.requirements, qr.is_reverse_brief, qr.status, qr.created_at
                FROM quotation_requests qr
                JOIN categories c ON c.id = qr.category_id
                LEFT JOIN vendors v ON v.id = qr.vendor_id
                """ + where + " ORDER BY qr.created_at DESC")
                .param("id", paramId)
                .query((rs, rn) -> new QuotationRequestDto(
                        rs.getObject("id", UUID.class), rs.getObject("customer_user_id", UUID.class),
                        rs.getObject("event_id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getString("vendor_name"), rs.getObject("category_id", UUID.class),
                        rs.getString("category_name"), rs.getString("title"), rs.getString("city"),
                        rs.getObject("event_date", LocalDate.class), rs.getInt("guest_count"),
                        (Long) rs.getObject("budget_paise"), rs.getString("requirements"),
                        rs.getBoolean("is_reverse_brief"), rs.getString("status"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(), List.of()))
                .list();

        return list.stream().map(q -> {
            List<QuotationResponseDto> resps = jdbc.sql("""
                    SELECT r.id, r.request_id, r.vendor_id, v.business_name AS vendor_name,
                           r.quoted_amount_paise, r.scope_summary, r.valid_until, r.status, r.created_at
                    FROM quotation_responses r JOIN vendors v ON v.id = r.vendor_id
                    WHERE r.request_id = :rid ORDER BY r.created_at DESC
                    """)
                    .param("rid", q.id())
                    .query((rs, rn) -> new QuotationResponseDto(
                            rs.getObject("id", UUID.class), rs.getObject("request_id", UUID.class),
                            rs.getObject("vendor_id", UUID.class), rs.getString("vendor_name"),
                            rs.getLong("quoted_amount_paise"), rs.getString("scope_summary"),
                            rs.getObject("valid_until", LocalDate.class), rs.getString("status"),
                            rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                    .list();
            return new QuotationRequestDto(
                    q.id(), q.customerUserId(), q.eventId(), q.vendorId(), q.vendorName(),
                    q.categoryId(), q.categoryName(), q.title(), q.city(), q.eventDate(),
                    q.guestCount(), q.budgetPaise(), q.requirements(), q.reverseBrief(), q.status(),
                    q.createdAt(), resps);
        }).toList();
    }

    private long computeVendorAmount(AvailabilityService.ResourceDto resource, UUID packageId,
                                     Instant startAt, Instant endAt, int qty) {
        if (packageId != null) {
            Long pkgPrice = jdbc.sql("SELECT price_paise FROM service_packages WHERE id = :id AND vendor_id = :vid")
                    .param("id", packageId).param("vid", resource.vendorId())
                    .query(Long.class).optional().orElse(null);
            if (pkgPrice != null && pkgPrice > 0) {
                return pkgPrice;
            }
        }
        long hours = Math.max(1, ChronoUnit.HOURS.between(startAt, endAt));
        long days = Math.max(1, (long) Math.ceil(hours / 24.0));
        return switch (resource.pricingModel()) {
            case "PER_DAY", "PER_NIGHT", "PER_UNIT_DAY" -> Math.multiplyExact(Math.multiplyExact(resource.unitPricePaise(), days), qty);
            case "PER_PLATE" -> Math.multiplyExact(resource.unitPricePaise(), qty);
            default -> Math.multiplyExact(resource.unitPricePaise(), Math.max(1, qty));
        };
    }

    private String baseSelect() {
        return """
                SELECT b.id, b.booking_reference, b.event_id, b.customer_user_id, b.vendor_id,
                       v.business_name AS vendor_name, b.resource_id, ar.name AS resource_name,
                       b.package_id, b.source, b.status, b.start_at, b.end_at, b.slot_label,
                       b.requested_quantity, b.guest_count, b.offline_customer_name, b.offline_customer_phone,
                       b.vendor_amount_paise, b.convenience_fee_paise, b.convenience_fee_gst_paise,
                       b.platform_fee_ex_gst_paise, b.vendor_commission_paise, b.total_customer_paise,
                       b.paid_paise, b.currency, b.hold_expires_at, b.special_requests, b.created_at
                FROM bookings b
                JOIN vendors v ON v.id = b.vendor_id
                JOIN availability_resources ar ON ar.id = b.resource_id
                """;
    }

    private BookingDto mapBooking(java.sql.ResultSet rs, int rn) throws java.sql.SQLException {
        OffsetDateTime holdExp = rs.getObject("hold_expires_at", OffsetDateTime.class);
        return new BookingDto(
                rs.getObject("id", UUID.class), rs.getString("booking_reference"),
                rs.getObject("event_id", UUID.class), rs.getObject("customer_user_id", UUID.class),
                rs.getObject("vendor_id", UUID.class), rs.getString("vendor_name"),
                rs.getObject("resource_id", UUID.class), rs.getString("resource_name"),
                rs.getObject("package_id", UUID.class), rs.getString("source"), rs.getString("status"),
                rs.getObject("start_at", OffsetDateTime.class).toInstant(),
                rs.getObject("end_at", OffsetDateTime.class).toInstant(),
                rs.getString("slot_label"), rs.getInt("requested_quantity"),
                (Integer) rs.getObject("guest_count"),
                rs.getString("offline_customer_name"), rs.getString("offline_customer_phone"),
                rs.getLong("vendor_amount_paise"), rs.getLong("convenience_fee_paise"),
                rs.getLong("convenience_fee_gst_paise"), rs.getLong("platform_fee_ex_gst_paise"),
                rs.getLong("vendor_commission_paise"), rs.getLong("total_customer_paise"),
                rs.getLong("paid_paise"), rs.getString("currency"),
                holdExp != null ? holdExp.toInstant() : null,
                rs.getString("special_requests"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private String generateRef(String prefix) {
        return prefix + "-" + (100000 + RANDOM.nextInt(900000)) + "-" + Long.toString(System.currentTimeMillis() % 10000, 36).toUpperCase();
    }
}
