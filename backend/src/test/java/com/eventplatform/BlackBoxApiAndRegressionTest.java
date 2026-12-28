package com.eventplatform;

import com.eventplatform.availability.InventoryService;
import com.eventplatform.iam.AuthRateLimitFilter;
import com.eventplatform.quote.EnquiryQuoteService;
import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuthUser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Black-box HTTP API, security regression, boundary validation, rate-limit,
 * emergency switch, trace observability, and deterministic randomized scenario tests.
 * Runs against isolated native PostgreSQL 18 DB (digiutsav_test) when DIGIUTSAV_TEST_DB=true.
 */
@SpringBootTest(properties = {
        "platform.seed.enabled=false",
        "DB_URL=jdbc:postgresql://127.0.0.1:5433/digiutsav_test"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "DIGIUTSAV_TEST_DB", matches = "true")
class BlackBoxApiAndRegressionTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcClient jdbc;
    @Autowired InventoryService inventory;
    @Autowired EnquiryQuoteService quotes;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void publicVsProtectedAllowlistAndRequestTraceHeadersWork() throws Exception {
        // Public endpoints succeed and emit X-Request-Id (generated when omitted, echoed when valid)
        MvcResult r1 = mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andReturn();
        assertFalse(r1.getResponse().getHeader("X-Request-Id").isBlank());

        mockMvc.perform(get("/api/v1/discovery/search")
                        .header("X-Request-Id", "trace_abc12345"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", "trace_abc12345"));

        // Invalid X-Request-Id containing injection chars MUST be replaced with a safe generated traceId
        MvcResult rBad = mockMvc.perform(get("/api/v1/public/cities")
                        .header("X-Request-Id", "bad\r\ninjected"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andReturn();
        String safeTrace = rBad.getResponse().getHeader("X-Request-Id");
        assertTrue(safeTrace.matches("^[a-zA-Z0-9_-]{8,64}$"), "Unsafe trace header must be sanitized");

        // Protected endpoints deny anonymous callers with 401
        mockMvc.perform(post("/api/v1/enquiries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/bookings/hold")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/overview"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void privilegeEscalationRegistrationAttemptIsBlockedAndIdorReturnsForbidden() throws Exception {
        // Register Customer A trying to escalate accountType=ADMIN -> backend must force ROLE_CUSTOMER
        String emailA = "bb-a-" + UUID.randomUUID() + "@test.local";
        String tokenA = registerAndExtractToken(emailA, "Customer Alpha", "StrongPass@123", "ADMIN");

        // Customer A MUST be denied access to admin endpoints
        mockMvc.perform(get("/api/v1/admin/overview")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());

        // Seed minimal approved vendor + hall + booking owned by Customer A
        UUID catHall = jdbc.sql("SELECT id FROM categories WHERE slug = 'function-halls'").query(UUID.class).single();
        UUID ownerId = insertUser("bb-owner-" + UUID.randomUUID() + "@test.local", "Owner", "ROLE_VENDOR");
        UUID vendorId = insertVendor(ownerId, catHall, "BlackBox Venue");
        UUID hallId = insertResource(vendorId, catHall, "Grand Hall", "EXCLUSIVE_VENUE", 1, true);

        Instant start = LocalDate.now().plusDays(75).atTime(10, 0).toInstant(ZoneOffset.UTC);
        Instant end = start.plus(Duration.ofHours(6));
        String holdJson = """
                {
                  "resourceId": "%s",
                  "startAt": "%s",
                  "endAt": "%s",
                  "slotLabel": "MORNING",
                  "requestedQuantity": 1,
                  "guestCount": 100
                }
                """.formatted(hallId, start, end);

        MvcResult holdRes = mockMvc.perform(post("/api/v1/bookings/hold")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(holdJson))
                .andExpect(status().isCreated())
                .andReturn();
        String bookingId = mapper.readTree(holdRes.getResponse().getContentAsString()).path("data").path("id").asText();
        assertFalse(bookingId.isBlank());

        // Register Customer B and attempt cross-user IDOR on Customer A's booking
        String emailB = "bb-b-" + UUID.randomUUID() + "@test.local";
        String tokenB = registerAndExtractToken(emailB, "Customer Beta", "StrongPass@123", "CUSTOMER");

        mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // Owner Customer A can view their own booking
        mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void inputValidationBoundaryAndMissingResourceRegressionChecks() throws Exception {
        // Invalid email and short password -> 400 validation error (no stack trace leaked)
        MvcResult badReg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"fullName\":\"A\",\"password\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andReturn();
        String badBody = badReg.getResponse().getContentAsString();
        assertTrue(badBody.contains("VALIDATION_ERROR"));
        assertFalse(badBody.contains("Exception"));

        // Invalid / missing RSVP token -> 404 (regression for former 500 .singleRow() bug)
        mockMvc.perform(get("/api/v1/events/rsvp/nonexistent-token-xyz"))
                .andExpect(status().isNotFound());

        // Authenticated boundary checks: malformed JSON, negative guest count & end before start
        String token = registerAndExtractToken("bb-val-" + UUID.randomUUID() + "@test.local",
                "Validator User", "StrongPass@123", "CUSTOMER");

        // Malformed JSON payload -> 400 INVALID_REQUEST_BODY (regression for former 500 bug)
        mockMvc.perform(post("/api/v1/enquiries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vendorId\":not-json}"))
                .andExpect(status().isBadRequest());
        UUID catHall = jdbc.sql("SELECT id FROM categories WHERE slug = 'function-halls'").query(UUID.class).single();
        UUID ownerId = insertUser("bb-vowner-" + UUID.randomUUID() + "@test.local", "V Owner", "ROLE_VENDOR");
        UUID vendorId = insertVendor(ownerId, catHall, "Boundary Venue");

        Instant t = Instant.now().plus(Duration.ofDays(80)).truncatedTo(ChronoUnit.MINUTES);
        String negativeGuests = """
                {"vendorId":"%s","eventStartAt":"%s","eventEndAt":"%s","guestCount":-5}
                """.formatted(vendorId, t, t.plus(Duration.ofHours(4)));
        mockMvc.perform(post("/api/v1/enquiries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(negativeGuests))
                .andExpect(status().isBadRequest());

        String endBeforeStart = """
                {"vendorId":"%s","eventStartAt":"%s","eventEndAt":"%s","guestCount":50}
                """.formatted(vendorId, t.plus(Duration.ofHours(4)), t);
        mockMvc.perform(post("/api/v1/enquiries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(endBeforeStart))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emergencyPauseSwitchHaltsNewEnquiriesAndRestoresCleanly() throws Exception {
        String token = registerAndExtractToken("bb-em-" + UUID.randomUUID() + "@test.local",
                "Emergency User", "StrongPass@123", "CUSTOMER");
        UUID catHall = jdbc.sql("SELECT id FROM categories WHERE slug = 'function-halls'").query(UUID.class).single();
        UUID ownerId = insertUser("bb-eowner-" + UUID.randomUUID() + "@test.local", "E Owner", "ROLE_VENDOR");
        UUID vendorId = insertVendor(ownerId, catHall, "Emergency Venue");

        Instant start = Instant.now().plus(Duration.ofDays(90)).truncatedTo(ChronoUnit.MINUTES);
        String payload = """
                {"vendorId":"%s","eventStartAt":"%s","eventEndAt":"%s","guestCount":40,"notes":"Check pause switch"}
                """.formatted(vendorId, start, start.plus(Duration.ofHours(4)));

        try {
            jdbc.sql("UPDATE platform_config SET config_value = 'true' WHERE config_key = 'pause_new_enquiries'").update();
            mockMvc.perform(post("/api/v1/enquiries")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isConflict());
        } finally {
            jdbc.sql("UPDATE platform_config SET config_value = 'false' WHERE config_key = 'pause_new_enquiries'").update();
        }

        // Immediately works again once restored
        mockMvc.perform(post("/api/v1/enquiries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());
    }

    @Test
    void authRateLimiterBlocksBurstBeyondThirtyPerMinute() throws Exception {
        // Test filter instance directly with a dedicated client IP so no shared state hits other tests
        AuthRateLimitFilter filter = new AuthRateLimitFilter();
        int allowed = 0;
        int limited = 0;

        for (int i = 0; i < 35; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("198.51.100.77");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            if (res.getStatus() == 429) limited++;
            else allowed++;
        }
        assertEquals(30, allowed, "Exactly 30 login attempts per minute should pass");
        assertEquals(5, limited, "Attempts 31-35 must return HTTP 429 RATE_LIMITED");
    }

    @Test
    void randomizedMultiUserOperationsPreserveDatabaseInvariants() {
        UUID catHall = jdbc.sql("SELECT id FROM categories WHERE slug = 'function-halls'").query(UUID.class).single();
        UUID catRoom = jdbc.sql("SELECT id FROM categories WHERE slug = 'guest-rooms'").query(UUID.class).single();
        UUID ownerId = insertUser("rnd-owner-" + UUID.randomUUID() + "@test.local", "Random Owner", "ROLE_VENDOR");
        UUID vendorId = insertVendor(ownerId, catHall, "Random Scenario Venue");
        UUID hallId = insertResource(vendorId, catHall, "Main Hall", "EXCLUSIVE_VENUE", 1, true);
        UUID roomId = insertResource(vendorId, catRoom, "Suite Pool", "ROOM_INVENTORY", 6, false);

        AuthUser owner = new AuthUser(ownerId, "owner@rnd.local", "Random Owner", Set.of("ROLE_VENDOR"));
        List<AuthUser> customers = List.of(
                new AuthUser(insertUser("rnd-c1-" + UUID.randomUUID() + "@test.local", "C1", "ROLE_CUSTOMER"), "c1@rnd.local", "C1", Set.of("ROLE_CUSTOMER")),
                new AuthUser(insertUser("rnd-c2-" + UUID.randomUUID() + "@test.local", "C2", "ROLE_CUSTOMER"), "c2@rnd.local", "C2", Set.of("ROLE_CUSTOMER")),
                new AuthUser(insertUser("rnd-c3-" + UUID.randomUUID() + "@test.local", "C3", "ROLE_CUSTOMER"), "c3@rnd.local", "C3", Set.of("ROLE_CUSTOMER"))
        );

        Random rng = new Random(20261228L);
        LocalDate baseDay = LocalDate.now().plusDays(120);

        for (int step = 0; step < 60; step++) {
            AuthUser actor = customers.get(rng.nextInt(customers.size()));
            int dayOffset = rng.nextInt(5);
            Instant start = baseDay.plusDays(dayOffset).atTime(10, 0).toInstant(ZoneOffset.UTC);
            Instant end = start.plus(Duration.ofHours(6));
            int action = rng.nextInt(4);

            try {
                switch (action) {
                    case 0 -> inventory.allocateWithHierarchyLock(hallId, vendorId, null, "ONLINE_HOLD", "HELD",
                            1, start, end, Instant.now().plus(Duration.ofMinutes(15)), "rnd-hall-" + step, actor.userId(), null);
                    case 1 -> inventory.allocateWithHierarchyLock(roomId, vendorId, null, "OFFLINE_BOOKING", "CONFIRMED",
                            1 + rng.nextInt(4), start, end, null, "rnd-room-" + step, ownerId, null);
                    case 2 -> inventory.updateStockSafely(owner, roomId, 2 + rng.nextInt(8), "rnd-stock-" + step, baseDay.plusDays(dayOffset));
                    case 3 -> {
                        var enq = quotes.createEnquiry(actor, "rnd-enq-" + step, null, vendorId, hallId,
                                start, end, "DAY", 0, 50 + rng.nextInt(200), "Random enquiry " + step);
                        quotes.postMessage(actor, enq.id(), "PUBLIC_REPLY", "Random note " + step);
                    }
                    default -> {}
                }
            } catch (AppException expectedBusinessRejection) {
                // Expected conflicts, stock shrink guards, etc. are valid outcomes in randomized chaos testing
            }
        }

        // Invariant 1: ZERO overlapping active exclusive allocations on the hall
        Integer exclusiveOverlaps = jdbc.sql("""
                SELECT COUNT(1) FROM resource_allocations a
                JOIN resource_allocations b
                  ON a.resource_id = b.resource_id AND a.id < b.id
                WHERE a.resource_id = :rid
                  AND a.status IN ('HELD','CONFIRMED') AND b.status IN ('HELD','CONFIRMED')
                  AND a.allocation_range && b.allocation_range
                """).param("rid", hallId).query(Integer.class).single();
        assertEquals(0, exclusiveOverlaps, "Exclusive venue must never have overlapping active allocations");

        // Invariant 2: Total room allocations on any day must never exceed current total_capacity
        Integer capacity = jdbc.sql("SELECT total_capacity FROM availability_resources WHERE id = :rid")
                .param("rid", roomId).query(Integer.class).single();
        Integer maxUsed = jdbc.sql("""
                SELECT COALESCE(MAX(day_sum), 0) FROM (
                    SELECT d::date AS dt, SUM(a.quantity) AS day_sum
                    FROM generate_series(CAST(:d0 AS date), CAST(:d1 AS date), interval '1 day') d
                    JOIN resource_allocations a
                      ON a.resource_id = :rid
                     AND a.status IN ('HELD','CONFIRMED')
                     AND a.allocation_range && tstzrange(d::timestamptz, (d + interval '1 day')::timestamptz, '[)')
                    GROUP BY d::date
                ) sub
                """)
                .param("rid", roomId)
                .param("d0", baseDay)
                .param("d1", baseDay.plusDays(6))
                .query(Integer.class).single();
        assertTrue(maxUsed <= capacity, "Room stock over-allocated: used=" + maxUsed + " > capacity=" + capacity);
    }

    private String registerAndExtractToken(String email, String fullName, String password, String accountType) throws Exception {
        String body = """
                {"email":"%s","fullName":"%s","password":"%s","accountType":"%s"}
                """.formatted(email, fullName, password, accountType);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = mapper.readTree(res.getResponse().getContentAsString());
        return json.path("data").path("accessToken").asText();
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
                """).param("id", id).param("owner", owner).param("slug", "bb-" + id).param("name", name).param("cat", cat).update();
        return id;
    }

    private UUID insertResource(UUID vendor, UUID cat, String name, String type, int cap, boolean excl) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO availability_resources (id, vendor_id, category_id, name, resource_type, total_capacity, is_exclusive)
                VALUES (:id, :v, :c, :n, :t, :cap, :excl)
                """).param("id", id).param("v", vendor).param("c", cat).param("n", name).param("t", type)
                .param("cap", cap).param("excl", excl).update();
        return id;
    }
}
