package com.eventplatform.booking;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class BookingController {

    private final BookingService bookingService;
    private final CurrentUserService currentUserService;

    public BookingController(BookingService bookingService, CurrentUserService currentUserService) {
        this.bookingService = bookingService;
        this.currentUserService = currentUserService;
    }

    public record HoldRequest(
            UUID eventId,
            @NotNull UUID resourceId,
            UUID packageId,
            @NotNull Instant startAt,
            @NotNull Instant endAt,
            String slotLabel,
            @Min(1) int requestedQuantity,
            Integer guestCount,
            String specialRequests
    ) {}

    public record OfflineBookingRequest(
            @NotNull UUID resourceId,
            @NotNull Instant startAt,
            @NotNull Instant endAt,
            String slotLabel,
            @Min(1) int requestedQuantity,
            Integer guestCount,
            @NotBlank String customerName,
            String customerPhone,
            @Min(0) long vendorAmountPaise,
            @Min(0) long advancePaidPaise,
            String notes
    ) {}

    public record QuotationCreateRequest(
            UUID eventId, UUID vendorId, @NotNull UUID categoryId,
            @NotBlank String title, @NotBlank String city, @NotNull LocalDate eventDate,
            @Min(1) int guestCount, Long budgetPaise, @NotBlank String requirements, boolean reverseBrief
    ) {}

    public record QuotationRespondRequest(
            @Min(1) long quotedAmountPaise, @NotBlank String scopeSummary, LocalDate validUntil
    ) {}

    @PostMapping("/api/v1/bookings/hold")
    public ResponseEntity<ApiResponse<BookingService.BookingDto>> createHold(@Valid @RequestBody HoldRequest req) {
        var b = bookingService.createOnlineHold(currentUserService.requireUser(),
                new BookingService.CreateHoldCommand(req.eventId(), req.resourceId(), req.packageId(),
                        req.startAt(), req.endAt(), req.slotLabel(), req.requestedQuantity(),
                        req.guestCount(), req.specialRequests()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(b, "Resource temporarily held. Complete payment before hold expires."));
    }

    @GetMapping("/api/v1/bookings/mine")
    public ApiResponse<List<BookingService.BookingDto>> myBookings() {
        return ApiResponse.ok(bookingService.listForCustomer(currentUserService.requireUserId()));
    }

    @GetMapping("/api/v1/bookings/{bookingId}")
    public ApiResponse<BookingService.BookingDto> getBooking(@PathVariable UUID bookingId) {
        return ApiResponse.ok(bookingService.getByIdForActor(currentUserService.requireUser(), bookingId));
    }

    @PostMapping("/api/v1/bookings/{bookingId}/cancel")
    public ApiResponse<BookingService.BookingDto> cancel(
            @PathVariable UUID bookingId, @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.getOrDefault("reason", "Cancelled by user") : "Cancelled by user";
        return ApiResponse.ok(bookingService.cancelBooking(currentUserService.requireUser(), bookingId, reason),
                "Booking cancelled and resource capacity restored.");
    }

    // Vendor portal bookings (unified online + offline)
    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/bookings")
    public ApiResponse<List<BookingService.BookingDto>> vendorBookings(@RequestParam(required = false) UUID vendorId) {
        return ApiResponse.ok(bookingService.listForVendor(currentUserService.requireUser(), vendorId));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/bookings/offline")
    public ResponseEntity<ApiResponse<BookingService.BookingDto>> offlineBooking(
            @RequestParam(required = false) UUID vendorId,
            @Valid @RequestBody OfflineBookingRequest req) {
        var b = bookingService.createOfflineBooking(currentUserService.requireUser(), vendorId,
                new BookingService.CreateOfflineBookingCommand(req.resourceId(), req.startAt(), req.endAt(),
                        req.slotLabel(), req.requestedQuantity(), req.guestCount(),
                        req.customerName(), req.customerPhone(), req.vendorAmountPaise(),
                        req.advancePaidPaise(), req.notes()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(b, "Offline booking recorded and availability blocked in real time."));
    }

    // Quotations & Reverse Marketplace
    @PostMapping("/api/v1/quotations")
    public ResponseEntity<ApiResponse<BookingService.QuotationRequestDto>> createQuotation(
            @Valid @RequestBody QuotationCreateRequest req) {
        var q = bookingService.createQuotationRequest(currentUserService.requireUser(),
                req.eventId(), req.vendorId(), req.categoryId(), req.title(), req.city(),
                req.eventDate(), req.guestCount(), req.budgetPaise(), req.requirements(), req.reverseBrief());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(q));
    }

    @GetMapping("/api/v1/quotations/mine")
    public ApiResponse<List<BookingService.QuotationRequestDto>> myQuotations() {
        return ApiResponse.ok(bookingService.listCustomerQuotations(currentUserService.requireUserId()));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/quotations")
    public ApiResponse<List<BookingService.QuotationRequestDto>> vendorQuotations(
            @RequestParam(required = false) UUID vendorId) {
        return ApiResponse.ok(bookingService.listVendorQuotations(currentUserService.requireUser(), vendorId));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/quotations/{requestId}/respond")
    public ResponseEntity<ApiResponse<BookingService.QuotationResponseDto>> respond(
            @RequestParam(required = false) UUID vendorId,
            @PathVariable UUID requestId,
            @Valid @RequestBody QuotationRespondRequest req) {
        var resp = bookingService.respondToQuotation(currentUserService.requireUser(), vendorId,
                requestId, req.quotedAmountPaise(), req.scopeSummary(), req.validUntil());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(resp));
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/bookings")
    public ApiResponse<List<BookingService.BookingDto>> adminBookings() {
        return ApiResponse.ok(bookingService.listAllForAdmin());
    }
}
