package com.eventplatform.availability;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class InventoryController {

    private final InventoryService inventoryService;
    private final CurrentUserService currentUserService;

    public InventoryController(InventoryService inventoryService, CurrentUserService currentUserService) {
        this.inventoryService = inventoryService;
        this.currentUserService = currentUserService;
    }

    public record StockUpdateRequest(@Min(0) int newStock, @NotBlank String reason, LocalDate effectiveDate) {}
    public record LayoutRequest(@NotBlank String name, @NotBlank String style, @Min(0) int seatedCapacity, @Min(0) int standingCapacity, boolean accessible) {}
    public record LifecycleRequest(@NotBlank String status) {}
    public record ParentLinkRequest(@NotNull UUID parentResourceId) {}

    @GetMapping("/api/v1/availability/rooms/stay")
    public ApiResponse<InventoryService.StayAvailabilityResult> checkRoomStay(
            @RequestParam UUID resourceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam(defaultValue = "1") int rooms
    ) {
        return ApiResponse.ok(inventoryService.checkRoomStay(resourceId, checkIn, checkOut, rooms));
    }

    @GetMapping("/api/v1/availability/public-calendar/{resourceId}")
    public ApiResponse<InventoryService.PublicResourceProjection> publicCalendar(
            @PathVariable UUID resourceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        Instant safeFrom = from != null ? from : Instant.now().minus(1, ChronoUnit.DAYS);
        Instant safeTo = to != null ? to : Instant.now().plus(60, ChronoUnit.DAYS);
        return ApiResponse.ok(inventoryService.getPublicProjection(resourceId, safeFrom, safeTo));
    }

    @GetMapping("/api/v1/availability/resources/{resourceId}/layouts")
    public ApiResponse<List<InventoryService.ResourceLayoutDto>> listLayouts(@PathVariable UUID resourceId) {
        return ApiResponse.ok(inventoryService.listLayouts(resourceId));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/availability/resources/{resourceId}/layouts")
    public ResponseEntity<ApiResponse<InventoryService.ResourceLayoutDto>> addLayout(
            @PathVariable UUID resourceId, @Valid @RequestBody LayoutRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                inventoryService.addLayout(currentUserService.requireUser(), resourceId,
                        req.name(), req.style(), req.seatedCapacity(), req.standingCapacity(), req.accessible())));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PatchMapping("/api/v1/vendor/availability/resources/{resourceId}/stock")
    public ApiResponse<Map<String, Integer>> updateStock(
            @PathVariable UUID resourceId, @Valid @RequestBody StockUpdateRequest req) {
        int stock = inventoryService.updateStockSafely(currentUserService.requireUser(),
                resourceId, req.newStock(), req.reason(), req.effectiveDate());
        return ApiResponse.ok(Map.of("totalCapacity", stock), "Stock updated with revision audit.");
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PatchMapping("/api/v1/vendor/availability/resources/{resourceId}/lifecycle")
    public ApiResponse<Void> updateLifecycle(
            @PathVariable UUID resourceId, @Valid @RequestBody LifecycleRequest req) {
        inventoryService.setLifecycleStatus(currentUserService.requireUser(), resourceId, req.status().toUpperCase());
        return ApiResponse.ok(null, "Resource lifecycle updated.");
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/availability/resources/{resourceId}/verify")
    public ApiResponse<Void> verifyCalendar(@PathVariable UUID resourceId) {
        inventoryService.verifyCalendarNow(currentUserService.requireUser(), resourceId);
        return ApiResponse.ok(null, "Calendar freshness verified.");
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/availability/resources/{resourceId}/parent-partition")
    public ApiResponse<Void> linkParent(@PathVariable UUID resourceId, @Valid @RequestBody ParentLinkRequest req) {
        inventoryService.linkParentPartition(currentUserService.requireUser(), resourceId, req.parentResourceId());
        return ApiResponse.ok(null, "Shared physical space partition linked.");
    }
}
