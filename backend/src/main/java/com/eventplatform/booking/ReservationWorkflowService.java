package com.eventplatform.booking;

import com.eventplatform.availability.InventoryService;
import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuditService;
import com.eventplatform.shared.AuthUser;
import com.eventplatform.shared.PlatformConfigService;
import com.eventplatform.vendor.VendorService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Release 2 Vendor-Confirmed Reservation lifecycle (5B.01–5B.12, 3B.05–3B.06).
 * Operates completely independently of payment collection.
 */
@Service
public class ReservationWorkflowService {

    private final JdbcClient jdbc;
    private final InventoryService inventoryService;
    private final VendorService vendorService;
    private final AuditService auditService;
    private final PlatformConfigService configService;

    public ReservationWorkflowService(JdbcClient jdbc,
                                      InventoryService inventoryService,
                                      VendorService vendorService,
                                      AuditService auditService,
                                      PlatformConfigService configService) {
        this.jdbc = jdbc;
        this.inventoryService = inventoryService;
        this.vendorService = vendorService;
        this.auditService = auditService;
        this.configService = configService;
    }

    public record HistoryEventDto(
            UUID id, UUID bookingId, String actorRole, String eventType,
            String fromStatus, String toStatus, String reason, String visibility, Instant createdAt
    ) {}

    /**
     * 5B.07 + 5B.08: Vendor approves a pending held reservation without any payment provider.
     * Row lock guarantees if two staff click Confirm/Decline at once, only the first valid transition wins.
     */
    @Transactional
    public Map<String, Object> confirmByVendor(AuthUser actor, UUID bookingId, String note) {
        var row = jdbc.sql("""
                SELECT id, booking_reference, vendor_id, resource_id, customer_user_id,
                       status, start_at, end_at, requested_quantity, hold_expires_at
                FROM bookings WHERE id = :id FOR UPDATE
                """)
                .param("id", bookingId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Booking"));

        UUID vendorId = (UUID) row.get("vendor_id");
        vendorService.requireOwnedVendorId(actor, vendorId);

        String currentStatus = String.valueOf(row.get("status"));
        if (!"TEMPORARILY_HELD".equals(currentStatus) && !"AWAITING_CONFIRMATION".equals(currentStatus)) {
            throw AppException.conflict("INVALID_TRANSITION",
                    "Booking is already " + currentStatus + " and cannot be confirmed again.");
        }

        if (row.get("hold_expires_at") != null) {
            Instant expiry = toInstant(row.get("hold_expires_at"));
            if (!expiry.isAfter(Instant.now())) {
                jdbc.sql("UPDATE bookings SET status = 'EXPIRED', updated_at = NOW() WHERE id = :id").param("id", bookingId).update();
                jdbc.sql("UPDATE resource_allocations SET status = 'EXPIRED', updated_at = NOW() WHERE booking_id = :id AND status = 'HELD'").param("id", bookingId).update();
                recordHistory(bookingId, actor, "HOLD_EXPIRED", currentStatus, "EXPIRED", "Hold expired before vendor decision", "PUBLIC");
                throw AppException.conflict("HOLD_EXPIRED", "Hold expired before approval. Customer must submit a fresh request.");
            }
        }

        // Convert valid held allocations to CONFIRMED
        int updatedAllocs = jdbc.sql("""
                UPDATE resource_allocations
                SET status = 'CONFIRMED', allocation_type = 'ONLINE_BOOKING', hold_expires_at = NULL, updated_at = NOW()
                WHERE booking_id = :bid AND status = 'HELD'
                """)
                .param("bid", bookingId).update();

        // If no live HELD row remained, re-run full conflict check under hierarchy lock before confirming
        if (updatedAllocs == 0) {
            inventoryService.allocateWithHierarchyLock(
                    (UUID) row.get("resource_id"), vendorId, bookingId,
                    "ONLINE_BOOKING", "CONFIRMED", ((Number) row.get("requested_quantity")).intValue(),
                    toInstant(row.get("start_at")),
                    toInstant(row.get("end_at")),
                    null, "Confirmed by vendor", actor.userId(), bookingId);
        }

        jdbc.sql("""
                UPDATE bookings
                SET status = 'CONFIRMED', confirmed_at = NOW(), hold_expires_at = NULL,
                    decided_by = :by, decided_at = NOW(), decision_reason = :note, updated_at = NOW()
                WHERE id = :id
                """)
                .param("id", bookingId).param("by", actor.userId()).param("note", note).update();

        recordHistory(bookingId, actor, "VENDOR_CONFIRMED", currentStatus, "CONFIRMED",
                note == null ? "Reservation confirmed by vendor (no payment collected)" : note, "PUBLIC");
        auditService.record(actor, "BOOKING_CONFIRMED_BY_VENDOR", "BOOKING", bookingId.toString(),
                "Vendor confirmed reservation " + row.get("booking_reference"), "{}");

        UUID custId = (UUID) row.get("customer_user_id");
        if (custId != null) {
            notify(custId, "bk-confirmed-" + bookingId, "BOOKING",
                    "Reservation confirmed",
                    "Booking " + row.get("booking_reference") + " has been confirmed by the vendor (reservation only).",
                    "/customer");
        }
        return Map.of("bookingId", bookingId, "bookingReference", row.get("booking_reference"), "status", "CONFIRMED");
    }

    @Transactional
    public Map<String, Object> declineByVendor(AuthUser actor, UUID bookingId, String reason) {
        var row = jdbc.sql("""
                SELECT id, booking_reference, vendor_id, customer_user_id, status
                FROM bookings WHERE id = :id FOR UPDATE
                """)
                .param("id", bookingId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Booking"));

        vendorService.requireOwnedVendorId(actor, (UUID) row.get("vendor_id"));
        String currentStatus = String.valueOf(row.get("status"));
        if (!List.of("TEMPORARILY_HELD", "AWAITING_CONFIRMATION", "REQUESTED").contains(currentStatus)) {
            throw AppException.conflict("INVALID_TRANSITION", "Cannot decline booking in status " + currentStatus);
        }

        jdbc.sql("""
                UPDATE bookings
                SET status = 'CANCELLED', cancellation_reason = :reason, cancelled_at = NOW(),
                    decided_by = :by, decided_at = NOW(), decision_reason = :reason, updated_at = NOW()
                WHERE id = :id
                """)
                .param("id", bookingId).param("reason", reason).param("by", actor.userId()).update();

        int released = jdbc.sql("""
                UPDATE resource_allocations SET status = 'RELEASED', updated_at = NOW()
                WHERE booking_id = :bid AND status IN ('HELD', 'CONFIRMED')
                """).param("bid", bookingId).update();
        if (released > 0) {
            bumpRevisionsForBooking(bookingId);
        }

        recordHistory(bookingId, actor, "VENDOR_DECLINED", currentStatus, "CANCELLED", reason, "PUBLIC");
        UUID custId = (UUID) row.get("customer_user_id");
        if (custId != null) {
            notify(custId, "bk-declined-" + bookingId, "BOOKING",
                    "Reservation request declined",
                    "Request " + row.get("booking_reference") + " was declined: " + reason,
                    "/customer");
        }
        return Map.of("bookingId", bookingId, "status", "CANCELLED", "releasedAllocations", released);
    }

    /**
     * 3B.06 + 5B.10: Idempotent cancellation — submitting twice restores capacity ONLY ONCE.
     */
    @Transactional
    public Map<String, Object> cancelIdempotently(AuthUser actor, UUID bookingId, String reason) {
        var row = jdbc.sql("""
                SELECT id, booking_reference, vendor_id, customer_user_id, status
                FROM bookings WHERE id = :id FOR UPDATE
                """)
                .param("id", bookingId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Booking"));

        boolean isCust = actor.userId().equals(row.get("customer_user_id"));
        boolean isVendor = isVendorOwner(actor, (UUID) row.get("vendor_id"));
        if (!isCust && !isVendor && !actor.isAdmin()) {
            throw AppException.forbidden("You do not have permission to cancel this booking.");
        }

        String currentStatus = String.valueOf(row.get("status"));
        if ("CANCELLED".equals(currentStatus)) {
            return Map.of("bookingId", bookingId, "status", "CANCELLED", "releasedAllocations", 0, "idempotent", true);
        }
        if (List.of("EXPIRED", "COMPLETED").contains(currentStatus)) {
            throw AppException.conflict("INVALID_STATE", "Booking in status " + currentStatus + " cannot be cancelled.");
        }

        jdbc.sql("""
                UPDATE bookings
                SET status = 'CANCELLED', cancellation_status = 'APPROVED',
                    cancellation_reason = :reason, cancelled_at = NOW(), updated_at = NOW()
                WHERE id = :id
                """).param("id", bookingId).param("reason", reason).update();

        int released = jdbc.sql("""
                UPDATE resource_allocations SET status = 'RELEASED', updated_at = NOW()
                WHERE booking_id = :bid AND status IN ('HELD', 'CONFIRMED')
                """).param("bid", bookingId).update();
        if (released > 0) {
            bumpRevisionsForBooking(bookingId);
        }

        recordHistory(bookingId, actor, "CANCELLED", currentStatus, "CANCELLED", reason, "PUBLIC");
        return Map.of("bookingId", bookingId, "status", "CANCELLED", "releasedAllocations", released, "idempotent", false);
    }

    /**
     * 3B.05 + 5B.11: Atomic move / reschedule. If target resource/window conflicts,
     * transaction rolls back completely and preserves the original booking & date!
     */
    @Transactional
    public Map<String, Object> rescheduleAtomically(AuthUser actor, UUID bookingId, UUID targetResourceId,
                                                    Instant newStartAt, Instant newEndAt, int newQuantity, String reason) {
        if (!newEndAt.isAfter(newStartAt)) {
            throw AppException.badRequest("INVALID_RANGE", "New end time must be after start time.");
        }
        var row = jdbc.sql("""
                SELECT id, vendor_id, resource_id, status, start_at, end_at, requested_quantity, booking_reference
                FROM bookings WHERE id = :id FOR UPDATE
                """)
                .param("id", bookingId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Booking"));

        UUID vendorId = (UUID) row.get("vendor_id");
        vendorService.requireOwnedVendorId(actor, vendorId);

        String st = String.valueOf(row.get("status"));
        if (!List.of("TEMPORARILY_HELD", "CONFIRMED").contains(st)) {
            throw AppException.conflict("INVALID_STATE", "Only held or confirmed bookings can be rescheduled.");
        }

        UUID destResource = targetResourceId != null ? targetResourceId : (UUID) row.get("resource_id");
        String allocStatus = "CONFIRMED".equals(st) ? "CONFIRMED" : "HELD";
        String allocType = "CONFIRMED".equals(st) ? "ONLINE_BOOKING" : "ONLINE_HOLD";

        // Validate & allocate new window first (excluding only this booking's own hold); throws 409 on busy slot!
        inventoryService.allocateWithHierarchyLock(
                destResource, vendorId, bookingId, allocType, allocStatus,
                Math.max(1, newQuantity), newStartAt, newEndAt, null,
                "Rescheduled " + row.get("booking_reference"), actor.userId(), bookingId);

        // Release old allocations created prior to this swap
        jdbc.sql("""
                UPDATE resource_allocations SET status = 'RELEASED', updated_at = NOW()
                WHERE booking_id = :bid AND status IN ('HELD', 'CONFIRMED')
                  AND NOT (resource_id = :dest AND start_at = :newStart AND end_at = :newEnd)
                """)
                .param("bid", bookingId).param("dest", destResource)
                .param("newStart", newStartAt.atOffset(ZoneOffset.UTC))
                .param("newEnd", newEndAt.atOffset(ZoneOffset.UTC)).update();

        jdbc.sql("""
                UPDATE bookings
                SET resource_id = :dest, start_at = :newStart, end_at = :newEnd,
                    requested_quantity = :qty, updated_at = NOW()
                WHERE id = :id
                """)
                .param("id", bookingId).param("dest", destResource)
                .param("newStart", newStartAt.atOffset(ZoneOffset.UTC))
                .param("newEnd", newEndAt.atOffset(ZoneOffset.UTC))
                .param("qty", Math.max(1, newQuantity)).update();

        recordHistory(bookingId, actor, "RESCHEDULED", st, st, reason, "PUBLIC");
        return Map.of("bookingId", bookingId, "resourceId", destResource, "startAt", newStartAt, "endAt", newEndAt, "status", st);
    }

    public List<HistoryEventDto> getHistory(AuthUser actor, UUID bookingId) {
        var b = jdbc.sql("SELECT vendor_id, customer_user_id FROM bookings WHERE id = :id")
                .param("id", bookingId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Booking"));
        boolean isCust = actor.userId().equals(b.get("customer_user_id"));
        boolean isVendor = isVendorOwner(actor, (UUID) b.get("vendor_id"));
        if (!isCust && !isVendor && !actor.isAdmin()) {
            throw AppException.forbidden("You do not have access to this booking timeline.");
        }
        boolean includeInternal = isVendor || actor.isAdmin();
        return jdbc.sql("""
                SELECT id, booking_id, actor_role, event_type, from_status, to_status, reason, visibility, created_at
                FROM booking_history
                WHERE booking_id = :bid AND (:incInternal = TRUE OR visibility = 'PUBLIC')
                ORDER BY created_at ASC
                """)
                .param("bid", bookingId).param("incInternal", includeInternal)
                .query((rs, rn) -> new HistoryEventDto(
                        rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
                        rs.getString("actor_role"), rs.getString("event_type"),
                        rs.getString("from_status"), rs.getString("to_status"),
                        rs.getString("reason"), rs.getString("visibility"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    private void bumpRevisionsForBooking(UUID bookingId) {
        jdbc.sql("""
                UPDATE availability_resources ar
                SET revision = ar.revision + 1, updated_at = NOW()
                WHERE EXISTS (SELECT 1 FROM resource_allocations ra WHERE ra.booking_id = :bid AND ra.resource_id = ar.id)
                """).param("bid", bookingId).update();
    }

    private void recordHistory(UUID bookingId, AuthUser actor, String eventType, String from, String to, String reason, String visibility) {
        jdbc.sql("""
                INSERT INTO booking_history (booking_id, actor_id, actor_role, event_type, from_status, to_status, reason, visibility)
                VALUES (:bid, :aid, :role, :et, :from, :to, :reason, :vis)
                """)
                .param("bid", bookingId).param("aid", actor.userId())
                .param("role", String.join(",", actor.roles())).param("et", eventType)
                .param("from", from).param("to", to).param("reason", reason).param("vis", visibility).update();
    }

    private void notify(UUID userId, String dedupeKey, String category, String title, String body, String link) {
        if (configService.getBoolean("pause_outgoing_notifications", false)) return;
        jdbc.sql("""
                INSERT INTO in_app_notifications (user_id, dedupe_key, category, title, body, link_url)
                VALUES (:uid, :dk, :cat, :title, :body, :link)
                ON CONFLICT (dedupe_key) DO NOTHING
                """)
                .param("uid", userId).param("dk", dedupeKey).param("cat", category)
                .param("title", title).param("body", body).param("link", link).update();
    }

    private Instant toInstant(Object val) {
        if (val instanceof Instant i) return i;
        if (val instanceof OffsetDateTime o) return o.toInstant();
        if (val instanceof java.sql.Timestamp t) return t.toInstant();
        throw new IllegalStateException("Unsupported timestamp type: " + (val == null ? "null" : val.getClass()));
    }

    private boolean isVendorOwner(AuthUser actor, UUID vendorId) {
        try {
            vendorService.requireOwnedVendorId(actor, vendorId);
            return true;
        } catch (AppException e) {
            return false;
        }
    }
}
