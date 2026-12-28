package com.eventplatform.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Idempotent demo data seeder. Creates clearly labelled DEMO vendors, resources, packages,
 * events, and accounts using real Argon2id password hashes so local exploration works immediately.
 * Disable in production with SEED_DEMO_DATA=false.
 */
@Component
@ConditionalOnProperty(name = "platform.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(JdbcClient jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Integer existingVendors = jdbc.sql("SELECT COUNT(1) FROM vendors").query(Integer.class).single();
        if (existingVendors != null && existingVendors > 0) {
            return;
        }
        log.info("Seeding realistic DEMO marketplace data...");

        UUID customerId = seedUser("customer@demo.utsavsetu.example", "Priya Reddy (Demo)", "+919800000001", "Demo@1234", "ROLE_CUSTOMER");
        UUID vendorOwnerId = seedUser("vendor@demo.utsavsetu.example", "Arjun Nair (Demo Vendor)", "+919800000002", "Demo@1234", "ROLE_VENDOR");
        UUID plannerId = seedUser("planner@demo.utsavsetu.example", "Meera Kapoor (Demo Planner)", "+919800000003", "Demo@1234", "ROLE_PLANNER");
        seedUser("admin@demo.utsavsetu.example", "Platform Admin (Demo)", "+919800000004", "Admin@1234", "ROLE_ADMIN");

        // 1. Grand Convention Hall — Hyderabad (multiple independent halls)
        UUID v1 = seedVendor(vendorOwnerId, "royal-mandapam-hyderabad", "Royal Mandapam Conventions [DEMO]",
                "Three grand AC halls with lawn, dining & bridal suites",
                "Premier wedding & conference destination in Jubilee Hills featuring independent acoustic halls, 400-car parking, and flexible catering policies.",
                "function-halls", "Hyderabad", "Telangana", "Road No 36, Jubilee Hills",
                12500000L, 1800,
                "[\"Air Conditioned\",\"400-Car Parking\",\"Bridal Suites\",\"Valet Service\",\"Power Backup\",\"Outside Catering Allowed\"]",
                "https://images.unsplash.com/photo-1519167758481-83f550bb49b3?auto=format&fit=crop&w=1200&q=80");
        seedResource(v1, "function-halls", "Grand Lotus Hall", "EXCLUSIVE_VENUE", 1, true, 1200, 600, 12500000L, "PER_SLOT", 120, 120);
        seedResource(v1, "function-halls", "Emerald Courtyard Hall", "EXCLUSIVE_VENUE", 1, true, 550, 300, 7500000L, "PER_SLOT", 90, 90);
        seedResource(v1, "guest-rooms", "Executive Bridal Suite", "ROOM_INVENTORY", 8, false, 24, 0, 650000L, "PER_NIGHT", 0, 0);
        seedPackage(v1, "function-halls", "Full-Day Royal Wedding Slot", "PER_DAY", 19500000L, 500, 1200, 14, "[\"Grand Lotus Hall\",\"Bridal Suite\",\"Valet\",\"Stage Lighting Base\"]", true);
        seedPackage(v1, "function-halls", "Evening Reception Slot", "PER_SLOT", 12500000L, 300, 800, 6, "[\"Emerald Courtyard\",\"AC & Backup\",\"Sound Readiness\"]", false);
        seedActiveAd(v1, "Wedding Season Highlight — Hyderabad", "WEEKLY_BOOST", "Hyderabad", "function-halls", 49900L);

        // 2. Catering — Hyderabad
        UUID v2 = seedVendor(vendorOwnerId, "dakshin-feast-catering", "Dakshin Feast & Royal Kitchen [DEMO]",
                "Authentic Telugu wedding banana-leaf feasts & live counters",
                "Dedicated kitchen teams handling up to 2,500 guests simultaneously across weddings, receptions, and corporate galas.",
                "catering", "Hyderabad", "Telangana", "Banjara Hills",
                55000L, 2500,
                "[\"Telugu Traditional\",\"North Indian\",\"Live Chaat Counter\",\"Pure Veg Kitchen\",\"Uniformed Service Staff\"]",
                "https://images.unsplash.com/photo-1555244162-803834f70033?auto=format&fit=crop&w=1200&q=80");
        seedResource(v2, "catering", "Guest Serving Capacity", "CAPACITY_SERVICE", 2500, false, 2500, 2500, 55000L, "PER_PLATE", 60, 60);
        seedPackage(v2, "catering", "Classic Telugu Muhurtham Feast", "PER_PLATE", 55000L, 150, 2500, 5, "[\"28 Traditional Items\",\"Banana Leaf Service\",\"Sweets Live Counter\"]", true);
        seedPackage(v2, "catering", "Grand Multi-Cuisine Reception", "PER_PLATE", 85000L, 200, 2000, 6, "[\"6 Live Counters\",\"Mocktail Bar\",\"Dessert Lounge\"]", false);

        // 3. Photography — Vijayawada
        UUID v3 = seedVendor(vendorOwnerId, "atelier-frames-photography", "Atelier Frames Cinema [DEMO]",
                "Candid wedding storytelling, 4K films & drone coverage",
                "Three independent photography crews ensuring zero overlap and guaranteed senior lead photographers per celebration.",
                "photography", "Vijayawada", "Andhra Pradesh", "Benz Circle",
                6500000L, 1000,
                "[\"Candid Photography\",\"Cinematic 4K Film\",\"Licensed Drone Crew\",\"Same-Day Edits\",\"Hardbound Albums\"]",
                "https://images.unsplash.com/photo-1537633552985-df8429e8048b?auto=format&fit=crop&w=1200&q=80");
        seedResource(v3, "photography", "Lead Crew A (Candid + Cinema)", "TEAM_CREW", 1, true, 0, 0, 6500000L, "PER_DAY", 60, 60);
        seedResource(v3, "photography", "Lead Crew B (Traditional + Drone)", "TEAM_CREW", 1, true, 0, 0, 4800000L, "PER_DAY", 60, 60);
        seedPackage(v3, "photography", "Two-Day Wedding Complete", "PER_EVENT", 12500000L, 100, 1500, 24, "[\"2 Photographers\",\"2 Cinematographers\",\"Drone\",\"40-Sheet Album\"]", true);

        // 4. Banquet Hall — Vijayawada
        UUID v4 = seedVendor(vendorOwnerId, "pearl-grand-banquets", "Pearl Grand Banquets [DEMO]",
                "Boutique AC banquet suites for engagements & birthdays",
                "Modern pillar-less banquet hall in the heart of Vijayawada with in-house decor partnerships and rooftop lawn.",
                "banquet-halls", "Vijayawada", "Andhra Pradesh", "MG Road",
                8000000L, 600,
                "[\"Pillar-less Hall\",\"Rooftop Terrace\",\"LED Stage Wall\",\"Wheelchair Accessible\",\"Valet Parking\"]",
                "https://images.unsplash.com/photo-1464366400600-7168b8af9bc3?auto=format&fit=crop&w=1200&q=80");
        seedResource(v4, "banquet-halls", "Pearl Sapphire Hall", "EXCLUSIVE_VENUE", 1, true, 450, 280, 8000000L, "PER_SLOT", 90, 90);
        seedPackage(v4, "banquet-halls", "Engagement Celebration Pack", "PER_SLOT", 8500000L, 150, 450, 6, "[\"Hall\",\"Basic Stage Backdrop\",\"AC & Sound\"]", true);

        // 5. Tent House & Rental Inventory — Hyderabad
        UUID v5 = seedVendor(vendorOwnerId, "shri-ganesh-tent-rentals", "Shri Ganesh Tent & Event Rentals [DEMO]",
                "German hangers, banquet chairs, staging & power backup",
                "Real-time quantity inventory for weddings, outdoor festivals, college events, and corporate conferences.",
                "tent-houses", "Hyderabad", "Telangana", "Kukatpally",
                12000L, 3000,
                "[\"2000 Banquet Chairs\",\"Waterproof Shamiyanas\",\"Modular Stages\",\"Silent Generators\",\"Setup Crew Included\"]",
                "https://images.unsplash.com/photo-1478146896981-b80fe463b330?auto=format&fit=crop&w=1200&q=80");
        seedResource(v5, "tent-houses", "Tiffany Banquet Chairs", "RENTAL_INVENTORY", 2000, false, 2000, 0, 12000L, "PER_UNIT_DAY", 0, 0);
        seedResource(v5, "generators", "125kVA Silent Generator", "RENTAL_INVENTORY", 4, false, 0, 0, 1500000L, "PER_DAY", 0, 0);

        // 6. Decorations & Florals — Visakhapatnam
        UUID v6 = seedVendor(vendorOwnerId, "coastal-blooms-decor", "Coastal Blooms & Stagecraft [DEMO]",
                "Bespoke mandap design, fresh florals & themed lighting",
                "Award-styled floral arches and modern pastel mandaps tailored for beachside and indoor weddings in Vizag.",
                "decorations", "Visakhapatnam", "Andhra Pradesh", "Beach Road",
                7500000L, 1000,
                "[\"Fresh Flower Mandap\",\"Theme Lighting\",\"Photo Booths\",\"Entrance Arches\",\"Sustainable Florals\"]",
                "https://images.unsplash.com/photo-1511795409834-ef04bbd61622?auto=format&fit=crop&w=1200&q=80");
        seedResource(v6, "decorations", "Decor Production Crew 1", "TEAM_CREW", 1, true, 0, 0, 7500000L, "PER_EVENT", 180, 120);
        seedPackage(v6, "decorations", "Signature Floral Mandap", "PER_EVENT", 9500000L, 100, 1000, 12, "[\"Fresh Orchid Mandap\",\"Walkway Aisle\",\"Couple Backdrop\"]", true);

        // Give vendor owner Professional sandbox subscription so CRM/analytics shine out of the box
        jdbc.sql("""
                INSERT INTO vendor_subscriptions (id, vendor_id, plan_code, billing_cycle, status, amount_paid_paise, current_period_start, current_period_end, sandbox_mode)
                VALUES (:id, :vid, 'PROFESSIONAL', 'MONTHLY', 'ACTIVE', 49900, NOW(), NOW() + INTERVAL '30 days', TRUE)
                """).param("id", UUID.randomUUID()).param("vid", v1).update();

        // Sample event workspace for demo customer
        UUID eventId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO events (id, owner_user_id, title, event_type, city, start_date, end_date, guest_count, total_budget_paise, status, notes)
                VALUES (:id, :uid, 'Ananya & Rohan Wedding [DEMO]', 'Wedding', 'Hyderabad', :s, :e, 600, 150000000, 'PLANNING', 'Two-day traditional Telugu wedding with reception.')
                """)
                .param("id", eventId).param("uid", customerId)
                .param("s", LocalDate.now().plusDays(45))
                .param("e", LocalDate.now().plusDays(46)).update();
        jdbc.sql("INSERT INTO event_ceremonies (id, event_id, name, ceremony_date, venue_notes, guest_count, sort_order) VALUES (:id, :eid, 'Haldi & Mehendi', :d, 'Courtyard Lawn', 200, 1)")
                .param("id", UUID.randomUUID()).param("eid", eventId).param("d", LocalDate.now().plusDays(45)).update();
        jdbc.sql("INSERT INTO event_ceremonies (id, event_id, name, ceremony_date, venue_notes, guest_count, sort_order) VALUES (:id, :eid, 'Muhurtham & Grand Feast', :d, 'Grand Lotus Hall', 600, 2)")
                .param("id", UUID.randomUUID()).param("eid", eventId).param("d", LocalDate.now().plusDays(46)).update();
        jdbc.sql("INSERT INTO event_tasks (id, event_id, title, assignee_name, due_date, priority, status) VALUES (:id, :eid, 'Confirm final guest headcount for catering', 'Priya Reddy', :d, 'HIGH', 'IN_PROGRESS')")
                .param("id", UUID.randomUUID()).param("eid", eventId).param("d", LocalDate.now().plusDays(15)).update();
        jdbc.sql("INSERT INTO event_expenses (id, event_id, category, title, amount_paise, paid_paise, expense_date) VALUES (:id, :eid, 'Invitations', 'Digital & Print Wedding Cards', 2500000, 1250000, :d)")
                .param("id", UUID.randomUUID()).param("eid", eventId).param("d", LocalDate.now()).update();

        // Sample planner-managed client event
        jdbc.sql("""
                INSERT INTO events (id, owner_user_id, title, event_type, city, start_date, end_date, guest_count, total_budget_paise, status, is_planner_managed, client_name, client_phone)
                VALUES (:id, :uid, 'FinTech Annual Summit 2027 [DEMO]', 'Corporate', 'Hyderabad', :s, :e, 450, 220000000, 'PLANNING', TRUE, 'Apex Corp India', '+919848000111')
                """)
                .param("id", UUID.randomUUID()).param("uid", plannerId)
                .param("s", LocalDate.now().plusDays(60)).param("e", LocalDate.now().plusDays(61)).update();

        log.info("Demo data seeding complete.");
    }

    private UUID seedUser(String email, String name, String phone, String rawPassword, String role) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO users (id, email, phone, full_name, password_hash, status, email_verified)
                VALUES (:id, :email, :phone, :name, :hash, 'ACTIVE', TRUE)
                """)
                .param("id", id).param("email", email).param("phone", phone)
                .param("name", name).param("hash", passwordEncoder.encode(rawPassword)).update();
        jdbc.sql("INSERT INTO user_roles (user_id, role) VALUES (:id, :role)")
                .param("id", id).param("role", role).update();
        return id;
    }

    private UUID seedVendor(UUID owner, String slug, String name, String tagline, String desc,
                            String catSlug, String city, String state, String addr,
                            long pricePaise, int maxGuests, String amenitiesJson, String coverUrl) {
        UUID catId = jdbc.sql("SELECT id FROM categories WHERE slug = :s").param("s", catSlug).query(UUID.class).single();
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vendors (
                    id, owner_user_id, slug, business_name, tagline, description, primary_category_id,
                    city, state, address_line, verification_status, kyc_status, starting_price_paise,
                    max_guest_capacity, amenities, cover_image_url, rating_avg, review_count,
                    reliability_score, response_time_mins, completed_bookings_count, is_demo
                ) VALUES (
                    :id, :owner, :slug, :name, :tagline, :desc, :catId,
                    :city, :state, :addr, 'APPROVED', 'VERIFIED', :price,
                    :cap, CAST(:am AS jsonb), :img, 0.00, 0, 0.00, 45, 0, TRUE
                )
                """)
                .param("id", id).param("owner", owner).param("slug", slug).param("name", name)
                .param("tagline", tagline).param("desc", desc).param("catId", catId)
                .param("city", city).param("state", state).param("addr", addr)
                .param("price", pricePaise).param("cap", maxGuests).param("am", amenitiesJson)
                .param("img", coverUrl).update();
        return id;
    }

    private void seedResource(UUID vendorId, String catSlug, String name, String type, int cap, boolean exclusive,
                              int seat, int dine, long pricePaise, String pm, int setup, int teardown) {
        UUID catId = jdbc.sql("SELECT id FROM categories WHERE slug = :s").param("s", catSlug).query(UUID.class).single();
        jdbc.sql("""
                INSERT INTO availability_resources (
                    id, vendor_id, category_id, name, resource_type, total_capacity, is_exclusive,
                    seating_capacity, dining_capacity, unit_price_paise, pricing_model,
                    setup_buffer_minutes, teardown_buffer_minutes
                ) VALUES (
                    :id, :vid, :cid, :name, :type, :cap, :excl, :seat, :dine, :price, :pm, :setup, :teardown
                )
                """)
                .param("id", UUID.randomUUID()).param("vid", vendorId).param("cid", catId)
                .param("name", name).param("type", type).param("cap", cap).param("excl", exclusive)
                .param("seat", seat).param("dine", dine).param("price", pricePaise).param("pm", pm)
                .param("setup", setup).param("teardown", teardown).update();
    }

    private void seedPackage(UUID vendorId, String catSlug, String name, String pm, long pricePaise,
                             int minG, int maxG, int hrs, String incJson, boolean popular) {
        UUID catId = jdbc.sql("SELECT id FROM categories WHERE slug = :s").param("s", catSlug).query(UUID.class).single();
        jdbc.sql("""
                INSERT INTO service_packages (id, vendor_id, category_id, name, pricing_model, price_paise, min_guests, max_guests, duration_hours, inclusions, is_popular)
                VALUES (:id, :vid, :cid, :name, :pm, :price, :minG, :maxG, :hrs, CAST(:inc AS jsonb), :pop)
                """)
                .param("id", UUID.randomUUID()).param("vid", vendorId).param("cid", catId)
                .param("name", name).param("pm", pm).param("price", pricePaise)
                .param("minG", minG).param("maxG", maxG).param("hrs", hrs)
                .param("inc", incJson).param("pop", popular).update();
    }

    private void seedActiveAd(UUID vendorId, String title, String pkg, String city, String catSlug, long budgetPaise) {
        UUID catId = jdbc.sql("SELECT id FROM categories WHERE slug = :s").param("s", catSlug).query(UUID.class).single();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        jdbc.sql("""
                INSERT INTO ad_campaigns (id, vendor_id, title, package_code, target_city, target_category_id, budget_paise, start_at, end_at, status, sandbox_mode)
                VALUES (:id, :vid, :title, :pkg, :city, :cid, :budget, :s, :e, 'ACTIVE', TRUE)
                """)
                .param("id", UUID.randomUUID()).param("vid", vendorId).param("title", title)
                .param("pkg", pkg).param("city", city).param("cid", catId).param("budget", budgetPaise)
                .param("s", now.minusDays(1)).param("e", now.plusDays(6)).update();
    }
}
