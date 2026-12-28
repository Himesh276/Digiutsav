package com.eventplatform.ops;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuditService;
import com.eventplatform.shared.CurrentUserService;
import com.eventplatform.vendor.VendorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Phase 1.05/1.07 & Phase 7 Operations:
 * - In-app notifications & preferences
 * - Single-use expiring vendor staff invitations
 * - Support tickets with ownership check & INTERNAL_NOTE vs PUBLIC_REPLY separation
 * - City activation controls & emergency kill switches
 */
@RestController
public class OperationsController {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcClient jdbc;
    private final CurrentUserService currentUser;
    private final VendorService vendorService;
    private final AuditService auditService;

    public OperationsController(JdbcClient jdbc, CurrentUserService currentUser,
                                VendorService vendorService, AuditService auditService) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.vendorService = vendorService;
        this.auditService = auditService;
    }

    public record PrefsRequest(boolean inAppEnabled, boolean emailEnabled, boolean remindersEnabled, boolean marketingEnabled) {}
    public record InviteRequest(@NotBlank @Email String contactEmail, @NotBlank String roleTitle) {}
    public record TicketRequest(UUID bookingId, @NotBlank String category, @NotBlank String subject, @NotBlank String body) {}
    public record TicketReplyRequest(String visibility, @NotBlank String body) {}

    // Notifications (7.08, 7.10)
    @GetMapping("/api/v1/notifications")
    public ApiResponse<List<Map<String, Object>>> myNotifications() {
        return ApiResponse.ok(jdbc.sql("""
                SELECT id, category, title, body, link_url, is_read, created_at
                FROM in_app_notifications WHERE user_id = :uid ORDER BY created_at DESC LIMIT 50
                """).param("uid", currentUser.requireUserId()).query().listOfRows());
    }

    @PostMapping("/api/v1/notifications/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable UUID id) {
        jdbc.sql("UPDATE in_app_notifications SET is_read = TRUE WHERE id = :id AND user_id = :uid")
                .param("id", id).param("uid", currentUser.requireUserId()).update();
        return ApiResponse.ok(null);
    }

    @GetMapping("/api/v1/notifications/preferences")
    public ApiResponse<Map<String, Object>> getPrefs() {
        var row = jdbc.sql("SELECT in_app_enabled, email_enabled, reminders_enabled, marketing_enabled FROM user_notification_preferences WHERE user_id = :uid")
                .param("uid", currentUser.requireUserId()).query().listOfRows().stream().findFirst();
        return ApiResponse.ok(row.orElse(Map.of(
                "in_app_enabled", true, "email_enabled", false, "reminders_enabled", true, "marketing_enabled", false)));
    }

    @PutMapping("/api/v1/notifications/preferences")
    public ApiResponse<Void> updatePrefs(@RequestBody PrefsRequest req) {
        jdbc.sql("""
                INSERT INTO user_notification_preferences (user_id, in_app_enabled, email_enabled, reminders_enabled, marketing_enabled, updated_at)
                VALUES (:uid, :ia, :em, :rm, :mk, NOW())
                ON CONFLICT (user_id) DO UPDATE
                SET in_app_enabled = EXCLUDED.in_app_enabled,
                    email_enabled = EXCLUDED.email_enabled,
                    reminders_enabled = EXCLUDED.reminders_enabled,
                    marketing_enabled = EXCLUDED.marketing_enabled,
                    updated_at = NOW()
                """)
                .param("uid", currentUser.requireUserId())
                .param("ia", req.inAppEnabled()).param("em", req.emailEnabled())
                .param("rm", req.remindersEnabled()).param("mk", req.marketingEnabled()).update();
        return ApiResponse.ok(null, "Notification preferences saved.");
    }

    // Staff invitations (1.07)
    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/staff/invitations")
    public ResponseEntity<ApiResponse<Map<String, Object>>> inviteStaff(
            @RequestParam(required = false) UUID vendorId, @Valid @RequestBody InviteRequest req) {
        var actor = currentUser.requireUser();
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        byte[] raw = new byte[24];
        RANDOM.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        String hash = sha256(token);
        UUID id = UUID.randomUUID();
        OffsetDateTime expires = OffsetDateTime.now(ZoneOffset.UTC).plusDays(7);

        jdbc.sql("""
                INSERT INTO vendor_staff_invitations (id, vendor_id, contact_email, role_title, token_hash, invited_by, expires_at)
                VALUES (:id, :vid, :email, :role, :hash, :by, :exp)
                """)
                .param("id", id).param("vid", owned).param("email", req.contactEmail().toLowerCase())
                .param("role", req.roleTitle()).param("hash", hash).param("by", actor.userId()).param("exp", expires).update();
        auditService.record(actor, "STAFF_INVITED", "VENDOR_INVITE", id.toString(),
                "Invited staff member to vendor workspace", "{}");
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                Map.of("id", id, "contactEmail", req.contactEmail(), "status", "PENDING", "expiresAt", expires)));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/staff/invitations")
    public ApiResponse<List<Map<String, Object>>> listInvites(@RequestParam(required = false) UUID vendorId) {
        UUID owned = vendorService.requireOwnedVendorId(currentUser.requireUser(), vendorId);
        return ApiResponse.ok(jdbc.sql("""
                SELECT id, contact_email, role_title, status, expires_at, created_at
                FROM vendor_staff_invitations WHERE vendor_id = :vid ORDER BY created_at DESC
                """).param("vid", owned).query().listOfRows());
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/staff/invitations/{inviteId}/revoke")
    public ApiResponse<Void> revokeInvite(@PathVariable UUID inviteId, @RequestParam(required = false) UUID vendorId) {
        var actor = currentUser.requireUser();
        UUID owned = vendorService.requireOwnedVendorId(actor, vendorId);
        int updated = jdbc.sql("UPDATE vendor_staff_invitations SET status = 'REVOKED', updated_at = NOW() WHERE id = :id AND vendor_id = :vid")
                .param("id", inviteId).param("vid", owned).update();
        if (updated == 0) throw AppException.notFound("Invitation");
        auditService.record(actor, "STAFF_INVITE_REVOKED", "VENDOR_INVITE", inviteId.toString(),
                "Revoked pending staff invitation", "{}");
        return ApiResponse.ok(null);
    }

    // Support tickets (7.06, 7.07)
    @PostMapping("/api/v1/support/tickets")
    public ResponseEntity<ApiResponse<Map<String, Object>>> openTicket(@Valid @RequestBody TicketRequest req) {
        var actor = currentUser.requireUser();
        if (req.bookingId() != null) {
            var bk = jdbc.sql("SELECT customer_user_id, vendor_id FROM bookings WHERE id = :id")
                    .param("id", req.bookingId()).query().listOfRows().stream().findFirst()
                    .orElseThrow(() -> AppException.notFound("Booking"));
            boolean allowed = actor.isAdmin() || actor.userId().equals(bk.get("customer_user_id"));
            if (!allowed) {
                try {
                    vendorService.requireOwnedVendorId(actor, (UUID) bk.get("vendor_id"));
                    allowed = true;
                } catch (AppException ignored) {}
            }
            if (!allowed) {
                throw AppException.forbidden("You cannot attach another user's booking to a support ticket.");
            }
        }
        UUID id = UUID.randomUUID();
        String ref = "SUP-" + (100000 + RANDOM.nextInt(900000));
        jdbc.sql("""
                INSERT INTO support_tickets (id, ticket_reference, booking_id, created_by, category, subject, status)
                VALUES (:id, :ref, :bid, :uid, :cat, :subj, 'OPEN')
                """)
                .param("id", id).param("ref", ref).param("bid", req.bookingId()).param("uid", actor.userId())
                .param("cat", req.category()).param("subj", req.subject()).update();
        jdbc.sql("INSERT INTO support_ticket_messages (id, ticket_id, sender_id, visibility, body) VALUES (:id, :tid, :sid, 'PUBLIC_REPLY', :body)")
                .param("id", UUID.randomUUID()).param("tid", id).param("sid", actor.userId()).param("body", req.body()).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("id", id, "ticketReference", ref)));
    }

    @GetMapping("/api/v1/support/tickets/mine")
    public ApiResponse<List<Map<String, Object>>> myTickets() {
        return ApiResponse.ok(jdbc.sql("""
                SELECT id, ticket_reference, booking_id, category, priority, subject, status, resolution_text, created_at
                FROM support_tickets WHERE created_by = :uid ORDER BY created_at DESC
                """).param("uid", currentUser.requireUserId()).query().listOfRows());
    }

    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/support/tickets")
    public ApiResponse<List<Map<String, Object>>> adminTickets() {
        return ApiResponse.ok(jdbc.sql("""
                SELECT st.id, st.ticket_reference, st.booking_id, u.full_name AS reporter,
                       st.category, st.priority, st.subject, st.status, st.resolution_text, st.created_at
                FROM support_tickets st JOIN users u ON u.id = st.created_by ORDER BY st.created_at DESC
                """).query().listOfRows());
    }

    @PostMapping("/api/v1/support/tickets/{ticketId}/messages")
    public ResponseEntity<ApiResponse<Void>> replyTicket(
            @PathVariable UUID ticketId, @Valid @RequestBody TicketReplyRequest req) {
        var actor = currentUser.requireUser();
        var t = jdbc.sql("SELECT created_by FROM support_tickets WHERE id = :id")
                .param("id", ticketId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Support ticket"));
        if (!actor.isAdmin() && !actor.userId().equals(t.get("created_by"))) {
            throw AppException.forbidden("Access denied to this support ticket.");
        }
        String vis = ("INTERNAL_NOTE".equalsIgnoreCase(req.visibility()) && actor.isAdmin())
                ? "INTERNAL_NOTE" : "PUBLIC_REPLY";
        jdbc.sql("INSERT INTO support_ticket_messages (id, ticket_id, sender_id, visibility, body) VALUES (:id, :tid, :sid, :vis, :body)")
                .param("id", UUID.randomUUID()).param("tid", ticketId).param("sid", actor.userId())
                .param("vis", vis).param("body", req.body()).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(null));
    }

    // Cities activation control (7.03)
    @GetMapping("/api/v1/public/cities")
    public ApiResponse<List<Map<String, Object>>> activeCities() {
        return ApiResponse.ok(jdbc.sql("SELECT slug, name, state FROM cities WHERE active = TRUE ORDER BY sort_order, name")
                .query().listOfRows());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/cities/{slug}")
    public ApiResponse<Void> toggleCity(@PathVariable String slug, @RequestBody Map<String, Object> body) {
        boolean active = Boolean.TRUE.equals(body.get("active"));
        var actor = currentUser.requireUser();
        int updated = jdbc.sql("UPDATE cities SET active = :act WHERE slug = :slug")
                .param("act", active).param("slug", slug).update();
        if (updated == 0) throw AppException.notFound("City");
        auditService.record(actor, "CITY_TOGGLED", "CITY", slug, "Set active=" + active, "{}");
        return ApiResponse.ok(null);
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
