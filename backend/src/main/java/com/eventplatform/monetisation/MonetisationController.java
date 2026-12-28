package com.eventplatform.monetisation;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuditService;
import com.eventplatform.shared.CurrentUserService;
import com.eventplatform.shared.PlatformConfigService;
import com.eventplatform.vendor.VendorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class MonetisationController {

    private final JdbcClient jdbc;
    private final VendorService vendorService;
    private final PlatformConfigService configService;
    private final AuditService auditService;
    private final CurrentUserService currentUserService;

    public MonetisationController(JdbcClient jdbc,
                                  VendorService vendorService,
                                  PlatformConfigService configService,
                                  AuditService auditService,
                                  CurrentUserService currentUserService) {
        this.jdbc = jdbc;
        this.vendorService = vendorService;
        this.configService = configService;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
    }

    public record SubscribeRequest(@NotBlank String planCode, @NotBlank String billingCycle, String couponCode) {}
    public record CreateCampaignRequest(@NotBlank String title, @NotBlank String packageCode, String targetCity, UUID targetCategoryId) {}

    @GetMapping("/api/v1/subscriptions/plans")
    public ApiResponse<List<Map<String, Object>>> listPlans() {
        return ApiResponse.ok(jdbc.sql("""
                SELECT code, name, description, monthly_price_paise, annual_price_paise,
                       max_resources, max_branches, entitlements::text AS entitlements_json
                FROM subscription_plans WHERE active = TRUE ORDER BY sort_order
                """).query().listOfRows());
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/subscription")
    public ApiResponse<Map<String, Object>> currentSubscription(@RequestParam(required = false) UUID vendorId) {
        UUID owned = vendorService.requireOwnedVendorId(currentUserService.requireUser(), vendorId);
        var rows = jdbc.sql("""
                SELECT vs.id, vs.plan_code, sp.name AS plan_name, vs.billing_cycle, vs.status,
                       vs.amount_paid_paise, vs.coupon_code, vs.current_period_start, vs.current_period_end,
                       vs.sandbox_mode, sp.entitlements::text AS entitlements_json
                FROM vendor_subscriptions vs
                JOIN subscription_plans sp ON sp.code = vs.plan_code
                WHERE vs.vendor_id = :vid
                ORDER BY vs.created_at DESC LIMIT 1
                """).param("vid", owned).query().listOfRows();
        return ApiResponse.ok(rows.isEmpty() ? Map.of("plan_code", "FREE", "status", "ACTIVE") : rows.getFirst());
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/subscription")
    @Transactional
    public ApiResponse<Map<String, Object>> changeSubscription(
            @RequestParam(required = false) UUID vendorId,
            @Valid @RequestBody SubscribeRequest req) {
        var actor = currentUserService.requireUser();
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        var plan = jdbc.sql("SELECT monthly_price_paise, annual_price_paise FROM subscription_plans WHERE code = :c AND active = TRUE")
                .param("c", req.planCode().toUpperCase()).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Subscription plan"));

        long basePrice = "ANNUAL".equalsIgnoreCase(req.billingCycle())
                ? ((Number) plan.get("annual_price_paise")).longValue()
                : ((Number) plan.get("monthly_price_paise")).longValue();

        long finalPrice = basePrice;
        String usedCoupon = null;
        if (req.couponCode() != null && !req.couponCode().isBlank()) {
            var coupon = jdbc.sql("SELECT discount_pct FROM subscription_coupons WHERE code = :c AND active = TRUE AND (valid_until IS NULL OR valid_until > NOW())")
                    .param("c", req.couponCode().trim().toUpperCase()).query(Integer.class).optional();
            if (coupon.isPresent()) {
                finalPrice = basePrice - (basePrice * coupon.get() / 100);
                usedCoupon = req.couponCode().trim().toUpperCase();
                jdbc.sql("UPDATE subscription_coupons SET redeemed_count = redeemed_count + 1 WHERE code = :c")
                        .param("c", usedCoupon).update();
            }
        }

        jdbc.sql("UPDATE vendor_subscriptions SET status = 'CANCELLED', updated_at = NOW() WHERE vendor_id = :vid AND status = 'ACTIVE'")
                .param("vid", owned).update();

        OffsetDateTime end = "ANNUAL".equalsIgnoreCase(req.billingCycle())
                ? OffsetDateTime.now(ZoneOffset.UTC).plusDays(365)
                : OffsetDateTime.now(ZoneOffset.UTC).plusDays(30);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vendor_subscriptions (id, vendor_id, plan_code, billing_cycle, status, amount_paid_paise, coupon_code, current_period_start, current_period_end, sandbox_mode)
                VALUES (:id, :vid, :plan, :cycle, 'ACTIVE', :amt, :coupon, NOW(), :end, TRUE)
                """)
                .param("id", id).param("vid", owned).param("plan", req.planCode().toUpperCase())
                .param("cycle", req.billingCycle().toUpperCase()).param("amt", finalPrice)
                .param("coupon", usedCoupon).param("end", end).update();

        auditService.record(actor, "SUBSCRIPTION_UPDATED", "VENDOR_SUBSCRIPTION", id.toString(),
                "Switched to plan " + req.planCode() + " [SANDBOX]", "{}");
        return ApiResponse.ok(Map.of("id", id, "planCode", req.planCode().toUpperCase(),
                "amountPaidPaise", finalPrice, "sandboxMode", true));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/ads")
    public ApiResponse<List<Map<String, Object>>> vendorCampaigns(@RequestParam(required = false) UUID vendorId) {
        UUID owned = vendorService.requireOwnedVendorId(currentUserService.requireUser(), vendorId);
        return ApiResponse.ok(jdbc.sql("""
                SELECT id, title, package_code, target_city, target_category_id, budget_paise, spent_paise,
                       impressions, clicks, enquiries, start_at, end_at, status, sandbox_mode
                FROM ad_campaigns WHERE vendor_id = :vid ORDER BY created_at DESC
                """).param("vid", owned).query().listOfRows());
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/ads")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createCampaign(
            @RequestParam(required = false) UUID vendorId,
            @Valid @RequestBody CreateCampaignRequest req) {
        var actor = currentUserService.requireUser();
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        String pkg = req.packageCode().toUpperCase();
        long budget = switch (pkg) {
            case "DAILY_BOOST" -> configService.getLong("ad_daily_boost_paise", 9900L);
            case "WEEKLY_BOOST" -> configService.getLong("ad_weekly_boost_paise", 49900L);
            case "MONTHLY_BOOST" -> configService.getLong("ad_monthly_boost_paise", 149900L);
            default -> throw AppException.badRequest("INVALID_PACKAGE", "Package must be DAILY_BOOST, WEEKLY_BOOST, or MONTHLY_BOOST");
        };
        int days = switch (pkg) {
            case "DAILY_BOOST" -> 1;
            case "WEEKLY_BOOST" -> 7;
            default -> 30;
        };
        UUID id = UUID.randomUUID();
        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime end = start.plusDays(days);
        jdbc.sql("""
                INSERT INTO ad_campaigns (id, vendor_id, title, package_code, target_city, target_category_id, budget_paise, start_at, end_at, status, sandbox_mode)
                VALUES (:id, :vid, :title, :pkg, :city, :catId, :budget, :start, :end, 'ACTIVE', TRUE)
                """)
                .param("id", id).param("vid", owned).param("title", req.title()).param("pkg", pkg)
                .param("city", req.targetCity()).param("catId", req.targetCategoryId())
                .param("budget", budget).param("start", start).param("end", end).update();
        auditService.record(actor, "AD_CAMPAIGN_CREATED", "AD_CAMPAIGN", id.toString(),
                "Launched sponsored campaign " + req.title() + " [SANDBOX]", "{}");
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                Map.of("id", id, "budgetPaise", budget, "packageCode", pkg, "sandboxMode", true)));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PatchMapping("/api/v1/vendor/ads/{campaignId}/status")
    public ApiResponse<Void> toggleCampaignStatus(
            @PathVariable UUID campaignId,
            @RequestParam(required = false) UUID vendorId,
            @RequestBody Map<String, String> body) {
        UUID owned = vendorService.requireOwnedVendorId(currentUserService.requireUser(), vendorId);
        String next = body.getOrDefault("status", "PAUSED").toUpperCase();
        if (!List.of("ACTIVE", "PAUSED", "CANCELLED").contains(next)) {
            throw AppException.badRequest("INVALID_STATUS", "Invalid campaign status");
        }
        int updated = jdbc.sql("UPDATE ad_campaigns SET status = :st, updated_at = NOW() WHERE id = :id AND vendor_id = :vid")
                .param("st", next).param("id", campaignId).param("vid", owned).update();
        if (updated == 0) {
            throw AppException.notFound("Campaign");
        }
        return ApiResponse.ok(null);
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/ads")
    public ApiResponse<List<Map<String, Object>>> adminCampaigns() {
        return ApiResponse.ok(jdbc.sql("""
                SELECT ac.id, ac.title, v.business_name AS vendor_name, ac.package_code, ac.target_city,
                       ac.budget_paise, ac.impressions, ac.clicks, ac.enquiries, ac.status, ac.start_at, ac.end_at
                FROM ad_campaigns ac JOIN vendors v ON v.id = ac.vendor_id ORDER BY ac.created_at DESC
                """).query().listOfRows());
    }
}
