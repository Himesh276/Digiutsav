package com.eventplatform.availability;

import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuthUser;
import com.eventplatform.vendor.VendorService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class AvailabilityService {

    private final JdbcClient jdbc;
    private final VendorService vendorService;

    public AvailabilityService(JdbcClient jdbc, VendorService vendorService) {
        this.jdbc = jdbc;
        this.vendorService = vendorService;
    }

    public record ResourceDto(
            UUID id,
            UUID vendorId,
            UUID branchId,
            UUID categoryId,
            String name,
            String resourceType,
            String description,
            int totalCapacity,
            boolean exclusive,
            Integer seatingCapacity,
            Integer diningCapacity,
            long unitPricePaise,
            String pricingModel,
            int setupBufferMinutes,
            int teardownBufferMinutes,
            String attributesJson,
            Instant lastConfirmedAt,
            boolean active
    ) {}

    public record AllocationDto(
            UUID id,
            UUID resourceId,
            UUID vendorId,
            UUID bookingId,
            String allocationType,
            String status,
            boolean exclusive,
            int quantity,
            Instant startAt,
            Instant endAt,
            Instant holdExpiresAt,
            String notes
    ) {}

    public record AvailabilityCheckResult(
            UUID resourceId,
            String resourceName,
            boolean exclusive,
            int totalCapacity,
            int allocatedQuantity,
            int remainingCapacity,
            boolean available,
            boolean staleAvailabilityWarning,
            Instant lastConfirmedAt
    ) {}

    public record CreateResourceCommand(
            UUID branchId, UUID categoryId, String name, String resourceType,
            String description, int totalCapacity, boolean exclusive,
            Integer seatingCapacity, Integer diningCapacity, long unitPricePaise,
            String pricingModel, int setupBufferMinutes, int teardownBufferMinutes,
            String attributesJson
    ) {}

    public List<ResourceDto> listResourcesByVendor(UUID vendorId) {
        return jdbc.sql("""
                SELECT id, vendor_id, branch_id, category_id, name, resource_type, description,
                       total_capacity, is_exclusive, seating_capacity, dining_capacity,
                       unit_price_paise, pricing_model, setup_buffer_minutes, teardown_buffer_minutes,
                       attributes::text AS attrs_json, last_confirmed_at, active
                FROM availability_resources
                WHERE vendor_id = :vid AND active = TRUE
                ORDER BY name
                """)
                .param("vid", vendorId)
                .query((rs, rn) -> new ResourceDto(
                        rs.getObject("id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getObject("branch_id", UUID.class), rs.getObject("category_id", UUID.class),
                        rs.getString("name"), rs.getString("resource_type"), rs.getString("description"),
                        rs.getInt("total_capacity"), rs.getBoolean("is_exclusive"),
                        (Integer) rs.getObject("seating_capacity"), (Integer) rs.getObject("dining_capacity"),
                        rs.getLong("unit_price_paise"), rs.getString("pricing_model"),
                        rs.getInt("setup_buffer_minutes"), rs.getInt("teardown_buffer_minutes"),
                        rs.getString("attrs_json"),
                        rs.getObject("last_confirmed_at", OffsetDateTime.class).toInstant(),
                        rs.getBoolean("active")))
                .list();
    }

    public ResourceDto getResource(UUID resourceId) {
        return jdbc.sql("""
                SELECT id, vendor_id, branch_id, category_id, name, resource_type, description,
                       total_capacity, is_exclusive, seating_capacity, dining_capacity,
                       unit_price_paise, pricing_model, setup_buffer_minutes, teardown_buffer_minutes,
                       attributes::text AS attrs_json, last_confirmed_at, active
                FROM availability_resources
                WHERE id = :id
                """)
                .param("id", resourceId)
                .query((rs, rn) -> new ResourceDto(
                        rs.getObject("id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getObject("branch_id", UUID.class), rs.getObject("category_id", UUID.class),
                        rs.getString("name"), rs.getString("resource_type"), rs.getString("description"),
                        rs.getInt("total_capacity"), rs.getBoolean("is_exclusive"),
                        (Integer) rs.getObject("seating_capacity"), (Integer) rs.getObject("dining_capacity"),
                        rs.getLong("unit_price_paise"), rs.getString("pricing_model"),
                        rs.getInt("setup_buffer_minutes"), rs.getInt("teardown_buffer_minutes"),
                        rs.getString("attrs_json"),
                        rs.getObject("last_confirmed_at", OffsetDateTime.class).toInstant(),
                        rs.getBoolean("active")))
                .optional()
                .orElseThrow(() -> AppException.notFound("Resource"));
    }

    public AvailabilityCheckResult checkAvailability(UUID resourceId, Instant startAt, Instant endAt, int requestedQty) {
        if (!endAt.isAfter(startAt)) {
            throw AppException.badRequest("INVALID_RANGE", "End time must be after start time.");
        }
        ResourceDto res = getResource(resourceId);
        Instant effectiveStart = startAt.minus(res.setupBufferMinutes(), ChronoUnit.MINUTES);
        Instant effectiveEnd = endAt.plus(res.teardownBufferMinutes(), ChronoUnit.MINUTES);

        Integer allocated = jdbc.sql("""
                SELECT COALESCE(SUM(quantity), 0)
                FROM resource_allocations
                WHERE resource_id = :rid
                  AND status IN ('HELD', 'CONFIRMED', 'BLOCKED')
                  AND (status <> 'HELD' OR hold_expires_at IS NULL OR hold_expires_at > NOW())
                  AND allocation_range && tstzrange(CAST(:startAt AS timestamptz), CAST(:endAt AS timestamptz), '[)')
                """)
                .param("rid", resourceId)
                .param("startAt", effectiveStart.atOffset(ZoneOffset.UTC))
                .param("endAt", effectiveEnd.atOffset(ZoneOffset.UTC))
                .query(Integer.class)
                .single();

        int used = allocated == null ? 0 : allocated;
        int remaining = Math.max(0, res.totalCapacity() - used);
        boolean available = res.exclusive() ? used == 0 : remaining >= requestedQty;
        boolean stale = res.lastConfirmedAt().isBefore(Instant.now().minus(72, ChronoUnit.HOURS));

        return new AvailabilityCheckResult(
                res.id(), res.name(), res.exclusive(), res.totalCapacity(),
                used, remaining, available, stale, res.lastConfirmedAt());
    }

    /**
     * Authoritative atomic allocation with row-level pessimistic lock (FOR UPDATE)
     * plus PostgreSQL btree_gist EXCLUDE constraint backstop for exclusive resources.
     */
    @Transactional
    public AllocationDto allocateAtomically(
            UUID resourceId, UUID vendorId, UUID bookingId,
            String allocationType, String status, int quantity,
            Instant startAt, Instant endAt, Instant holdExpiresAt,
            String notes, UUID actorId
    ) {
        if (!endAt.isAfter(startAt)) {
            throw AppException.badRequest("INVALID_RANGE", "End time must be after start time.");
        }
        // Pessimistic row lock serializes concurrent allocation attempts for the same resource
        ResourceDto res = jdbc.sql("""
                SELECT id, vendor_id, branch_id, category_id, name, resource_type, description,
                       total_capacity, is_exclusive, seating_capacity, dining_capacity,
                       unit_price_paise, pricing_model, setup_buffer_minutes, teardown_buffer_minutes,
                       attributes::text AS attrs_json, last_confirmed_at, active
                FROM availability_resources
                WHERE id = :rid
                FOR UPDATE
                """)
                .param("rid", resourceId)
                .query((rs, rn) -> new ResourceDto(
                        rs.getObject("id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getObject("branch_id", UUID.class), rs.getObject("category_id", UUID.class),
                        rs.getString("name"), rs.getString("resource_type"), rs.getString("description"),
                        rs.getInt("total_capacity"), rs.getBoolean("is_exclusive"),
                        (Integer) rs.getObject("seating_capacity"), (Integer) rs.getObject("dining_capacity"),
                        rs.getLong("unit_price_paise"), rs.getString("pricing_model"),
                        rs.getInt("setup_buffer_minutes"), rs.getInt("teardown_buffer_minutes"),
                        rs.getString("attrs_json"),
                        rs.getObject("last_confirmed_at", OffsetDateTime.class).toInstant(),
                        rs.getBoolean("active")))
                .optional()
                .orElseThrow(() -> AppException.notFound("Resource"));

        if (!res.active()) {
            throw AppException.conflict("RESOURCE_INACTIVE", "This resource is currently inactive.");
        }
        if (quantity < 1) {
            throw AppException.badRequest("INVALID_QUANTITY", "Quantity must be at least 1.");
        }

        Instant effectiveStart = res.exclusive()
                ? startAt.minus(res.setupBufferMinutes(), ChronoUnit.MINUTES) : startAt;
        Instant effectiveEnd = res.exclusive()
                ? endAt.plus(res.teardownBufferMinutes(), ChronoUnit.MINUTES) : endAt;

        Integer used = jdbc.sql("""
                SELECT COALESCE(SUM(quantity), 0)
                FROM resource_allocations
                WHERE resource_id = :rid
                  AND status IN ('HELD', 'CONFIRMED', 'BLOCKED')
                  AND (status <> 'HELD' OR hold_expires_at IS NULL OR hold_expires_at > NOW())
                  AND allocation_range && tstzrange(CAST(:startAt AS timestamptz), CAST(:endAt AS timestamptz), '[)')
                """)
                .param("rid", resourceId)
                .param("startAt", effectiveStart.atOffset(ZoneOffset.UTC))
                .param("endAt", effectiveEnd.atOffset(ZoneOffset.UTC))
                .query(Integer.class)
                .single();

        int currentUsed = used == null ? 0 : used;
        if (res.exclusive() && currentUsed > 0) {
            throw AppException.conflict("RESOURCE_CONFLICT",
                    "This resource is already reserved, held, or blocked during the selected period (including setup/teardown buffer).");
        }
        if (!res.exclusive() && currentUsed + quantity > res.totalCapacity()) {
            throw AppException.conflict("INSUFFICIENT_CAPACITY",
                    "Only " + Math.max(0, res.totalCapacity() - currentUsed) + " unit(s) remain available for this period.");
        }

        UUID allocId = UUID.randomUUID();
        OffsetDateTime effStartOdt = effectiveStart.atOffset(ZoneOffset.UTC);
        OffsetDateTime effEndOdt = effectiveEnd.atOffset(ZoneOffset.UTC);
        OffsetDateTime holdOdt = holdExpiresAt != null ? holdExpiresAt.atOffset(ZoneOffset.UTC) : null;

        jdbc.sql("""
                INSERT INTO resource_allocations (
                    id, resource_id, vendor_id, booking_id, allocation_type, status,
                    is_exclusive, quantity, start_at, end_at, allocation_range,
                    hold_expires_at, notes, created_by
                ) VALUES (
                    :id, :rid, :vid, :bid, :type, :status,
                    :exclusive, :qty, :startAt, :endAt, tstzrange(:effStart, :effEnd, '[)'),
                    :holdExp, :notes, :actorId
                )
                """)
                .param("id", allocId).param("rid", resourceId).param("vid", vendorId)
                .param("bid", bookingId).param("type", allocationType).param("status", status)
                .param("exclusive", res.exclusive()).param("qty", quantity)
                .param("startAt", startAt.atOffset(ZoneOffset.UTC)).param("endAt", endAt.atOffset(ZoneOffset.UTC))
                .param("effStart", effStartOdt).param("effEnd", effEndOdt)
                .param("holdExp", holdOdt).param("notes", notes).param("actorId", actorId)
                .update();

        return new AllocationDto(allocId, resourceId, vendorId, bookingId, allocationType, status,
                res.exclusive(), quantity, startAt, endAt, holdExpiresAt, notes);
    }

    @Transactional
    public void confirmBookingAllocation(UUID bookingId) {
        jdbc.sql("""
                UPDATE resource_allocations
                SET status = 'CONFIRMED', allocation_type = 'ONLINE_BOOKING', hold_expires_at = NULL, updated_at = NOW()
                WHERE booking_id = :bid AND status = 'HELD'
                """)
                .param("bid", bookingId).update();
    }

    @Transactional
    public void releaseBookingAllocation(UUID bookingId, String targetStatus) {
        jdbc.sql("""
                UPDATE resource_allocations
                SET status = :status, updated_at = NOW()
                WHERE booking_id = :bid AND status IN ('HELD', 'CONFIRMED')
                """)
                .param("bid", bookingId).param("status", targetStatus).update();
    }

    public List<AllocationDto> listVendorCalendar(UUID vendorId, Instant from, Instant to) {
        return jdbc.sql("""
                SELECT id, resource_id, vendor_id, booking_id, allocation_type, status,
                       is_exclusive, quantity, start_at, end_at, hold_expires_at, notes
                FROM resource_allocations
                WHERE vendor_id = :vid
                  AND status IN ('HELD', 'CONFIRMED', 'BLOCKED')
                  AND start_at < :to AND end_at > :from
                ORDER BY start_at
                """)
                .param("vid", vendorId)
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("to", to.atOffset(ZoneOffset.UTC))
                .query((rs, rn) -> new AllocationDto(
                        rs.getObject("id", UUID.class), rs.getObject("resource_id", UUID.class),
                        rs.getObject("vendor_id", UUID.class), rs.getObject("booking_id", UUID.class),
                        rs.getString("allocation_type"), rs.getString("status"),
                        rs.getBoolean("is_exclusive"), rs.getInt("quantity"),
                        rs.getObject("start_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("end_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("hold_expires_at", OffsetDateTime.class) != null
                                ? rs.getObject("hold_expires_at", OffsetDateTime.class).toInstant() : null,
                        rs.getString("notes")))
                .list();
    }

    @Transactional
    public ResourceDto createResource(AuthUser actor, UUID vendorId, CreateResourceCommand cmd) {
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        UUID id = UUID.randomUUID();
        String attrs = (cmd.attributesJson() == null || cmd.attributesJson().isBlank()) ? "{}" : cmd.attributesJson();
        jdbc.sql("""
                INSERT INTO availability_resources (
                    id, vendor_id, branch_id, category_id, name, resource_type, description,
                    total_capacity, is_exclusive, seating_capacity, dining_capacity,
                    unit_price_paise, pricing_model, setup_buffer_minutes, teardown_buffer_minutes, attributes
                ) VALUES (
                    :id, :vid, :bid, :cid, :name, :rtype, :desc,
                    :cap, :excl, :seat, :dine, :price, :pm, :setup, :teardown, CAST(:attrs AS jsonb)
                )
                """)
                .param("id", id).param("vid", owned).param("bid", cmd.branchId())
                .param("cid", cmd.categoryId()).param("name", cmd.name()).param("rtype", cmd.resourceType())
                .param("desc", cmd.description()).param("cap", cmd.totalCapacity()).param("excl", cmd.exclusive())
                .param("seat", cmd.seatingCapacity()).param("dine", cmd.diningCapacity())
                .param("price", cmd.unitPricePaise()).param("pm", cmd.pricingModel())
                .param("setup", cmd.setupBufferMinutes()).param("teardown", cmd.teardownBufferMinutes())
                .param("attrs", attrs)
                .update();
        return getResource(id);
    }

    @Transactional
    public void confirmFreshness(AuthUser actor, UUID resourceId) {
        ResourceDto res = getResource(resourceId);
        vendorService.requireOwnedVendorId(actor, res.vendorId());
        jdbc.sql("UPDATE availability_resources SET last_confirmed_at = NOW(), updated_at = NOW() WHERE id = :id")
                .param("id", resourceId).update();
    }

    @Transactional
    public int expireOverdueHolds() {
        int expiredAllocs = jdbc.sql("""
                UPDATE resource_allocations
                SET status = 'EXPIRED', updated_at = NOW()
                WHERE status = 'HELD' AND hold_expires_at IS NOT NULL AND hold_expires_at < NOW()
                """).update();
        jdbc.sql("""
                UPDATE bookings
                SET status = 'EXPIRED', updated_at = NOW()
                WHERE status = 'TEMPORARILY_HELD' AND hold_expires_at IS NOT NULL AND hold_expires_at < NOW()
                """).update();
        return expiredAllocs;
    }
}
