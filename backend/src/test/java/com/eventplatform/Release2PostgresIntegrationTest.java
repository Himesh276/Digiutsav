package com.eventplatform;

import com.eventplatform.availability.InventoryService;
import com.eventplatform.booking.ReservationWorkflowService;
import com.eventplatform.quote.EnquiryQuoteService;
import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuthUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Isolated native PostgreSQL 18 integration tests (feature 0.08 + Phase 8.05/8.06).
 * Only runs when DIGIUTSAV_TEST_DB=true so normal unit tests stay fast and never touch dev data.
 */
@SpringBootTest(properties = {
        "platform.seed.enabled=false",
        "DB_URL=jdbc:postgresql://127.0.0.1:5433/digiutsav_test"
})
@EnabledIfEnvironmentVariable(named = "DIGIUTSAV_TEST_DB", matches = "true")
class Release2PostgresIntegrationTest {

    @Autowired JdbcClient jdbc;
    @Autowired InventoryService inventory;
    @Autowired EnquiryQuoteService quotes;
    @Autowired ReservationWorkflowService workflow;

    private Fixture createFixture() {
        UUID catHall = jdbc.sql("SELECT id FROM categories WHERE slug = 'function-halls'").query(UUID.class).single();
        UUID catRoom = jdbc.sql("SELECT id FROM categories WHERE slug = 'guest-rooms'").query(UUID.class).single();

        UUID ownerA = insertUser("ownerA-" + UUID.randomUUID() + "@test.local", "Owner A", "ROLE_VENDOR");
        UUID ownerB = insertUser("ownerB-" + UUID.randomUUID() + "@test.local", "Owner B", "ROLE_VENDOR");
        UUID cust1 = insertUser("c1-" + UUID.randomUUID() + "@test.local", "Customer 1", "ROLE_CUSTOMER");
        UUID cust2 = insertUser("c2-" + UUID.randomUUID() + "@test.local", "Customer 2", "ROLE_CUSTOMER");

        UUID vendorA = insertVendor(ownerA, catHall, "Test Venue A");
        UUID vendorB = insertVendor(ownerB, catHall, "Test Venue B");

        UUID hall1 = insertResource(vendorA, catHall, "Hall 1", "EXCLUSIVE_VENUE", 1, true, 0, 30, null);
        UUID hall2 = insertResource(vendorA, catHall, "Hall 2 (Parent)", "EXCLUSIVE_VENUE", 1, true, 0, 0, null);
        UUID partA = insertResource(vendorA, catHall, "Partition A", "EXCLUSIVE_VENUE", 1, true, 0, 0, hall2);
        UUID partB = insertResource(vendorA, catHall, "Partition B", "EXCLUSIVE_VENUE", 1, true, 0, 0, hall2);
        UUID rooms = insertResource(vendorA, catRoom, "Deluxe Rooms", "ROOM_INVENTORY", 10, false, 0, 0, null);

        return new Fixture(
                new AuthUser(ownerA, "a@test", "Owner A", Set.of("ROLE_VENDOR")),
                new AuthUser(ownerB, "b@test", "Owner B", Set.of("ROLE_VENDOR")),
                new AuthUser(cust1, "c1@test", "Customer 1", Set.of("ROLE_CUSTOMER")),
                new AuthUser(cust2, "c2@test", "Customer 2", Set.of("ROLE_CUSTOMER")),
                vendorA, vendorB, hall1, hall2, partA, partB, rooms);
    }

    @Test
    void nightlyRoomStockAndStockGuardWork() {
        Fixture f = createFixture();
        LocalDate n1 = LocalDate.now().plusDays(10);
        LocalDate n2 = n1.plusDays(1);
        LocalDate n3 = n2.plusDays(1);

        // Book 7 of 10 rooms on Night 1 only
        inventory.allocateWithHierarchyLock(
                f.rooms, f.vendorA, null, "OFFLINE_BOOKING", "CONFIRMED", 7,
                n1.atStartOfDay(ZoneOffset.UTC).toInstant(),
                n2.atStartOfDay(ZoneOffset.UTC).toInstant(),
                null, "7 rooms night 1", f.ownerA.userId(), null);

        // Query for 4 rooms across Night 1 & Night 2 -> MUST FAIL (limiting night = n1, free = 3)
        var stay = inventory.checkRoomStay(f.rooms, n1, n3, 4);
        assertFalse(stay.available());
        assertEquals(3, stay.minAvailableAcrossStay());
        assertEquals(n1, stay.limitingNight());
        assertEquals(2, stay.nights());

        // 3A.09: Reducing stock below 7 active commitments MUST FAIL without changing stock
        assertThrows(AppException.class, () ->
                inventory.updateStockSafely(f.ownerA, f.rooms, 5, "Attempt shrink below committed", n1));
        Integer stillTen = jdbc.sql("SELECT total_capacity FROM availability_resources WHERE id = :id")
                .param("id", f.rooms).query(Integer.class).single();
        assertEquals(10, stillTen);
    }

    @Test
    void twentyParallelRequestsProduceExactlyOneWinner() throws Exception {
        Fixture f = createFixture();
        Instant start = Instant.now().plus(Duration.ofDays(20)).truncatedTo(ChronoUnit.MINUTES);
        Instant end = start.plus(Duration.ofHours(6));

        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch gate = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            futures.add(pool.submit(() -> {
                try {
                    gate.await();
                    inventory.allocateWithHierarchyLock(
                            f.hall1, f.vendorA, null, "ONLINE_HOLD", "HELD", 1,
                            start, end, Instant.now().plus(Duration.ofMinutes(15)),
                            "Parallel race", f.cust1.userId(), null);
                    wins.incrementAndGet();
                } catch (AppException e) {
                    if ("RESOURCE_CONFLICT".equals(e.getCode())) conflicts.incrementAndGet();
                    else throw e;
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }
        gate.countDown();
        for (Future<?> fut : futures) fut.get(20, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, wins.get(), "Exactly ONE competing hold may win");
        assertEquals(19, conflicts.get(), "All other 19 competing requests must receive conflict");
    }

    @Test
    void turnaroundBufferAndExpiredHoldReclaimAndPartitionedSpacesWork() {
        Fixture f = createFixture();
        Instant morningStart = LocalDate.now().plusDays(30).atTime(8, 0).toInstant(ZoneOffset.UTC);
        Instant noon = LocalDate.now().plusDays(30).atTime(12, 0).toInstant(ZoneOffset.UTC);

        // 3B.08: 30-minute turnaround after noon blocks 12:15 start, allows 12:30 start!
        inventory.allocateWithHierarchyLock(f.hall1, f.vendorA, null, "OFFLINE_BOOKING", "CONFIRMED", 1,
                morningStart, noon, null, "Morning slot", f.ownerA.userId(), null);
        assertThrows(AppException.class, () ->
                inventory.allocateWithHierarchyLock(f.hall1, f.vendorA, null, "OFFLINE_BOOKING", "CONFIRMED", 1,
                        noon.plus(Duration.ofMinutes(15)), noon.plus(Duration.ofHours(3)), null, "Too soon", f.ownerA.userId(), null));
        assertDoesNotThrow(() ->
                inventory.allocateWithHierarchyLock(f.hall1, f.vendorA, null, "OFFLINE_BOOKING", "CONFIRMED", 1,
                        noon.plus(Duration.ofMinutes(30)), noon.plus(Duration.ofHours(3)), null, "Allowed", f.ownerA.userId(), null));

        // 3A.11: Full-hall parent booking blocks both partitions, leaves unrelated rooms free!
        Instant pStart = LocalDate.now().plusDays(35).atTime(10, 0).toInstant(ZoneOffset.UTC);
        Instant pEnd = pStart.plus(Duration.ofHours(6));
        inventory.allocateWithHierarchyLock(f.hall2, f.vendorA, null, "OFFLINE_BOOKING", "CONFIRMED", 1,
                pStart, pEnd, null, "Whole hall", f.ownerA.userId(), null);
        assertThrows(AppException.class, () ->
                inventory.allocateWithHierarchyLock(f.partA, f.vendorA, null, "OFFLINE_BOOKING", "CONFIRMED", 1,
                        pStart, pEnd, null, "Should fail", f.ownerA.userId(), null));
        assertDoesNotThrow(() ->
                inventory.allocateWithHierarchyLock(f.rooms, f.vendorA, null, "OFFLINE_BOOKING", "CONFIRMED", 2,
                        pStart, pEnd, null, "Rooms unaffected", f.ownerA.userId(), null));

        // 3B.10: Expired hold reclaimed under lock even without background sweep
        Instant eStart = LocalDate.now().plusDays(40).atTime(10, 0).toInstant(ZoneOffset.UTC);
        Instant eEnd = eStart.plus(Duration.ofHours(4));
        inventory.allocateWithHierarchyLock(f.hall1, f.vendorA, null, "ONLINE_HOLD", "HELD", 1,
                eStart, eEnd, Instant.now().minus(Duration.ofMinutes(1)), "Already expired", f.cust1.userId(), null);
        assertDoesNotThrow(() ->
                inventory.allocateWithHierarchyLock(f.hall1, f.vendorA, null, "ONLINE_HOLD", "HELD", 1,
                        eStart, eEnd, Instant.now().plus(Duration.ofMinutes(15)), "Reclaimed!", f.cust2.userId(), null));
    }

    @Test
    void retiredHallAndQuoteWorkflowAndIsolationAndConfirmWork() {
        Fixture f = createFixture();
        Instant start = LocalDate.now().plusDays(50).atTime(10, 0).toInstant(ZoneOffset.UTC);
        Instant end = start.plus(Duration.ofHours(8));

        // 5A.03: Idempotent enquiry
        var enq1 = quotes.createEnquiry(f.cust1, "enq-key-" + UUID.randomUUID(), null, f.vendorA, f.hall1,
                start, end, "FULL_DAY", 3, 250, "Two-night wedding");
        assertEquals("SENT", enq1.status());

        // 5A.05: Internal note hidden from customer
        quotes.postMessage(f.ownerA, enq1.id(), "INTERNAL_NOTE", "VIP discount internal only");
        quotes.postMessage(f.ownerA, enq1.id(), "PUBLIC_REPLY", "Happy to host your event!");
        assertEquals(1, quotes.listMessages(f.cust1, enq1.id()).size());
        assertEquals(2, quotes.listMessages(f.ownerA, enq1.id()).size());

        // 8.05: Cross-tenant isolation
        assertThrows(AppException.class, () -> quotes.getEnquiryForActor(f.cust2, enq1.id()));
        assertThrows(AppException.class, () -> quotes.getEnquiryForActor(f.ownerB, enq1.id()));

        // 5A.06 + 6A.03: 3 rooms x 2 nights = 6 room-night units, integer paise total
        var q1 = quotes.issueQuoteVersion(f.ownerA, enq1.id(), Instant.now().plus(Duration.ofDays(3)),
                "Outside DJ excluded", "50% notice", "Initial offer", List.of(
                        new EnquiryQuoteService.LineItemInput("ROOM_NIGHT", f.rooms, "Deluxe Rooms", 3, 2, 200000L, "PER_NIGHT"),
                        new EnquiryQuoteService.LineItemInput("UNKNOWN_CHARGE", null, "Electricity per unit", 1, 1, null, "ACTUAL")
                ));
        assertEquals(6, q1.lineItems().getFirst().computedUnits());
        assertEquals(1_200_000L, q1.subtotalPaise());
        assertTrue(q1.hasUnknownCharges());

        // 5A.09: Revise supersedes v1
        var q2 = quotes.issueQuoteVersion(f.ownerA, enq1.id(), Instant.now().plus(Duration.ofDays(3)),
                "Outside DJ excluded", "Standard", "Revised", List.of(
                        new EnquiryQuoteService.LineItemInput("HALL_RENT", f.hall1, "Hall 1", 1, 1, 10_000_000L, "PER_DAY")
                ));
        assertEquals("SUPERSEDED", quotes.getQuote(f.cust1, q1.id()).status());
        assertThrows(AppException.class, () -> quotes.acceptQuoteAndHold(f.cust1, q1.id(), "try-old-" + UUID.randomUUID()));

        // 5B.03: Idempotent accept & hold
        String holdKey = "hold-" + UUID.randomUUID();
        var h1 = quotes.acceptQuoteAndHold(f.cust1, q2.id(), holdKey);
        UUID bookingId = (UUID) h1.get("bookingId");
        var h2 = quotes.acceptQuoteAndHold(f.cust1, q2.id(), holdKey);
        assertEquals(h1.get("bookingReference"), h2.get("booking_reference") != null ? h2.get("booking_reference") : h2.get("bookingReference"));

        // 5B.07: Vendor B cannot confirm Vendor A's booking; Owner A confirms once; second confirm fails!
        assertThrows(AppException.class, () -> workflow.confirmByVendor(f.ownerB, bookingId, "hack"));
        assertEquals("CONFIRMED", workflow.confirmByVendor(f.ownerA, bookingId, "Approved").get("status"));
        assertThrows(AppException.class, () -> workflow.confirmByVendor(f.ownerA, bookingId, "double"));

        // 3B.06: Idempotent double-cancel releases stock only once
        var c1 = workflow.cancelIdempotently(f.ownerA, bookingId, "Customer requested");
        assertEquals(1, c1.get("releasedAllocations"));
        var c2 = workflow.cancelIdempotently(f.ownerA, bookingId, "Duplicate click");
        assertEquals(0, c2.get("releasedAllocations"));

        // 3A.10: Retired hall rejects new hold
        inventory.setLifecycleStatus(f.ownerA, f.hall1, "RETIRED");
        assertThrows(AppException.class, () ->
                inventory.allocateWithHierarchyLock(f.hall1, f.vendorA, null, "ONLINE_HOLD", "HELD", 1,
                        start.plus(Duration.ofDays(2)), end.plus(Duration.ofDays(2)),
                        Instant.now().plus(Duration.ofMinutes(15)), "After retire", f.cust1.userId(), null));
    }

    private UUID insertUser(String email, String name, String role) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO users (id, email, full_name, status) VALUES (:id, :e, :n, 'ACTIVE')")
                .param("id", id).param("e", email).param("n", name).update();
        jdbc.sql("INSERT INTO user_roles (user_id, role) VALUES (:id, :r)").param("id", id).param("r", role).update();
        return id;
    }

    private UUID insertVendor(UUID owner, UUID cat, String name) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vendors (id, owner_user_id, slug, business_name, primary_category_id, city, verification_status, is_published)
                VALUES (:id, :owner, :slug, :name, :cat, 'Hyderabad', 'APPROVED', TRUE)
                """).param("id", id).param("owner", owner).param("slug", "t-" + id).param("name", name).param("cat", cat).update();
        return id;
    }

    private UUID insertResource(UUID vendor, UUID cat, String name, String type, int cap, boolean excl, int setup, int teardown, UUID parent) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO availability_resources (id, vendor_id, category_id, name, resource_type, total_capacity, is_exclusive, setup_buffer_minutes, teardown_buffer_minutes, parent_resource_id)
                VALUES (:id, :v, :c, :n, :t, :cap, :excl, :s, :td, :p)
                """).param("id", id).param("v", vendor).param("c", cat).param("n", name).param("t", type)
                .param("cap", cap).param("excl", excl).param("s", setup).param("td", teardown).param("p", parent).update();
        return id;
    }

    private record Fixture(AuthUser ownerA, AuthUser ownerB, AuthUser cust1, AuthUser cust2,
                           UUID vendorA, UUID vendorB, UUID hall1, UUID hall2, UUID partA, UUID partB, UUID rooms) {}
}
