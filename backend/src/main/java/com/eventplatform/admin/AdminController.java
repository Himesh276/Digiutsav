package com.eventplatform.admin;

import com.eventplatform.shared.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class AdminController {

    private final JdbcClient jdbc;
    private final PlatformConfigService configService;
    private final PlatformProperties properties;
    private final AuditService auditService;
    private final CurrentUserService currentUserService;

    public AdminController(JdbcClient jdbc,
                           PlatformConfigService configService,
                           PlatformProperties properties,
                           AuditService auditService,
                           CurrentUserService currentUserService) {
        this.jdbc = jdbc;
        this.configService = configService;
        this.properties = properties;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/api/v1/public/bootstrap")
    public ApiResponse<Map<String, Object>> publicBootstrap() {
        return ApiResponse.ok(Map.of(
                "brandName", configService.getString("brand_name", properties.brand().name()),
                "tagline", properties.brand().tagline(),
                "currency", properties.brand().currency(),
                "defaultLocale", properties.brand().defaultLocale(),
                "sandboxPayments", properties.payments().sandboxMode(),
                "config", configService.getPublicConfig()
        ));
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/overview")
    public ApiResponse<Map<String, Object>> overview() {
        Long totalUsers = jdbc.sql("SELECT COUNT(1) FROM users").query(Long.class).single();
        Long totalVendors = jdbc.sql("SELECT COUNT(1) FROM vendors").query(Long.class).single();
        Long pendingVendors = jdbc.sql("SELECT COUNT(1) FROM vendors WHERE verification_status = 'PENDING_REVIEW'").query(Long.class).single();
        Long totalBookings = jdbc.sql("SELECT COUNT(1) FROM bookings").query(Long.class).single();
        Long confirmedBookings = jdbc.sql("SELECT COUNT(1) FROM bookings WHERE status IN ('CONFIRMED','IN_PROGRESS','COMPLETED')").query(Long.class).single();
        Long gmvPaise = jdbc.sql("SELECT COALESCE(SUM(vendor_amount_paise), 0) FROM booking_payments WHERE status IN ('CAPTURED','PARTIALLY_REFUNDED')").query(Long.class).single();
        Long feeRevPaise = jdbc.sql("SELECT COALESCE(SUM(platform_fee_ex_gst_paise), 0) FROM booking_payments WHERE status IN ('CAPTURED','PARTIALLY_REFUNDED')").query(Long.class).single();
        Long openDisputes = jdbc.sql("SELECT COUNT(1) FROM disputes WHERE status IN ('OPEN','UNDER_REVIEW')").query(Long.class).single();
        Long activeAds = jdbc.sql("SELECT COUNT(1) FROM ad_campaigns WHERE status = 'ACTIVE'").query(Long.class).single();

        return ApiResponse.ok(Map.of(
                "totalUsers", totalUsers,
                "totalVendors", totalVendors,
                "pendingVendors", pendingVendors,
                "totalBookings", totalBookings,
                "confirmedBookings", confirmedBookings,
                "gmvPaise", gmvPaise,
                "platformFeeRevenuePaise", feeRevPaise,
                "openDisputes", openDisputes,
                "activeAdCampaigns", activeAds
        ));
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/config")
    public ApiResponse<List<Map<String, Object>>> listConfig() {
        return ApiResponse.ok(jdbc.sql("SELECT config_key, config_value, value_type, description, is_public, updated_at FROM platform_config ORDER BY config_key")
                .query().listOfRows());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/config/{key}")
    public ApiResponse<Void> updateConfig(@PathVariable String key, @RequestBody Map<String, String> body) {
        String val = body.get("value");
        if (val == null) throw AppException.badRequest("MISSING_VALUE", "Configuration value is required.");
        var actor = currentUserService.requireUser();
        int updated = jdbc.sql("UPDATE platform_config SET config_value = :v, updated_by = :by, updated_at = NOW() WHERE config_key = :k")
                .param("v", val).param("by", actor.userId()).param("k", key).update();
        if (updated == 0) throw AppException.notFound("Configuration key");
        auditService.record(actor, "CONFIG_UPDATED", "PLATFORM_CONFIG", key,
                "Updated config " + key + " to " + val, "{}");
        return ApiResponse.ok(null, "Configuration updated.");
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/feature-flags")
    public ApiResponse<List<Map<String, Object>>> listFlags() {
        return ApiResponse.ok(jdbc.sql("SELECT flag_key, enabled, description, rollout_pct, updated_at FROM feature_flags ORDER BY flag_key")
                .query().listOfRows());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/feature-flags/{key}")
    public ApiResponse<Void> toggleFlag(@PathVariable String key, @RequestBody Map<String, Object> body) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"));
        var actor = currentUserService.requireUser();
        jdbc.sql("UPDATE feature_flags SET enabled = :en, updated_by = :by, updated_at = NOW() WHERE flag_key = :k")
                .param("en", enabled).param("by", actor.userId()).param("k", key).update();
        auditService.record(actor, "FEATURE_FLAG_UPDATED", "FEATURE_FLAG", key,
                "Set feature flag " + key + "=" + enabled, "{}");
        return ApiResponse.ok(null);
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/audit-logs")
    public ApiResponse<List<Map<String, Object>>> auditLogs(@RequestParam(defaultValue = "100") int limit) {
        int safe = Math.min(Math.max(limit, 1), 300);
        return ApiResponse.ok(jdbc.sql("""
                SELECT id, actor_email, actor_role, action, entity_type, entity_id, summary, created_at
                FROM audit_logs ORDER BY created_at DESC LIMIT :lim
                """).param("lim", safe).query().listOfRows());
    }
}
