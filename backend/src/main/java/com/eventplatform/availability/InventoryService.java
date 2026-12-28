package com.eventplatform.availability;

import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuthUser;
import com.eventplatform.shared.PlatformConfigService;
import com.eventplatform.vendor.VendorService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Release 2 authoritative inventory engine covering Phases 3A & 3B:
 * - Nightly room stock calculation (checkout excluded, limiting night reported)
 * - Hall layouts (single-layout seated capacity filtering)
 * - Shared / partitioned physical spaces locked in sorted UUID order (deadlock-free)
 * - Lazy expired hold clearing under lock (works even if sweep job is paused)
 * - Atomic stock updates with demand validation & revision history
 * - Separate last_verified_at & per-resource revision counter
 * - Privacy-safe public availability projection (zero customer contact leakage)
 */
@Service
public class InventoryService {

    private final JdbcClient jdbc;
    private final VendorService vendorService;
    private final PlatformConfigService configService;

    public InventoryService(JdbcClient jdbc, VendorService vendorService, PlatformConfigService configService) {
        this.jdbc = jdbc;
        this.vendorService = vendorService;
        this.configService = configService;
    }

    public record NightStockRow(LocalDate night, int totalStock, int committed, int freeUnits) {}

    public record StayAvailabilityResult(
            UUID resourceId,
            String resourceName,
            LocalDate checkIn,
            LocalDate checkOut,
            int nights,
            int requestedRooms,
            int minAvailableAcrossStay,
            LocalDate limitingNight,
            boolean available,
            boolean staleCalendar,
            Instant lastVerifiedAt,
            long revision,
            List<NightStockRow> nightlyBreakdown
    ) {}

    public record ResourceLayoutDto(
            UUID id, UUID resourceId, String name, String style,
            int seatedCapacity, int standingCapacity, boolean accessible, boolean active
    ) {}

    public record PublicSlotProjection(
            Instant startAt, Instant endAt, String status, int quantity, Instant holdExpiresAt
    ) {}

    public record PublicResourceProjection(
            UUID resourceId, String name, String resourceType, boolean exclusive,
            int totalCapacity, String lifecycleStatus, boolean staleCalendar,
            Instant lastVerifiedAt, long revision, List<PublicSlotProjection> occupiedSlots
    ) {}

    /**
     * 3A.06: Nightly room availability across [checkIn, checkOut) excluding checkout night.
     */
    public StayAvailabilityResult checkRoomStay(UUID resourceId, LocalDate checkIn, LocalDate checkOut, int requestedRooms) {
        if (!checkOut.isAfter(checkIn)) {
            throw AppException.badRequest("INVALID_STAY", "Check-out date must be after check-in date.");
        }
        if (requestedRooms < 1) {
            throw AppException.badRequest("INVALID_QUANTITY", "Requested room count must be at least 1.");
        }

        var res = jdbc.sql("""
                SELECT id, name, total_capacity, lifecycle_status, last_verified_at, revision
                FROM availability_resources WHERE id = :id
                """)
                .param("id", resourceId)
                .query((rs, rn) -> new ResourceMeta(
                        rs.getObject("id", UUID.class),
                        rs.getString("name"),
                        rs.getInt("total_capacity"),
                        rs.getString("lifecycle_status"),
                        rs.getObject("last_verified_at", OffsetDateTime.class).toInstant(),
                        rs.getLong("revision")))
                .optional()
                .orElseThrow(() -> AppException.notFound("Resource"));

        if (!"ACTIVE".equals(res.lifecycleStatus())) {
            throw AppException.conflict("RESOURCE_RETIRED", "This resource is not currently active for reservations.");
        }

        int staleHours = configService.getInt("stale_calendar_hours", 72);
        boolean stale = res.lastVerifiedAt().isBefore(Instant.now().minus(staleHours, ChronoUnit.HOURS));

        // Batch read active allocations across the entire stay window (excluding already-expired holds!)
        Instant windowStart = checkIn.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant windowEnd = checkOut.atStartOfDay(ZoneOffset.UTC).toInstant();
        var activeAllocs = jdbc.sql("""
                SELECT start_at, end_at, quantity
                FROM resource_allocations
                WHERE resource_id = :rid
                  AND status IN ('HELD', 'CONFIRMED', 'BLOCKED')
                  AND (status <> 'HELD' OR hold_expires_at IS NULL OR hold_expires_at > NOW())
                  AND start_at < :winEnd AND end_at > :winStart
                """)
                .param("rid", resourceId)
                .param("winStart", windowStart.atOffset(ZoneOffset.UTC))
                .param("winEnd", windowEnd.atOffset(ZoneOffset.UTC))
                .query((rs, rn) -> new AllocSpan(
                        rs.getObject("start_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("end_at", OffsetDateTime.class).toInstant(),
                        rs.getInt("quantity")))
                .list();

        List<NightStockRow> rows = new ArrayList<>();
        int minFree = Integer.MAX_VALUE;
        LocalDate limitingNight = checkIn;
        for (LocalDate d = checkIn; d.isBefore(checkOut); d = d.plusDays(1)) {
            Instant nStart = d.atStartOfDay(ZoneOffset.UTC).toInstant();
            Instant nEnd = d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            int committed = 0;
            for (AllocSpan a : activeAllocs) {
                if (a.startAt().isBefore(nEnd) && a.endAt().isAfter(nStart)) {
                    committed += a.quantity();
                }
            }
            int free = Math.max(0, res.totalCapacity() - committed);
            rows.add(new NightStockRow(d, res.totalCapacity(), committed, free));
            if (free < minFree) {
                minFree = free;
                limitingNight = d;
            }
        }
        int effectiveMin = rows.isEmpty() ? 0 : minFree;
        return new StayAvailabilityResult(
                res.id(), res.name(), checkIn, checkOut, rows.size(),
                requestedRooms, effectiveMin, limitingNight,
                effectiveMin >= requestedRooms, stale, res.lastVerifiedAt(), res.revision(), rows);
    }

    /**
     * 3A.09: Safe stock correction with lock, active-demand check, and revision audit.
     */
    @Transactional
    public int updateStockSafely(AuthUser actor, UUID resourceId, int newStock, String reason, LocalDate effectiveDate) {
        if (newStock < 0) {
            throw AppException.badRequest("INVALID_STOCK", "Stock cannot be negative.");
        }
        var res = jdbc.sql("""
                SELECT vendor_id, total_capacity FROM availability_resources WHERE id = :id FOR UPDATE
                """)
                .param("id", resourceId)
                .query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Resource"));

        UUID vendorId = (UUID) res.get("vendor_id");
        vendorService.requireOwnedVendorId(actor, vendorId);
        int prevStock = ((Number) res.get("total_capacity")).intValue();

        // Check peak overlapping committed demand from today onward
        Integer peakDemand = jdbc.sql("""
                WITH active AS (
                    SELECT start_at, end_at, quantity
                    FROM resource_allocations
                    WHERE resource_id = :rid
                      AND status IN ('HELD', 'CONFIRMED', 'BLOCKED')
                      AND (status <> 'HELD' OR hold_expires_at IS NULL OR hold_expires_at > NOW())
                      AND end_at > NOW()
                )
                SELECT COALESCE(MAX(total_qty), 0) FROM (
                    SELECT SUM(b.quantity) AS total_qty
                    FROM active a
                    JOIN active b ON b.start_at < a.end_at AND b.end_at > a.start_at
                    GROUP BY a.start_at
                ) peaks
                """)
                .param("rid", resourceId)
                .query(Integer.class)
                .single();

        int demand = peakDemand == null ? 0 : peakDemand;
        if (newStock < demand) {
            throw AppException.conflict("STOCK_BELOW_COMMITMENTS",
                    "Cannot reduce stock to " + newStock + " because " + demand + " unit(s) are already committed.");
        }

        jdbc.sql("UPDATE availability_resources SET total_capacity = :stock, revision = revision + 1, updated_at = NOW() WHERE id = :id")
                .param("stock", newStock).param("id", resourceId).update();

        jdbc.sql("""
                INSERT INTO resource_stock_revisions (resource_id, previous_stock, new_stock, reason, effective_date, changed_by)
                VALUES (:rid, :prev, :next, :reason, :eff, :by)
                """)
                .param("rid", resourceId).param("prev", prevStock).param("next", newStock)
                .param("reason", reason).param("eff", effectiveDate).param("by", actor.userId()).update();

        return newStock;
    }

    /**
     * 3A.10: Lifecycle change (ACTIVE / INACTIVE / RETIRED) preserving historical bookings.
     */
    @Transactional
    public void setLifecycleStatus(AuthUser actor, UUID resourceId, String status) {
        if (!List.of("ACTIVE", "INACTIVE", "RETIRED").contains(status)) {
            throw AppException.badRequest("INVALID_LIFECYCLE", "Status must be ACTIVE, INACTIVE, or RETIRED.");
        }
        UUID vendorId = jdbc.sql("SELECT vendor_id FROM availability_resources WHERE id = :id")
                .param("id", resourceId).query(UUID.class).optional()
                .orElseThrow(() -> AppException.notFound("Resource"));
        vendorService.requireOwnedVendorId(actor, vendorId);

        jdbc.sql("""
                UPDATE availability_resources
                SET lifecycle_status = :st,
                    active = (:st = 'ACTIVE'),
                    retired_after = CASE WHEN :st = 'RETIRED' THEN NOW() ELSE NULL END,
                    revision = revision + 1,
                    updated_at = NOW()
                WHERE id = :id
                """)
                .param("st", status).param("id", resourceId).update();
    }

    /**
     * 3A.11 + 3B.09 + 3B.10:
     * Locks resource + any linked parent/partition resources in SORTED UUID order,
     * lazily clears expired holds under lock, checks lifecycle & buffers, and allocates atomically.
     */
    @Transactional
    public List<UUID> allocateWithHierarchyLock(
            UUID primaryResourceId, UUID vendorId, UUID bookingId,
            String allocationType, String status, int quantity,
            Instant startAt, Instant endAt, Instant holdExpiresAt,
            String notes, UUID actorId, UUID excludeBookingId
    ) {
        if (!endAt.isAfter(startAt)) {
            throw AppException.badRequest("INVALID_RANGE", "End time must be after start time.");
        }
        // Discover parent & child partitions so whole-hall booking blocks partitions and vice versa
        Set<UUID> targetIds = new TreeSet<>();
        targetIds.add(primaryResourceId);

        UUID parentId = jdbc.sql("SELECT parent_resource_id FROM availability_resources WHERE id = :id")
                .param("id", primaryResourceId).query(UUID.class).optional().orElse(null);
        if (parentId != null) {
            targetIds.add(parentId);
        }
        List<UUID> children = jdbc.sql("SELECT id FROM availability_resources WHERE parent_resource_id = :id")
                .param("id", primaryResourceId).query(UUID.class).list();
        targetIds.addAll(children);

        // Lock ALL affected resource rows in ascending UUID order (deadlock-free!)
        Map<UUID, LockRow> locked = new LinkedHashMap<>();
        for (UUID rid : targetIds) {
            LockRow row = jdbc.sql("""
                    SELECT id, vendor_id, name, total_capacity, is_exclusive, lifecycle_status,
                           setup_buffer_minutes, teardown_buffer_minutes
                    FROM availability_resources
                    WHERE id = :rid
                    FOR UPDATE
                    """)
                    .param("rid", rid)
                    .query((rs, rn) -> new LockRow(
                            rs.getObject("id", UUID.class),
                            rs.getObject("vendor_id", UUID.class),
                            rs.getString("name"),
                            rs.getInt("total_capacity"),
                            rs.getBoolean("is_exclusive"),
                            rs.getString("lifecycle_status"),
                            rs.getInt("setup_buffer_minutes"),
                            rs.getInt("teardown_buffer_minutes")))
                    .optional()
                    .orElseThrow(() -> AppException.notFound("Resource"));
            locked.put(rid, row);
        }

        // Reject retired/inactive primary resource immediately
        LockRow primary = locked.get(primaryResourceId);
        if (!"ACTIVE".equals(primary.lifecycleStatus())) {
            throw AppException.conflict("RESOURCE_RETIRED",
                    primary.name() + " is not accepting new reservations (" + primary.lifecycleStatus() + ").");
        }

        // 3B.10: Lazily expire overdue holds under lock (safe even when background sweep is paused!)
        for (UUID rid : targetIds) {
            jdbc.sql("""
                    UPDATE resource_allocations
                    SET status = 'EXPIRED', updated_at = NOW()
                    WHERE resource_id = :rid AND status = 'HELD'
                      AND hold_expires_at IS NOT NULL AND hold_expires_at <= NOW()
                    """)
                    .param("rid", rid).update();
        }

        // Validate every affected resource before inserting ANY allocation (all-or-nothing!)
        for (LockRow row : locked.values()) {
            Instant effStart = row.exclusive() ? startAt.minus(row.setupMinutes(), ChronoUnit.MINUTES) : startAt;
            Instant effEnd = row.exclusive() ? endAt.plus(row.teardownMinutes(), ChronoUnit.MINUTES) : endAt;

            Integer used = jdbc.sql("""
                    SELECT COALESCE(SUM(quantity), 0)
                    FROM resource_allocations
                    WHERE resource_id = :rid
                      AND status IN ('HELD', 'CONFIRMED', 'BLOCKED')
                      AND (CAST(:exclBid AS uuid) IS NULL OR booking_id IS DISTINCT FROM CAST(:exclBid AS uuid))
                      AND allocation_range && tstzrange(CAST(:effStart AS timestamptz), CAST(:effEnd AS timestamptz), '[)')
                    """)
                    .param("rid", row.id())
                    .param("exclBid", excludeBookingId)
                    .param("effStart", effStart.atOffset(ZoneOffset.UTC))
                    .param("effEnd", effEnd.atOffset(ZoneOffset.UTC))
                    .query(Integer.class)
                    .single();

            int committed = used == null ? 0 : used;
            int needed = row.id().equals(primaryResourceId) ? quantity : 1;
            if (row.exclusive() && committed > 0) {
                throw AppException.conflict("RESOURCE_CONFLICT",
                        row.name() + " is already reserved, held, or blocked during the selected window (including turnaround buffer).");
            }
            if (!row.exclusive() && committed + needed > row.totalCapacity()) {
                throw AppException.conflict("INSUFFICIENT_CAPACITY",
                        "Only " + Math.max(0, row.totalCapacity() - committed) + " unit(s) remain for " + row.name() + ".");
            }
        }

        // All checks passed — insert allocations and bump per-resource revision counters
        List<UUID> createdIds = new ArrayList<>();
        for (LockRow row : locked.values()) {
            Instant effStart = row.exclusive() ? startAt.minus(row.setupMinutes(), ChronoUnit.MINUTES) : startAt;
            Instant effEnd = row.exclusive() ? endAt.plus(row.teardownMinutes(), ChronoUnit.MINUTES) : endAt;
            int qty = row.id().equals(primaryResourceId) ? quantity : 1;
            UUID allocId = UUID.randomUUID();
            jdbc.sql("""
                    INSERT INTO resource_allocations (
                        id, resource_id, vendor_id, booking_id, allocation_type, status,
                        is_exclusive, quantity, start_at, end_at, requested_start_at, requested_end_at,
                        allocation_range, hold_expires_at, notes, created_by
                    ) VALUES (
                        :id, :rid, :vid, :bid, :type, :status,
                        :excl, :qty, :startAt, :endAt, :startAt, :endAt,
                        tstzrange(:effStart, :effEnd, '[)'), :holdExp, :notes, :actor
                    )
                    """)
                    .param("id", allocId).param("rid", row.id()).param("vid", row.vendorId())
                    .param("bid", bookingId).param("type", allocationType).param("status", status)
                    .param("excl", row.exclusive()).param("qty", qty)
                    .param("startAt", startAt.atOffset(ZoneOffset.UTC)).param("endAt", endAt.atOffset(ZoneOffset.UTC))
                    .param("effStart", effStart.atOffset(ZoneOffset.UTC)).param("effEnd", effEnd.atOffset(ZoneOffset.UTC))
                    .param("holdExp", holdExpiresAt != null ? holdExpiresAt.atOffset(ZoneOffset.UTC) : null)
                    .param("notes", notes).param("actor", actorId)
                    .update();
            jdbc.sql("UPDATE availability_resources SET revision = revision + 1, updated_at = NOW() WHERE id = :rid")
                    .param("rid", row.id()).update();
            createdIds.add(allocId);
        }
        return createdIds;
    }

    /**
     * 3B.07: Privacy-safe public availability projection (ZERO customer names/contacts/staff notes).
     */
    public PublicResourceProjection getPublicProjection(UUID resourceId, Instant from, Instant to) {
        int staleHours = configService.getInt("stale_calendar_hours", 72);
        var res = jdbc.sql("""
                SELECT id, name, resource_type, is_exclusive, total_capacity, lifecycle_status,
                       last_verified_at, revision
                FROM availability_resources WHERE id = :id
                """)
                .param("id", resourceId)
                .query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Resource"));

        Instant verifiedAt = toInstant(res.get("last_verified_at"));
        boolean stale = verifiedAt.isBefore(Instant.now().minus(staleHours, ChronoUnit.HOURS));

        List<PublicSlotProjection> slots = jdbc.sql("""
                SELECT start_at, end_at, status, quantity, hold_expires_at
                FROM resource_allocations
                WHERE resource_id = :rid
                  AND status IN ('HELD', 'CONFIRMED', 'BLOCKED')
                  AND (status <> 'HELD' OR hold_expires_at IS NULL OR hold_expires_at > NOW())
                  AND start_at < :to AND end_at > :from
                ORDER BY start_at ASC
                """)
                .param("rid", resourceId)
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("to", to.atOffset(ZoneOffset.UTC))
                .query((rs, rn) -> new PublicSlotProjection(
                        rs.getObject("start_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("end_at", OffsetDateTime.class).toInstant(),
                        rs.getString("status"),
                        rs.getInt("quantity"),
                        rs.getObject("hold_expires_at", OffsetDateTime.class) != null
                                ? rs.getObject("hold_expires_at", OffsetDateTime.class).toInstant() : null))
                .list();

        return new PublicResourceProjection(
                (UUID) res.get("id"),
                (String) res.get("name"),
                (String) res.get("resource_type"),
                Boolean.TRUE.equals(res.get("is_exclusive")),
                ((Number) res.get("total_capacity")).intValue(),
                (String) res.get("lifecycle_status"),
                stale, verifiedAt,
                ((Number) res.get("revision")).longValue(),
                slots);
    }

    @Transactional
    public void verifyCalendarNow(AuthUser actor, UUID resourceId) {
        UUID vendorId = jdbc.sql("SELECT vendor_id FROM availability_resources WHERE id = :id")
                .param("id", resourceId).query(UUID.class).optional()
                .orElseThrow(() -> AppException.notFound("Resource"));
        vendorService.requireOwnedVendorId(actor, vendorId);
        jdbc.sql("UPDATE availability_resources SET last_verified_at = NOW(), last_confirmed_at = NOW(), revision = revision + 1 WHERE id = :id")
                .param("id", resourceId).update();
    }

    public List<ResourceLayoutDto> listLayouts(UUID resourceId) {
        return jdbc.sql("""
                SELECT id, resource_id, name, style, seated_capacity, standing_capacity, accessible, active
                FROM resource_layouts WHERE resource_id = :rid AND active = TRUE ORDER BY seated_capacity DESC
                """)
                .param("rid", resourceId)
                .query((rs, rn) -> new ResourceLayoutDto(
                        rs.getObject("id", UUID.class), rs.getObject("resource_id", UUID.class),
                        rs.getString("name"), rs.getString("style"),
                        rs.getInt("seated_capacity"), rs.getInt("standing_capacity"),
                        rs.getBoolean("accessible"), rs.getBoolean("active")))
                .list();
    }

    @Transactional
    public ResourceLayoutDto addLayout(AuthUser actor, UUID resourceId, String name, String style,
                                       int seated, int standing, boolean accessible) {
        UUID vendorId = jdbc.sql("SELECT vendor_id FROM availability_resources WHERE id = :id")
                .param("id", resourceId).query(UUID.class).optional()
                .orElseThrow(() -> AppException.notFound("Resource"));
        vendorService.requireOwnedVendorId(actor, vendorId);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO resource_layouts (id, resource_id, name, style, seated_capacity, standing_capacity, accessible)
                VALUES (:id, :rid, :name, :style, :seat, :stand, :acc)
                """)
                .param("id", id).param("rid", resourceId).param("name", name)
                .param("style", style.toUpperCase()).param("seat", seated).param("stand", standing).param("acc", accessible)
                .update();
        return new ResourceLayoutDto(id, resourceId, name, style.toUpperCase(), seated, standing, accessible, true);
    }

    @Transactional
    public void linkParentPartition(AuthUser actor, UUID childResourceId, UUID parentResourceId) {
        if (childResourceId.equals(parentResourceId)) {
            throw AppException.badRequest("INVALID_PARENT", "A resource cannot be its own parent.");
        }
        UUID childVendor = jdbc.sql("SELECT vendor_id FROM availability_resources WHERE id = :id")
                .param("id", childResourceId).query(UUID.class).optional()
                .orElseThrow(() -> AppException.notFound("Child resource"));
        UUID parentVendor = jdbc.sql("SELECT vendor_id FROM availability_resources WHERE id = :id")
                .param("id", parentResourceId).query(UUID.class).optional()
                .orElseThrow(() -> AppException.notFound("Parent resource"));
        if (!childVendor.equals(parentVendor)) {
            throw AppException.forbidden("Partitioned spaces must belong to the same vendor.");
        }
        vendorService.requireOwnedVendorId(actor, childVendor);
        jdbc.sql("UPDATE availability_resources SET parent_resource_id = :pid, revision = revision + 1 WHERE id = :cid")
                .param("pid", parentResourceId).param("cid", childResourceId).update();
    }

    private Instant toInstant(Object val) {
        if (val instanceof Instant i) return i;
        if (val instanceof OffsetDateTime o) return o.toInstant();
        if (val instanceof java.sql.Timestamp t) return t.toInstant();
        throw new IllegalStateException("Unsupported timestamp type: " + (val == null ? "null" : val.getClass()));
    }

    private record ResourceMeta(UUID id, String name, int totalCapacity, String lifecycleStatus, Instant lastVerifiedAt, long revision) {}
    private record AllocSpan(Instant startAt, Instant endAt, int quantity) {}
    private record LockRow(UUID id, UUID vendorId, String name, int totalCapacity, boolean exclusive, String lifecycleStatus, int setupMinutes, int teardownMinutes) {}
}
