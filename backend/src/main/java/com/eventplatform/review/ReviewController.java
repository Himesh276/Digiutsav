package com.eventplatform.review;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuditService;
import com.eventplatform.shared.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class ReviewController {

    private final JdbcClient jdbc;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public ReviewController(JdbcClient jdbc, CurrentUserService currentUserService, AuditService auditService) {
        this.jdbc = jdbc;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    public record CreateReviewRequest(
            @NotNull UUID bookingId,
            @Min(1) @Max(5) int rating,
            @Min(1) @Max(5) Integer punctualityRating,
            @Min(1) @Max(5) Integer qualityRating,
            @Min(1) @Max(5) Integer valueRating,
            String title,
            @NotBlank String comment
    ) {}

    public record CreateDisputeRequest(
            @NotNull UUID bookingId, @NotBlank String category,
            @NotBlank String subject, @NotBlank String description
    ) {}

    @GetMapping("/api/v1/reviews/vendor/{vendorId}")
    public ApiResponse<List<Map<String, Object>>> vendorReviews(@PathVariable UUID vendorId) {
        return ApiResponse.ok(jdbc.sql("""
                SELECT r.id, r.booking_id, u.full_name AS reviewer_name, r.rating,
                       r.punctuality_rating, r.quality_rating, r.value_rating,
                       r.title, r.comment, r.vendor_reply, r.created_at
                FROM reviews r JOIN users u ON u.id = r.customer_user_id
                WHERE r.vendor_id = :vid AND r.moderation_status = 'PUBLISHED'
                ORDER BY r.created_at DESC
                """).param("vid", vendorId).query().listOfRows());
    }

    @PostMapping("/api/v1/reviews")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, UUID>>> createReview(@Valid @RequestBody CreateReviewRequest req) {
        UUID userId = currentUserService.requireUserId();
        var booking = jdbc.sql("SELECT vendor_id, customer_user_id, status FROM bookings WHERE id = :id")
                .param("id", req.bookingId()).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Booking"));
        if (!userId.equals(booking.get("customer_user_id"))) {
            throw AppException.forbidden("Only the customer who made this booking can review it.");
        }
        String st = String.valueOf(booking.get("status"));
        if (!List.of("CONFIRMED", "IN_PROGRESS", "COMPLETED").contains(st)) {
            throw AppException.badRequest("BOOKING_NOT_VERIFIED", "Only verified confirmed or completed bookings can be reviewed.");
        }
        UUID vendorId = (UUID) booking.get("vendor_id");
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO reviews (id, booking_id, vendor_id, customer_user_id, rating, punctuality_rating, quality_rating, value_rating, title, comment)
                VALUES (:id, :bid, :vid, :uid, :r, :pr, :qr, :vr, :title, :comment)
                """)
                .param("id", id).param("bid", req.bookingId()).param("vid", vendorId).param("uid", userId)
                .param("r", req.rating()).param("pr", req.punctualityRating()).param("qr", req.qualityRating())
                .param("vr", req.valueRating()).param("title", req.title()).param("comment", req.comment()).update();

        // Recalculate vendor rating average from real published reviews only
        jdbc.sql("""
                UPDATE vendors v
                SET rating_avg = COALESCE((SELECT ROUND(AVG(r.rating)::numeric, 2) FROM reviews r WHERE r.vendor_id = v.id AND r.moderation_status = 'PUBLISHED'), 0),
                    review_count = (SELECT COUNT(1) FROM reviews r WHERE r.vendor_id = v.id AND r.moderation_status = 'PUBLISHED'),
                    updated_at = NOW()
                WHERE v.id = :vid
                """).param("vid", vendorId).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("id", id), "Verified review published."));
    }

    @PostMapping("/api/v1/disputes")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> raiseDispute(@Valid @RequestBody CreateDisputeRequest req) {
        UUID userId = currentUserService.requireUserId();
        UUID vendorId = jdbc.sql("SELECT vendor_id FROM bookings WHERE id = :id").param("id", req.bookingId())
                .query(UUID.class).optional().orElseThrow(() -> AppException.notFound("Booking"));
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO disputes (id, booking_id, vendor_id, raised_by_user_id, category, subject, description)
                VALUES (:id, :bid, :vid, :uid, :cat, :subj, :desc)
                """)
                .param("id", id).param("bid", req.bookingId()).param("vid", vendorId).param("uid", userId)
                .param("cat", req.category().toUpperCase()).param("subj", req.subject()).param("desc", req.description()).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("id", id), "Support ticket created."));
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/disputes")
    public ApiResponse<List<Map<String, Object>>> adminDisputes() {
        return ApiResponse.ok(jdbc.sql("""
                SELECT d.id, d.booking_id, v.business_name AS vendor_name, u.full_name AS raised_by,
                       d.category, d.subject, d.description, d.status, d.resolution_notes, d.created_at
                FROM disputes d
                JOIN vendors v ON v.id = d.vendor_id
                JOIN users u ON u.id = d.raised_by_user_id
                ORDER BY d.created_at DESC
                """).query().listOfRows());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/disputes/{id}/resolve")
    public ApiResponse<Void> resolveDispute(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        var actor = currentUserService.requireUser();
        jdbc.sql("UPDATE disputes SET status = 'RESOLVED', resolution_notes = :notes, resolved_by = :by, updated_at = NOW() WHERE id = :id")
                .param("id", id).param("notes", body.getOrDefault("resolutionNotes", "Resolved by admin"))
                .param("by", actor.userId()).update();
        auditService.record(actor, "DISPUTE_RESOLVED", "DISPUTE", id.toString(), "Resolved customer dispute", "{}");
        return ApiResponse.ok(null);
    }
}
