package com.eventplatform.availability;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.CurrentUserService;
import com.eventplatform.vendor.VendorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@RestController
public class AvailabilityController {

    private final AvailabilityService availabilityService;
    private final VendorService vendorService;
    private final CurrentUserService currentUserService;

    public AvailabilityController(AvailabilityService availabilityService,
                                  VendorService vendorService,
                                  CurrentUserService currentUserService) {
        this.availabilityService = availabilityService;
        this.vendorService = vendorService;
        this.currentUserService = currentUserService;
    }

    public record CreateResourceRequest(
            UUID branchId, @NotNull UUID categoryId, @NotBlank String name,
            @NotBlank String resourceType, String description,
            @Min(1) int totalCapacity, boolean exclusive,
            Integer seatingCapacity, Integer diningCapacity,
            @Min(0) long unitPricePaise, @NotBlank String pricingModel,
            @Min(0) int setupBufferMinutes, @Min(0) int teardownBufferMinutes,
            String attributesJson
    ) {}

    public record MaintenanceBlockRequest(
            @NotNull UUID resourceId,
            @NotNull Instant startAt,
            @NotNull Instant endAt,
            @Min(1) int quantity,
            String notes
    ) {}

    @GetMapping("/api/v1/availability/resources/vendor/{vendorId}")
    public ApiResponse<List<AvailabilityService.ResourceDto>> listVendorResources(@PathVariable UUID vendorId) {
        return ApiResponse.ok(availabilityService.listResourcesByVendor(vendorId));
    }

    @GetMapping("/api/v1/availability/check")
    public ApiResponse<AvailabilityService.AvailabilityCheckResult> check(
            @RequestParam UUID resourceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startAt,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endAt,
            @RequestParam(defaultValue = "1") int quantity
    ) {
        return ApiResponse.ok(availabilityService.checkAvailability(resourceId, startAt, endAt, quantity));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/availability/resources")
    public ResponseEntity<ApiResponse<AvailabilityService.ResourceDto>> createResource(
            @RequestParam(required = false) UUID vendorId,
            @Valid @RequestBody CreateResourceRequest req) {
        var created = availabilityService.createResource(currentUserService.requireUser(), vendorId,
                new AvailabilityService.CreateResourceCommand(
                        req.branchId(), req.categoryId(), req.name(), req.resourceType(), req.description(),
                        req.totalCapacity(), req.exclusive(), req.seatingCapacity(), req.diningCapacity(),
                        req.unitPricePaise(), req.pricingModel(), req.setupBufferMinutes(),
                        req.teardownBufferMinutes(), req.attributesJson()));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/availability/calendar")
    public ApiResponse<List<AvailabilityService.AllocationDto>> calendar(
            @RequestParam(required = false) UUID vendorId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        UUID owned = vendorService.requireOwnedVendorId(currentUserService.requireUser(), vendorId);
        Instant safeFrom = from != null ? from : Instant.now().minus(7, ChronoUnit.DAYS);
        Instant safeTo = to != null ? to : Instant.now().plus(60, ChronoUnit.DAYS);
        return ApiResponse.ok(availabilityService.listVendorCalendar(owned, safeFrom, safeTo));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/availability/block")
    public ResponseEntity<ApiResponse<AvailabilityService.AllocationDto>> block(
            @RequestParam(required = false) UUID vendorId,
            @Valid @RequestBody MaintenanceBlockRequest req) {
        var actor = currentUserService.requireUser();
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        var alloc = availabilityService.allocateAtomically(
                req.resourceId(), owned, null, "MAINTENANCE", "BLOCKED",
                req.quantity(), req.startAt(), req.endAt(), null,
                req.notes() == null ? "Maintenance / unavailable block" : req.notes(), actor.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(alloc, "Blocked dates saved."));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/availability/resources/{resourceId}/confirm-freshness")
    public ApiResponse<Void> confirmFreshness(@PathVariable UUID resourceId) {
        availabilityService.confirmFreshness(currentUserService.requireUser(), resourceId);
        return ApiResponse.ok(null, "Availability freshness confirmed.");
    }

    @Scheduled(fixedDelayString = "${platform.booking.hold-expiry-sweep-ms:30000}")
    public void sweepExpiredHolds() {
        availabilityService.expireOverdueHolds();
    }
}
