package com.eventplatform.booking;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class ReservationWorkflowController {

    private final ReservationWorkflowService workflow;
    private final CurrentUserService currentUser;

    public ReservationWorkflowController(ReservationWorkflowService workflow, CurrentUserService currentUser) {
        this.workflow = workflow;
        this.currentUser = currentUser;
    }

    public record DecisionRequest(String reason) {}
    public record RescheduleRequest(
            UUID targetResourceId, @NotNull Instant newStartAt, @NotNull Instant newEndAt,
            @Min(1) int quantity, @NotBlank String reason
    ) {}

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/bookings/{bookingId}/confirm")
    public ApiResponse<Map<String, Object>> confirm(
            @PathVariable UUID bookingId, @RequestBody(required = false) DecisionRequest req) {
        return ApiResponse.ok(workflow.confirmByVendor(
                currentUser.requireUser(), bookingId, req != null ? req.reason() : null),
                "Reservation confirmed (no payment collected).");
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/bookings/{bookingId}/decline")
    public ApiResponse<Map<String, Object>> decline(
            @PathVariable UUID bookingId, @Valid @RequestBody DecisionRequest req) {
        return ApiResponse.ok(workflow.declineByVendor(
                currentUser.requireUser(), bookingId, req.reason() == null ? "Declined by vendor" : req.reason()),
                "Reservation declined and capacity released.");
    }

    @PostMapping("/api/v1/bookings/{bookingId}/cancel-idempotent")
    public ApiResponse<Map<String, Object>> cancelIdempotent(
            @PathVariable UUID bookingId, @RequestBody(required = false) DecisionRequest req) {
        return ApiResponse.ok(workflow.cancelIdempotently(
                currentUser.requireUser(), bookingId, req != null && req.reason() != null ? req.reason() : "Cancelled"));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/bookings/{bookingId}/reschedule")
    public ApiResponse<Map<String, Object>> reschedule(
            @PathVariable UUID bookingId, @Valid @RequestBody RescheduleRequest req) {
        return ApiResponse.ok(workflow.rescheduleAtomically(
                currentUser.requireUser(), bookingId, req.targetResourceId(),
                req.newStartAt(), req.newEndAt(), req.quantity(), req.reason()),
                "Booking rescheduled atomically.");
    }

    @GetMapping("/api/v1/bookings/{bookingId}/history")
    public ApiResponse<List<ReservationWorkflowService.HistoryEventDto>> history(@PathVariable UUID bookingId) {
        return ApiResponse.ok(workflow.getHistory(currentUser.requireUser(), bookingId));
    }
}
