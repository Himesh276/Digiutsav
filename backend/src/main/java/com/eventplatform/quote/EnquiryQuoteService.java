package com.eventplatform.quote;

import com.eventplatform.availability.InventoryService;
import com.eventplatform.shared.*;
import com.eventplatform.vendor.VendorService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Phases 5A, 5B & 6A.03:
 * - Idempotent Enquiries (reserves NO capacity!)
 * - Threaded PUBLIC_REPLY vs INTERNAL_NOTE messages
 * - Immutable versioned itemized quotes (server calculates units = quantity * nights & integer paise total!)
 * - Quote expiry enforced against server clock
 * - Customer quote acceptance creates a time-limited TEMPORARILY_HELD reservation awaiting vendor confirmation
 *   (NO payment collection or Pay buttons in Release 2!)
 */
@Service
public class EnquiryQuoteService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final InventoryService inventoryService;
    private final VendorService vendorService;
    private final PlatformConfigService configService;
    private final AuditService auditService;

    public EnquiryQuoteService(JdbcClient jdbc,
                               InventoryService inventoryService,
                               VendorService vendorService,
                               PlatformConfigService configService,
                               AuditService auditService) {
        this.jdbc = jdbc;
        this.inventoryService = inventoryService;
        this.vendorService = vendorService;
        this.configService = configService;
        this.auditService = auditService;
    }

    public record LineItemInput(
            String itemType, UUID resourceId, String label,
            int quantity, int nights, Long unitPricePaise, String priceBasis
    ) {}

    public record QuoteLineItemDto(
            UUID id, String itemType, UUID resourceId, String label,
            int quantity, int nights, int computedUnits, Long unitPricePaise,
            long lineTotalPaise, String priceBasis
    ) {}

    public record QuoteDto(
            UUID id, String quoteReference, UUID enquiryId, UUID vendorId, String vendorName,
            int versionNumber, String status, Instant eventStartAt, Instant eventEndAt,
            Instant validUntil, long subtotalPaise, boolean hasUnknownCharges,
            String exclusionsSummary, String cancellationTerms, String changeSummary,
            String currency, Instant acceptedAt, Instant createdAt,
            List<QuoteLineItemDto> lineItems
    ) {}

    public record EnquiryMessageDto(
            UUID id, UUID enquiryId, UUID senderId, String senderName,
            String visibility, String body, Instant createdAt
    ) {}

    public record EnquiryDto(
            UUID id, String enquiryReference, UUID eventId, UUID customerUserId, String customerName,
            UUID vendorId, String vendorName, UUID resourceId, String resourceName,
            Instant eventStartAt, Instant eventEndAt, String slotLabel,
            int roomQuantity, int guestCount, String notes, String status,
            String declineReason, Instant createdAt, Instant updatedAt
    ) {}

    @Transactional
    public EnquiryDto createEnquiry(AuthUser actor, String clientRequestId, UUID eventId,
                                    UUID vendorId, UUID resourceId, Instant startAt, Instant endAt,
                                    String slotLabel, int roomQuantity, int guestCount, String notes) {
        if (configService.getBoolean("pause_new_enquiries", false)) {
            throw AppException.conflict("ENQUIRIES_PAUSED", "New enquiries are temporarily paused by operations.");
        }
        if (!endAt.isAfter(startAt)) {
            throw AppException.badRequest("INVALID_RANGE", "Event end time must be after start time.");
        }
        if (guestCount < 1) {
            throw AppException.badRequest("INVALID_GUEST_COUNT", "Guest count must be at least 1.");
        }
        // 5A.03: Idempotency — submitting twice returns the exact same enquiry with NO held slot!
        if (clientRequestId != null && !clientRequestId.isBlank()) {
            var existing = jdbc.sql(enquirySelect() + " WHERE e.client_request_id = :crid")
                    .param("crid", clientRequestId.trim())
                    .query(this::mapEnquiry).optional();
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        // Verify vendor is published & approved (2.09, 2.12)
        var vendor = jdbc.sql("SELECT verification_status, is_published, enquiries_paused FROM vendors WHERE id = :id")
                .param("id", vendorId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Vendor"));
        if (!"APPROVED".equals(vendor.get("verification_status"))
                || Boolean.FALSE.equals(vendor.get("is_published"))
                || Boolean.TRUE.equals(vendor.get("enquiries_paused"))) {
            throw AppException.conflict("VENDOR_UNAVAILABLE", "This listing is not currently accepting new enquiries.");
        }

        UUID id = UUID.randomUUID();
        String ref = "ENQ-" + (100000 + RANDOM.nextInt(900000));
        jdbc.sql("""
                INSERT INTO enquiries (
                    id, enquiry_reference, client_request_id, event_id, customer_user_id, vendor_id,
                    resource_id, event_start_at, event_end_at, slot_label, room_quantity, guest_count, notes, status
                ) VALUES (
                    :id, :ref, :crid, :eid, :cid, :vid, :rid, :startAt, :endAt, :slot, :rooms, :guests, :notes, 'SENT'
                )
                """)
                .param("id", id).param("ref", ref)
                .param("crid", (clientRequestId == null || clientRequestId.isBlank()) ? null : clientRequestId.trim())
                .param("eid", eventId).param("cid", actor.userId()).param("vid", vendorId).param("rid", resourceId)
                .param("startAt", startAt.atOffset(ZoneOffset.UTC)).param("endAt", endAt.atOffset(ZoneOffset.UTC))
                .param("slot", slotLabel).param("rooms", Math.max(0, roomQuantity)).param("guests", guestCount)
                .param("notes", notes)
                .update();

        return getEnquiryForActor(actor, id);
    }

    @Transactional
    public EnquiryMessageDto postMessage(AuthUser actor, UUID enquiryId, String visibility, String body) {
        EnquiryDto enq = getEnquiryForActor(actor, enquiryId);
        boolean isVendorSide = isVendorOwner(actor, enq.vendorId());
        if ("INTERNAL_NOTE".equalsIgnoreCase(visibility) && !isVendorSide && !actor.isAdmin()) {
            throw AppException.forbidden("Only vendor staff may post internal notes.");
        }
        String vis = "INTERNAL_NOTE".equalsIgnoreCase(visibility) ? "INTERNAL_NOTE" : "PUBLIC_REPLY";
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO enquiry_messages (id, enquiry_id, sender_id, visibility, body) VALUES (:id, :eid, :sid, :vis, :body)")
                .param("id", id).param("eid", enquiryId).param("sid", actor.userId()).param("vis", vis).param("body", body)
                .update();
        if (isVendorSide && "PUBLIC_REPLY".equals(vis) && "SENT".equals(enq.status())) {
            jdbc.sql("UPDATE enquiries SET status = 'REPLIED', updated_at = NOW() WHERE id = :id").param("id", enquiryId).update();
        }
        return new EnquiryMessageDto(id, enquiryId, actor.userId(), actor.fullName(), vis, body, Instant.now());
    }

    public List<EnquiryMessageDto> listMessages(AuthUser actor, UUID enquiryId) {
        EnquiryDto enq = getEnquiryForActor(actor, enquiryId);
        boolean includeInternal = isVendorOwner(actor, enq.vendorId()) || actor.isAdmin();
        return jdbc.sql("""
                SELECT m.id, m.enquiry_id, m.sender_id, u.full_name AS sender_name, m.visibility, m.body, m.created_at
                FROM enquiry_messages m JOIN users u ON u.id = m.sender_id
                WHERE m.enquiry_id = :eid AND (:incInternal = TRUE OR m.visibility = 'PUBLIC_REPLY')
                ORDER BY m.created_at ASC
                """)
                .param("eid", enquiryId).param("incInternal", includeInternal)
                .query((rs, rn) -> new EnquiryMessageDto(
                        rs.getObject("id", UUID.class), rs.getObject("enquiry_id", UUID.class),
                        rs.getObject("sender_id", UUID.class), rs.getString("sender_name"),
                        rs.getString("visibility"), rs.getString("body"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Transactional
    public EnquiryDto declineEnquiry(AuthUser actor, UUID enquiryId, String reason) {
        EnquiryDto enq = getEnquiryForActor(actor, enquiryId);
        vendorService.requireOwnedVendorId(actor, enq.vendorId());
        jdbc.sql("UPDATE enquiries SET status = 'DECLINED', decline_reason = :reason, updated_at = NOW() WHERE id = :id")
                .param("id", enquiryId).param("reason", reason).update();
        return getEnquiryForActor(actor, enquiryId);
    }

    /**
     * 5A.06, 5A.09 & 6A.03:
     * Creates an immutable versioned itemized quote. Revising supersedes the previous version atomically.
     * Server computes units = quantity * nights and integer paise totals (NEVER trusts client totals!).
     */
    @Transactional
    public QuoteDto issueQuoteVersion(AuthUser actor, UUID enquiryId, Instant validUntil,
                                      String exclusions, String cancellationTerms,
                                      String changeSummary, List<LineItemInput> items) {
        EnquiryDto enq = getEnquiryForActor(actor, enquiryId);
        vendorService.requireOwnedVendorId(actor, enq.vendorId());
        if (items == null || items.isEmpty()) {
            throw AppException.badRequest("EMPTY_QUOTE", "Add at least one itemized line.");
        }
        if (!validUntil.isAfter(Instant.now())) {
            throw AppException.badRequest("INVALID_EXPIRY", "Quote validity expiry must be in the future.");
        }

        // Lock enquiry row so concurrent quote revisions serialize cleanly
        jdbc.sql("SELECT id FROM enquiries WHERE id = :id FOR UPDATE").param("id", enquiryId).query(UUID.class).single();

        Integer maxVer = jdbc.sql("SELECT COALESCE(MAX(version_number), 0) FROM quotes WHERE enquiry_id = :eid")
                .param("eid", enquiryId).query(Integer.class).single();
        int nextVer = (maxVer == null ? 0 : maxVer) + 1;

        UUID quoteId = UUID.randomUUID();
        String ref = "QT-" + (100000 + RANDOM.nextInt(900000)) + "-V" + nextVer;

        long subtotal = 0L;
        boolean hasUnknown = false;
        List<QuoteLineItemDto> computed = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            LineItemInput in = items.get(i);
            int qty = Math.max(1, in.quantity());
            int nights = Math.max(1, in.nights());
            int units = Math.multiplyExact(qty, nights);
            long lineTotal = 0L;
            Long unitPrice = in.unitPricePaise();
            if ("UNKNOWN_CHARGE".equals(in.itemType()) || unitPrice == null) {
                if ("UNKNOWN_CHARGE".equals(in.itemType())) {
                    hasUnknown = true;
                }
            } else if (!"EXCLUSION".equals(in.itemType())) {
                if (unitPrice < 0) throw AppException.badRequest("INVALID_PRICE", "Line price cannot be negative.");
                lineTotal = Math.multiplyExact((long) units, unitPrice);
                subtotal = Math.addExact(subtotal, lineTotal);
            }
            computed.add(new QuoteLineItemDto(UUID.randomUUID(), in.itemType(), in.resourceId(),
                    in.label(), qty, nights, units, unitPrice, lineTotal,
                    in.priceBasis() == null ? "PER_EVENT" : in.priceBasis()));
        }

        jdbc.sql("""
                INSERT INTO quotes (
                    id, quote_reference, enquiry_id, vendor_id, customer_user_id, version_number, status,
                    event_start_at, event_end_at, valid_until, subtotal_paise, has_unknown_charges,
                    exclusions_summary, cancellation_terms, change_summary, created_by
                ) VALUES (
                    :id, :ref, :eid, :vid, :cid, :ver, 'SENT',
                    :startAt, :endAt, :valid, :subtotal, :unknown,
                    :excl, :cancelTerms, :change, :by
                )
                """)
                .param("id", quoteId).param("ref", ref).param("eid", enquiryId)
                .param("vid", enq.vendorId()).param("cid", enq.customerUserId()).param("ver", nextVer)
                .param("startAt", enq.eventStartAt().atOffset(ZoneOffset.UTC))
                .param("endAt", enq.eventEndAt().atOffset(ZoneOffset.UTC))
                .param("valid", validUntil.atOffset(ZoneOffset.UTC))
                .param("subtotal", subtotal).param("unknown", hasUnknown)
                .param("excl", exclusions).param("cancelTerms", cancellationTerms)
                .param("change", changeSummary).param("by", actor.userId())
                .update();

        // Mark previous SENT quote as SUPERSEDED now that the new quote row satisfies FK
        jdbc.sql("UPDATE quotes SET status = 'SUPERSEDED', superseded_by_id = :newId WHERE enquiry_id = :eid AND status = 'SENT' AND id <> :newId")
                .param("newId", quoteId).param("eid", enquiryId).update();

        int idx = 0;
        for (QuoteLineItemDto li : computed) {
            jdbc.sql("""
                    INSERT INTO quote_line_items (
                        id, quote_id, item_type, resource_id, label, quantity, nights,
                        computed_units, unit_price_paise, line_total_paise, price_basis, sort_order
                    ) VALUES (:id, :qid, :type, :rid, :lbl, :qty, :nights, :units, :up, :total, :basis, :ord)
                    """)
                    .param("id", li.id()).param("qid", quoteId).param("type", li.itemType())
                    .param("rid", li.resourceId()).param("lbl", li.label()).param("qty", li.quantity())
                    .param("nights", li.nights()).param("units", li.computedUnits())
                    .param("up", li.unitPricePaise()).param("total", li.lineTotalPaise())
                    .param("basis", li.priceBasis()).param("ord", idx++)
                    .update();
        }

        jdbc.sql("UPDATE enquiries SET status = 'QUOTED', updated_at = NOW() WHERE id = :id").param("id", enquiryId).update();
        notifyUser(enq.customerUserId(), "quote-sent-" + quoteId, "QUOTE",
                "New itemized quote received",
                enq.vendorName() + " sent quote " + ref + " (valid until " + validUntil + ").",
                "/customer");
        return getQuote(actor, quoteId);
    }

    /**
     * 5A.10 + 5B.01-03:
     * Customer accepts the latest valid quote version → opens a time-limited TEMPORARILY_HELD
     * reservation request awaiting VENDOR confirmation (NO payment collected, NEVER says confirmed!).
     */
    @Transactional
    public Map<String, Object> acceptQuoteAndHold(AuthUser actor, UUID quoteId, String clientRequestId) {
        if (configService.getBoolean("pause_new_holds", false)) {
            throw AppException.conflict("HOLDS_PAUSED", "New reservation holds are temporarily paused by operations.");
        }
        // Idempotent retry check (5B.03)
        if (clientRequestId != null && !clientRequestId.isBlank()) {
            var existingBooking = jdbc.sql("""
                    SELECT id, booking_reference, status, hold_expires_at FROM bookings WHERE client_request_id = :crid
                    """)
                    .param("crid", clientRequestId.trim()).query().listOfRows().stream().findFirst();
            if (existingBooking.isPresent()) {
                return existingBooking.get();
            }
        }

        // Lock quote row to reject superseded/expired/concurrent acceptances
        var q = jdbc.sql("""
                SELECT q.id, q.quote_reference, q.enquiry_id, q.vendor_id, q.customer_user_id,
                       q.version_number, q.status, q.event_start_at, q.event_end_at, q.valid_until,
                       q.subtotal_paise, e.resource_id, e.guest_count, e.room_quantity, e.slot_label, e.event_id
                FROM quotes q JOIN enquiries e ON e.id = q.enquiry_id
                WHERE q.id = :qid FOR UPDATE OF q
                """)
                .param("qid", quoteId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Quote"));

        if (!actor.userId().equals(q.get("customer_user_id"))) {
            throw AppException.forbidden("Only the enquiry customer can accept this quote.");
        }
        String st = String.valueOf(q.get("status"));
        if (!"SENT".equals(st)) {
            throw AppException.conflict("QUOTE_NOT_ACTIVE", "This quote revision is " + st + " and cannot be accepted.");
        }
        Instant validUntil = toInstant(q.get("valid_until"));
        if (!validUntil.isAfter(Instant.now())) {
            jdbc.sql("UPDATE quotes SET status = 'EXPIRED' WHERE id = :id").param("id", quoteId).update();
            throw AppException.conflict("QUOTE_EXPIRED", "This quote expired on " + validUntil + ". Request a revised quote.");
        }

        UUID vendorId = (UUID) q.get("vendor_id");
        UUID resourceId = (UUID) q.get("resource_id");
        if (resourceId == null) {
            resourceId = jdbc.sql("SELECT id FROM availability_resources WHERE vendor_id = :vid AND active = TRUE ORDER BY created_at LIMIT 1")
                    .param("vid", vendorId).query(UUID.class).optional()
                    .orElseThrow(() -> AppException.conflict("NO_RESOURCE", "Vendor has no active resource to hold."));
        }
        Instant startAt = toInstant(q.get("event_start_at"));
        Instant endAt = toInstant(q.get("event_end_at"));
        long subtotal = ((Number) q.get("subtotal_paise")).longValue();
        int holdMinutes = configService.getInt("booking_hold_minutes", 15);
        Instant holdExpiresAt = Instant.now().plus(holdMinutes, ChronoUnit.MINUTES);
        int qty = Math.max(1, q.get("room_quantity") == null ? 1 : ((Number) q.get("room_quantity")).intValue());

        UUID bookingId = UUID.randomUUID();
        String bookingRef = "RSV-" + (100000 + RANDOM.nextInt(900000));
        jdbc.sql("""
                INSERT INTO bookings (
                    id, booking_reference, client_request_id, event_id, customer_user_id, vendor_id, resource_id,
                    source, status, start_at, end_at, slot_label, requested_quantity, guest_count,
                    vendor_amount_paise, convenience_fee_paise, total_customer_paise, hold_expires_at,
                    accepted_quote_id, accepted_quote_version
                ) VALUES (
                    :id, :ref, :crid, :eid, :cid, :vid, :rid,
                    'ONLINE', 'TEMPORARILY_HELD', :startAt, :endAt, :slot, :qty, :guests,
                    :amt, 0, :amt, :holdExp, :qid, :qver
                )
                """)
                .param("id", bookingId).param("ref", bookingRef)
                .param("crid", (clientRequestId == null || clientRequestId.isBlank()) ? null : clientRequestId.trim())
                .param("eid", q.get("event_id")).param("cid", actor.userId()).param("vid", vendorId).param("rid", resourceId)
                .param("startAt", startAt.atOffset(ZoneOffset.UTC)).param("endAt", endAt.atOffset(ZoneOffset.UTC))
                .param("slot", q.get("slot_label")).param("qty", qty).param("guests", q.get("guest_count"))
                .param("amt", subtotal).param("holdExp", holdExpiresAt.atOffset(ZoneOffset.UTC))
                .param("qid", quoteId).param("qver", q.get("version_number"))
                .update();

        // Atomic hierarchy lock + lazy expired hold clear + capacity check
        inventoryService.allocateWithHierarchyLock(
                resourceId, vendorId, bookingId,
                "ONLINE_HOLD", "HELD", qty, startAt, endAt, holdExpiresAt,
                "Accepted quote " + q.get("quote_reference") + " — awaiting vendor confirmation",
                actor.userId(), null);

        jdbc.sql("UPDATE quotes SET status = 'ACCEPTED', accepted_at = NOW() WHERE id = :id").param("id", quoteId).update();
        jdbc.sql("UPDATE enquiries SET status = 'ACCEPTED', updated_at = NOW() WHERE id = :id").param("id", q.get("enquiry_id")).update();

        jdbc.sql("""
                INSERT INTO booking_history (booking_id, actor_id, actor_role, event_type, from_status, to_status, reason, visibility)
                VALUES (:bid, :actor, 'ROLE_CUSTOMER', 'QUOTE_ACCEPTED_HOLD', NULL, 'TEMPORARILY_HELD', :reason, 'PUBLIC')
                """)
                .param("bid", bookingId).param("actor", actor.userId())
                .param("reason", "Accepted quote " + q.get("quote_reference") + " — pending vendor confirmation")
                .update();

        auditService.record(actor, "QUOTE_ACCEPTED_HOLD", "BOOKING", bookingId.toString(),
                "Customer accepted quote and placed temporary hold " + bookingRef, "{}");

        return Map.of(
                "bookingId", bookingId,
                "bookingReference", bookingRef,
                "status", "TEMPORARILY_HELD",
                "holdExpiresAt", holdExpiresAt,
                "message", "Request submitted with a temporary hold. Awaiting vendor confirmation."
        );
    }

    public EnquiryDto getEnquiryForActor(AuthUser actor, UUID enquiryId) {
        EnquiryDto e = jdbc.sql(enquirySelect() + " WHERE e.id = :id")
                .param("id", enquiryId).query(this::mapEnquiry).optional()
                .orElseThrow(() -> AppException.notFound("Enquiry"));
        if (!actor.isAdmin() && !e.customerUserId().equals(actor.userId()) && !isVendorOwner(actor, e.vendorId())) {
            throw AppException.forbidden("You do not have access to this enquiry.");
        }
        return e;
    }

    public List<EnquiryDto> listCustomerEnquiries(UUID customerId) {
        return jdbc.sql(enquirySelect() + " WHERE e.customer_user_id = :cid ORDER BY e.updated_at DESC")
                .param("cid", customerId).query(this::mapEnquiry).list();
    }

    public List<EnquiryDto> listVendorEnquiries(AuthUser actor, UUID vendorId) {
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        return jdbc.sql(enquirySelect() + " WHERE e.vendor_id = :vid ORDER BY e.updated_at DESC")
                .param("vid", owned).query(this::mapEnquiry).list();
    }

    public QuoteDto getQuote(AuthUser actor, UUID quoteId) {
        var row = jdbc.sql("""
                SELECT q.*, v.business_name AS vendor_name
                FROM quotes q JOIN vendors v ON v.id = q.vendor_id WHERE q.id = :id
                """)
                .param("id", quoteId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Quote"));
        UUID custId = (UUID) row.get("customer_user_id");
        UUID vid = (UUID) row.get("vendor_id");
        if (!actor.isAdmin() && !custId.equals(actor.userId()) && !isVendorOwner(actor, vid)) {
            throw AppException.forbidden("You do not have access to this quote.");
        }
        List<QuoteLineItemDto> items = jdbc.sql("""
                SELECT id, item_type, resource_id, label, quantity, nights, computed_units,
                       unit_price_paise, line_total_paise, price_basis
                FROM quote_line_items WHERE quote_id = :qid ORDER BY sort_order
                """)
                .param("qid", quoteId)
                .query((rs, rn) -> new QuoteLineItemDto(
                        rs.getObject("id", UUID.class), rs.getString("item_type"),
                        rs.getObject("resource_id", UUID.class), rs.getString("label"),
                        rs.getInt("quantity"), rs.getInt("nights"), rs.getInt("computed_units"),
                        (Long) rs.getObject("unit_price_paise"), rs.getLong("line_total_paise"),
                        rs.getString("price_basis")))
                .list();

        Instant validUntil = toInstant(row.get("valid_until"));
        String status = String.valueOf(row.get("status"));
        if ("SENT".equals(status) && !validUntil.isAfter(Instant.now())) {
            status = "EXPIRED";
        }
        return new QuoteDto(
                (UUID) row.get("id"), (String) row.get("quote_reference"), (UUID) row.get("enquiry_id"),
                vid, (String) row.get("vendor_name"), ((Number) row.get("version_number")).intValue(),
                status, toInstant(row.get("event_start_at")),
                toInstant(row.get("event_end_at")), validUntil,
                ((Number) row.get("subtotal_paise")).longValue(), Boolean.TRUE.equals(row.get("has_unknown_charges")),
                (String) row.get("exclusions_summary"), (String) row.get("cancellation_terms"),
                (String) row.get("change_summary"), (String) row.get("currency"),
                row.get("accepted_at") != null ? toInstant(row.get("accepted_at")) : null,
                toInstant(row.get("created_at")), items);
    }

    private Instant toInstant(Object val) {
        if (val instanceof Instant i) return i;
        if (val instanceof OffsetDateTime o) return o.toInstant();
        if (val instanceof java.sql.Timestamp t) return t.toInstant();
        throw new IllegalStateException("Unsupported timestamp type: " + (val == null ? "null" : val.getClass()));
    }

    public List<QuoteDto> listQuotesForEnquiry(AuthUser actor, UUID enquiryId) {
        getEnquiryForActor(actor, enquiryId);
        List<UUID> ids = jdbc.sql("SELECT id FROM quotes WHERE enquiry_id = :eid ORDER BY version_number DESC")
                .param("eid", enquiryId).query(UUID.class).list();
        return ids.stream().map(id -> getQuote(actor, id)).toList();
    }

    private boolean isVendorOwner(AuthUser actor, UUID vendorId) {
        try {
            vendorService.requireOwnedVendorId(actor, vendorId);
            return true;
        } catch (AppException e) {
            return false;
        }
    }

    private void notifyUser(UUID userId, String dedupeKey, String category, String title, String body, String link) {
        if (configService.getBoolean("pause_outgoing_notifications", false)) return;
        jdbc.sql("""
                INSERT INTO in_app_notifications (user_id, dedupe_key, category, title, body, link_url)
                VALUES (:uid, :dk, :cat, :title, :body, :link)
                ON CONFLICT (dedupe_key) DO NOTHING
                """)
                .param("uid", userId).param("dk", dedupeKey).param("cat", category)
                .param("title", title).param("body", body).param("link", link).update();
    }

    private String enquirySelect() {
        return """
                SELECT e.id, e.enquiry_reference, e.event_id, e.customer_user_id, u.full_name AS customer_name,
                       e.vendor_id, v.business_name AS vendor_name, e.resource_id, ar.name AS resource_name,
                       e.event_start_at, e.event_end_at, e.slot_label, e.room_quantity, e.guest_count,
                       e.notes, e.status, e.decline_reason, e.created_at, e.updated_at
                FROM enquiries e
                JOIN users u ON u.id = e.customer_user_id
                JOIN vendors v ON v.id = e.vendor_id
                LEFT JOIN availability_resources ar ON ar.id = e.resource_id
                """;
    }

    private EnquiryDto mapEnquiry(java.sql.ResultSet rs, int rn) throws java.sql.SQLException {
        return new EnquiryDto(
                rs.getObject("id", UUID.class), rs.getString("enquiry_reference"),
                rs.getObject("event_id", UUID.class), rs.getObject("customer_user_id", UUID.class),
                rs.getString("customer_name"), rs.getObject("vendor_id", UUID.class),
                rs.getString("vendor_name"), rs.getObject("resource_id", UUID.class),
                rs.getString("resource_name"),
                rs.getObject("event_start_at", OffsetDateTime.class).toInstant(),
                rs.getObject("event_end_at", OffsetDateTime.class).toInstant(),
                rs.getString("slot_label"), rs.getInt("room_quantity"), rs.getInt("guest_count"),
                rs.getString("notes"), rs.getString("status"), rs.getString("decline_reason"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
