package com.eventplatform.vendor;

import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuditService;
import com.eventplatform.shared.AuthUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class VendorService {

    private final JdbcClient jdbc;
    private final AuditService auditService;

    public VendorService(JdbcClient jdbc, AuditService auditService) {
        this.jdbc = jdbc;
        this.auditService = auditService;
    }

    public record VendorSummaryDto(
            UUID id,
            String slug,
            String businessName,
            String tagline,
            String categorySlug,
            String categoryName,
            String city,
            String state,
            long startingPricePaise,
            int maxGuestCapacity,
            String coverImageUrl,
            String verificationStatus,
            String kycStatus,
            BigDecimal ratingAvg,
            int reviewCount,
            BigDecimal reliabilityScore,
            int completedBookingsCount,
            boolean isDemo,
            String amenitiesJson,
            boolean isSponsored,
            UUID activeCampaignId
    ) {}

    public record PackageDto(
            UUID id, UUID vendorId, UUID categoryId, String name, String description,
            String pricingModel, long pricePaise, Integer minGuests, Integer maxGuests,
            Integer durationHours, String inclusionsJson, boolean popular, boolean active
    ) {}

    public record BranchDto(
            UUID id, UUID vendorId, String name, String city, String state,
            String addressLine, String postalCode, String phone, boolean primary
    ) {}

    public record MediaDto(
            UUID id, UUID vendorId, String mediaType, String title, String url, int sortOrder
    ) {}

    public record StaffDto(
            UUID id, UUID vendorId, String fullName, String roleTitle, String phone, String email, boolean active
    ) {}

    public record ExpenseDto(
            UUID id, UUID vendorId, String category, String description, long amountPaise, LocalDate expenseDate
    ) {}

    public record VendorDetailDto(
            UUID id,
            UUID ownerUserId,
            String slug,
            String businessName,
            String tagline,
            String description,
            UUID primaryCategoryId,
            String categorySlug,
            String categoryName,
            String eventTypesJson,
            String city,
            String state,
            String addressLine,
            String postalCode,
            BigDecimal latitude,
            BigDecimal longitude,
            String contactEmail,
            String contactPhone,
            String websiteUrl,
            String gstin,
            String verificationStatus,
            String kycStatus,
            long startingPricePaise,
            int maxGuestCapacity,
            String amenitiesJson,
            String coverImageUrl,
            String virtualTourUrl,
            BigDecimal ratingAvg,
            int reviewCount,
            BigDecimal reliabilityScore,
            Integer responseTimeMins,
            int completedBookingsCount,
            BigDecimal cancellationRatePct,
            boolean isDemo,
            List<BranchDto> branches,
            List<PackageDto> packages,
            List<MediaDto> media
    ) {}

    public record CreateVendorCommand(
            String businessName,
            String tagline,
            String description,
            UUID primaryCategoryId,
            String city,
            String state,
            String addressLine,
            String postalCode,
            String contactEmail,
            String contactPhone,
            String gstin,
            long startingPricePaise,
            int maxGuestCapacity,
            String amenitiesJson
    ) {}

    public record CreatePackageCommand(
            UUID categoryId, String name, String description, String pricingModel,
            long pricePaise, Integer minGuests, Integer maxGuests, Integer durationHours,
            String inclusionsJson, boolean popular
    ) {}

    public VendorDetailDto getPublicBySlug(String slug) {
        UUID id = jdbc.sql("SELECT id FROM vendors WHERE slug = :slug AND active = TRUE")
                .param("slug", slug)
                .query(UUID.class)
                .optional()
                .orElseThrow(() -> AppException.notFound("Vendor"));
        return getDetail(id);
    }

    public VendorDetailDto getDetail(UUID vendorId) {
        var row = jdbc.sql("""
                SELECT v.id, v.owner_user_id, v.slug, v.business_name, v.tagline, v.description,
                       v.primary_category_id, c.slug AS cat_slug, c.name AS cat_name,
                       v.event_types::text AS event_types_json, v.city, v.state, v.address_line,
                       v.postal_code, v.latitude, v.longitude, v.contact_email, v.contact_phone,
                       v.website_url, v.gstin, v.verification_status, v.kyc_status,
                       v.starting_price_paise, v.max_guest_capacity, v.amenities::text AS amenities_json,
                       v.cover_image_url, v.virtual_tour_url, v.rating_avg, v.review_count,
                       v.reliability_score, v.response_time_mins, v.completed_bookings_count,
                       v.cancellation_rate_pct, v.is_demo
                FROM vendors v
                JOIN categories c ON c.id = v.primary_category_id
                WHERE v.id = :id
                """)
                .param("id", vendorId)
                .query((rs, rowNum) -> new VendorDetailDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("owner_user_id", UUID.class),
                        rs.getString("slug"),
                        rs.getString("business_name"),
                        rs.getString("tagline"),
                        rs.getString("description"),
                        rs.getObject("primary_category_id", UUID.class),
                        rs.getString("cat_slug"),
                        rs.getString("cat_name"),
                        rs.getString("event_types_json"),
                        rs.getString("city"),
                        rs.getString("state"),
                        rs.getString("address_line"),
                        rs.getString("postal_code"),
                        rs.getBigDecimal("latitude"),
                        rs.getBigDecimal("longitude"),
                        rs.getString("contact_email"),
                        rs.getString("contact_phone"),
                        rs.getString("website_url"),
                        rs.getString("gstin"),
                        rs.getString("verification_status"),
                        rs.getString("kyc_status"),
                        rs.getLong("starting_price_paise"),
                        rs.getInt("max_guest_capacity"),
                        rs.getString("amenities_json"),
                        rs.getString("cover_image_url"),
                        rs.getString("virtual_tour_url"),
                        rs.getBigDecimal("rating_avg"),
                        rs.getInt("review_count"),
                        rs.getBigDecimal("reliability_score"),
                        (Integer) rs.getObject("response_time_mins"),
                        rs.getInt("completed_bookings_count"),
                        rs.getBigDecimal("cancellation_rate_pct"),
                        rs.getBoolean("is_demo"),
                        List.of(), List.of(), List.of()
                ))
                .optional()
                .orElseThrow(() -> AppException.notFound("Vendor"));

        return new VendorDetailDto(
                row.id(), row.ownerUserId(), row.slug(), row.businessName(), row.tagline(), row.description(),
                row.primaryCategoryId(), row.categorySlug(), row.categoryName(), row.eventTypesJson(),
                row.city(), row.state(), row.addressLine(), row.postalCode(), row.latitude(), row.longitude(),
                row.contactEmail(), row.contactPhone(), row.websiteUrl(), row.gstin(),
                row.verificationStatus(), row.kycStatus(), row.startingPricePaise(), row.maxGuestCapacity(),
                row.amenitiesJson(), row.coverImageUrl(), row.virtualTourUrl(), row.ratingAvg(), row.reviewCount(),
                row.reliabilityScore(), row.responseTimeMins(), row.completedBookingsCount(),
                row.cancellationRatePct(), row.isDemo(),
                listBranches(vendorId), listPackages(vendorId), listMedia(vendorId)
        );
    }

    public UUID requireOwnedVendorId(AuthUser actor, UUID requestedVendorId) {
        if (actor.isAdmin() && requestedVendorId != null) {
            return requestedVendorId;
        }
        if (requestedVendorId != null) {
            UUID ownerId = jdbc.sql("SELECT owner_user_id FROM vendors WHERE id = :id")
                    .param("id", requestedVendorId)
                    .query(UUID.class)
                    .optional()
                    .orElseThrow(() -> AppException.notFound("Vendor"));
            if (!ownerId.equals(actor.userId())) {
                throw AppException.forbidden("You do not have access to this vendor workspace.");
            }
            return requestedVendorId;
        }
        return jdbc.sql("SELECT id FROM vendors WHERE owner_user_id = :uid ORDER BY created_at LIMIT 1")
                .param("uid", actor.userId())
                .query(UUID.class)
                .optional()
                .orElseThrow(() -> AppException.notFound("Vendor profile not created yet"));
    }

    @Transactional
    public VendorDetailDto registerVendor(CreateVendorCommand cmd, AuthUser actor) {
        UUID id = UUID.randomUUID();
        String baseSlug = cmd.businessName().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        String slug = baseSlug + "-" + id.toString().substring(0, 6);
        String amenities = (cmd.amenitiesJson() == null || cmd.amenitiesJson().isBlank()) ? "[]" : cmd.amenitiesJson();

        jdbc.sql("""
                INSERT INTO vendors (
                    id, owner_user_id, slug, business_name, tagline, description, primary_category_id,
                    city, state, address_line, postal_code, contact_email, contact_phone, gstin,
                    starting_price_paise, max_guest_capacity, amenities, verification_status, kyc_status
                ) VALUES (
                    :id, :owner, :slug, :name, :tagline, :desc, :catId,
                    :city, :state, :addr, :pin, :email, :phone, :gstin,
                    :price, :cap, CAST(:amenities AS jsonb), 'PENDING_REVIEW', 'NOT_STARTED'
                )
                """)
                .param("id", id)
                .param("owner", actor.userId())
                .param("slug", slug)
                .param("name", cmd.businessName().trim())
                .param("tagline", cmd.tagline())
                .param("desc", cmd.description())
                .param("catId", cmd.primaryCategoryId())
                .param("city", cmd.city().trim())
                .param("state", cmd.state() == null ? "Telangana" : cmd.state().trim())
                .param("addr", cmd.addressLine())
                .param("pin", cmd.postalCode())
                .param("email", cmd.contactEmail())
                .param("phone", cmd.contactPhone())
                .param("gstin", cmd.gstin())
                .param("price", cmd.startingPricePaise())
                .param("cap", cmd.maxGuestCapacity())
                .param("amenities", amenities)
                .update();

        // Grant free plan by default (zero cost onboarding)
        jdbc.sql("""
                INSERT INTO vendor_subscriptions (vendor_id, plan_code, billing_cycle, status, amount_paid_paise, current_period_start)
                VALUES (:vid, 'FREE', 'MONTHLY', 'ACTIVE', 0, NOW())
                """)
                .param("vid", id)
                .update();

        auditService.record(actor, "VENDOR_REGISTERED", "VENDOR", id.toString(),
                "Submitted vendor onboarding for " + cmd.businessName(), "{}");
        return getDetail(id);
    }

    @Transactional
    public VendorDetailDto submitKyc(AuthUser actor, UUID vendorId, String payoutAccountRef, String gstin) {
        UUID owned = requireOwnedVendorId(actor, vendorId);
        // Provider-hosted KYC workflow placeholder (sandbox mode)
        jdbc.sql("""
                UPDATE vendors
                SET kyc_status = 'SUBMITTED',
                    payout_account_ref = COALESCE(:payoutRef, payout_account_ref),
                    gstin = COALESCE(:gstin, gstin),
                    updated_at = NOW()
                WHERE id = :vid
                """)
                .param("vid", owned)
                .param("payoutRef", payoutAccountRef)
                .param("gstin", gstin)
                .update();
        auditService.record(actor, "VENDOR_KYC_SUBMITTED", "VENDOR", owned.toString(),
                "Vendor submitted KYC details (sandbox provider workflow)", "{}");
        return getDetail(owned);
    }

    @Transactional
    public PackageDto createPackage(AuthUser actor, UUID vendorId, CreatePackageCommand cmd) {
        UUID owned = requireOwnedVendorId(actor, vendorId);
        UUID id = UUID.randomUUID();
        String inc = (cmd.inclusionsJson() == null || cmd.inclusionsJson().isBlank()) ? "[]" : cmd.inclusionsJson();
        jdbc.sql("""
                INSERT INTO service_packages (id, vendor_id, category_id, name, description, pricing_model,
                    price_paise, min_guests, max_guests, duration_hours, inclusions, is_popular)
                VALUES (:id, :vid, :cid, :name, :desc, :pm, :price, :minG, :maxG, :hrs, CAST(:inc AS jsonb), :pop)
                """)
                .param("id", id).param("vid", owned).param("cid", cmd.categoryId())
                .param("name", cmd.name()).param("desc", cmd.description()).param("pm", cmd.pricingModel())
                .param("price", cmd.pricePaise()).param("minG", cmd.minGuests()).param("maxG", cmd.maxGuests())
                .param("hrs", cmd.durationHours()).param("inc", inc).param("pop", cmd.popular())
                .update();
        return new PackageDto(id, owned, cmd.categoryId(), cmd.name(), cmd.description(), cmd.pricingModel(),
                cmd.pricePaise(), cmd.minGuests(), cmd.maxGuests(), cmd.durationHours(), inc, cmd.popular(), true);
    }

    @Transactional
    public BranchDto addBranch(AuthUser actor, UUID vendorId, String name, String city, String state,
                               String addressLine, String postalCode, String phone, boolean primary) {
        UUID owned = requireOwnedVendorId(actor, vendorId);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vendor_branches (id, vendor_id, name, city, state, address_line, postal_code, phone, is_primary)
                VALUES (:id, :vid, :name, :city, :state, :addr, :pin, :phone, :primary)
                """)
                .param("id", id).param("vid", owned).param("name", name).param("city", city)
                .param("state", state).param("addr", addressLine).param("pin", postalCode)
                .param("phone", phone).param("primary", primary)
                .update();
        return new BranchDto(id, owned, name, city, state, addressLine, postalCode, phone, primary);
    }

    @Transactional
    public StaffDto addStaff(AuthUser actor, UUID vendorId, String fullName, String roleTitle, String phone, String email) {
        UUID owned = requireOwnedVendorId(actor, vendorId);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vendor_staff (id, vendor_id, full_name, role_title, phone, email)
                VALUES (:id, :vid, :name, :title, :phone, :email)
                """)
                .param("id", id).param("vid", owned).param("name", fullName)
                .param("title", roleTitle).param("phone", phone).param("email", email)
                .update();
        return new StaffDto(id, owned, fullName, roleTitle, phone, email, true);
    }

    @Transactional
    public ExpenseDto addExpense(AuthUser actor, UUID vendorId, String category, String description,
                                 long amountPaise, LocalDate expenseDate) {
        UUID owned = requireOwnedVendorId(actor, vendorId);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vendor_expenses (id, vendor_id, category, description, amount_paise, expense_date, created_by)
                VALUES (:id, :vid, :cat, :desc, :amt, :dt, :by)
                """)
                .param("id", id).param("vid", owned).param("cat", category).param("desc", description)
                .param("amt", amountPaise).param("dt", expenseDate).param("by", actor.userId())
                .update();
        return new ExpenseDto(id, owned, category, description, amountPaise, expenseDate);
    }

    public List<BranchDto> listBranches(UUID vendorId) {
        return jdbc.sql("""
                SELECT id, vendor_id, name, city, state, address_line, postal_code, phone, is_primary
                FROM vendor_branches WHERE vendor_id = :vid AND active = TRUE ORDER BY is_primary DESC, name
                """)
                .param("vid", vendorId)
                .query((rs, rn) -> new BranchDto(
                        rs.getObject("id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getString("name"), rs.getString("city"), rs.getString("state"),
                        rs.getString("address_line"), rs.getString("postal_code"),
                        rs.getString("phone"), rs.getBoolean("is_primary")))
                .list();
    }

    public List<PackageDto> listPackages(UUID vendorId) {
        return jdbc.sql("""
                SELECT id, vendor_id, category_id, name, description, pricing_model, price_paise,
                       min_guests, max_guests, duration_hours, inclusions::text AS inc_json, is_popular, active
                FROM service_packages WHERE vendor_id = :vid AND active = TRUE ORDER BY is_popular DESC, price_paise
                """)
                .param("vid", vendorId)
                .query((rs, rn) -> new PackageDto(
                        rs.getObject("id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getObject("category_id", UUID.class), rs.getString("name"), rs.getString("description"),
                        rs.getString("pricing_model"), rs.getLong("price_paise"),
                        (Integer) rs.getObject("min_guests"), (Integer) rs.getObject("max_guests"),
                        (Integer) rs.getObject("duration_hours"), rs.getString("inc_json"),
                        rs.getBoolean("is_popular"), rs.getBoolean("active")))
                .list();
    }

    public List<MediaDto> listMedia(UUID vendorId) {
        return jdbc.sql("""
                SELECT id, vendor_id, media_type, title, url, sort_order
                FROM vendor_media WHERE vendor_id = :vid AND is_approved = TRUE ORDER BY sort_order
                """)
                .param("vid", vendorId)
                .query((rs, rn) -> new MediaDto(
                        rs.getObject("id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getString("media_type"), rs.getString("title"),
                        rs.getString("url"), rs.getInt("sort_order")))
                .list();
    }

    public List<StaffDto> listStaff(AuthUser actor, UUID vendorId) {
        UUID owned = requireOwnedVendorId(actor, vendorId);
        return jdbc.sql("SELECT id, vendor_id, full_name, role_title, phone, email, active FROM vendor_staff WHERE vendor_id = :vid ORDER BY full_name")
                .param("vid", owned)
                .query((rs, rn) -> new StaffDto(
                        rs.getObject("id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getString("full_name"), rs.getString("role_title"),
                        rs.getString("phone"), rs.getString("email"), rs.getBoolean("active")))
                .list();
    }

    public List<ExpenseDto> listExpenses(AuthUser actor, UUID vendorId) {
        UUID owned = requireOwnedVendorId(actor, vendorId);
        return jdbc.sql("""
                SELECT id, vendor_id, category, description, amount_paise, expense_date
                FROM vendor_expenses WHERE vendor_id = :vid ORDER BY expense_date DESC
                """)
                .param("vid", owned)
                .query((rs, rn) -> new ExpenseDto(
                        rs.getObject("id", UUID.class), rs.getObject("vendor_id", UUID.class),
                        rs.getString("category"), rs.getString("description"),
                        rs.getLong("amount_paise"), rs.getObject("expense_date", LocalDate.class)))
                .list();
    }

    @Transactional
    public boolean toggleShortlist(UUID userId, UUID vendorId, String notes) {
        Integer count = jdbc.sql("SELECT COUNT(1) FROM vendor_shortlists WHERE user_id = :uid AND vendor_id = :vid")
                .param("uid", userId).param("vid", vendorId).query(Integer.class).single();
        if (count != null && count > 0) {
            jdbc.sql("DELETE FROM vendor_shortlists WHERE user_id = :uid AND vendor_id = :vid")
                    .param("uid", userId).param("vid", vendorId).update();
            return false;
        }
        jdbc.sql("INSERT INTO vendor_shortlists (user_id, vendor_id, notes) VALUES (:uid, :vid, :notes)")
                .param("uid", userId).param("vid", vendorId).param("notes", notes).update();
        return true;
    }

    public List<VendorSummaryDto> listShortlisted(UUID userId) {
        return jdbc.sql("""
                SELECT v.id, v.slug, v.business_name, v.tagline, c.slug AS cat_slug, c.name AS cat_name,
                       v.city, v.state, v.starting_price_paise, v.max_guest_capacity, v.cover_image_url,
                       v.verification_status, v.kyc_status, v.rating_avg, v.review_count,
                       v.reliability_score, v.completed_bookings_count, v.is_demo, v.amenities::text AS amenities_json
                FROM vendor_shortlists s
                JOIN vendors v ON v.id = s.vendor_id
                JOIN categories c ON c.id = v.primary_category_id
                WHERE s.user_id = :uid
                ORDER BY s.created_at DESC
                """)
                .param("uid", userId)
                .query((rs, rn) -> new VendorSummaryDto(
                        rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("business_name"),
                        rs.getString("tagline"), rs.getString("cat_slug"), rs.getString("cat_name"),
                        rs.getString("city"), rs.getString("state"), rs.getLong("starting_price_paise"),
                        rs.getInt("max_guest_capacity"), rs.getString("cover_image_url"),
                        rs.getString("verification_status"), rs.getString("kyc_status"),
                        rs.getBigDecimal("rating_avg"), rs.getInt("review_count"),
                        rs.getBigDecimal("reliability_score"), rs.getInt("completed_bookings_count"),
                        rs.getBoolean("is_demo"), rs.getString("amenities_json"), false, null))
                .list();
    }

    @Transactional
    public void verifyVendor(AuthUser admin, UUID vendorId, String status, String notes) {
        if (!List.of("APPROVED", "CHANGES_REQUESTED", "REJECTED", "SUSPENDED").contains(status)) {
            throw AppException.badRequest("INVALID_STATUS", "Invalid verification status");
        }
        jdbc.sql("""
                UPDATE vendors
                SET verification_status = :status, verification_notes = :notes, updated_at = NOW()
                WHERE id = :vid
                """)
                .param("vid", vendorId).param("status", status).param("notes", notes)
                .update();
        auditService.record(admin, "VENDOR_VERIFICATION_" + status, "VENDOR", vendorId.toString(),
                "Updated vendor verification status to " + status, "{}");
    }

    public List<VendorSummaryDto> listAllForAdmin(String statusFilter) {
        return jdbc.sql("""
                SELECT v.id, v.slug, v.business_name, v.tagline, c.slug AS cat_slug, c.name AS cat_name,
                       v.city, v.state, v.starting_price_paise, v.max_guest_capacity, v.cover_image_url,
                       v.verification_status, v.kyc_status, v.rating_avg, v.review_count,
                       v.reliability_score, v.completed_bookings_count, v.is_demo, v.amenities::text AS amenities_json
                FROM vendors v
                JOIN categories c ON c.id = v.primary_category_id
                WHERE (CAST(:status AS text) IS NULL OR v.verification_status = CAST(:status AS text))
                ORDER BY v.created_at DESC
                """)
                .param("status", statusFilter)
                .query((rs, rn) -> new VendorSummaryDto(
                        rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("business_name"),
                        rs.getString("tagline"), rs.getString("cat_slug"), rs.getString("cat_name"),
                        rs.getString("city"), rs.getString("state"), rs.getLong("starting_price_paise"),
                        rs.getInt("max_guest_capacity"), rs.getString("cover_image_url"),
                        rs.getString("verification_status"), rs.getString("kyc_status"),
                        rs.getBigDecimal("rating_avg"), rs.getInt("review_count"),
                        rs.getBigDecimal("reliability_score"), rs.getInt("completed_bookings_count"),
                        rs.getBoolean("is_demo"), rs.getString("amenities_json"), false, null))
                .list();
    }
}
