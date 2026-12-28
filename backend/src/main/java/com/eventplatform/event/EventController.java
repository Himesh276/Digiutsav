package com.eventplatform.event;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.AppException;
import com.eventplatform.shared.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class EventController {

    private final JdbcClient jdbc;
    private final CurrentUserService currentUserService;

    public EventController(JdbcClient jdbc, CurrentUserService currentUserService) {
        this.jdbc = jdbc;
        this.currentUserService = currentUserService;
    }

    public record EventSummaryDto(
            UUID id, String title, String eventType, String city,
            LocalDate startDate, LocalDate endDate, int guestCount,
            long totalBudgetPaise, long totalExpensePaise, long bookedPaise,
            String status, boolean plannerManaged, String clientName
    ) {}

    public record CreateEventRequest(
            @NotBlank String title, @NotBlank String eventType, @NotBlank String city,
            @NotNull LocalDate startDate, @NotNull LocalDate endDate,
            @Min(1) int guestCount, @Min(0) long totalBudgetPaise, String notes,
            boolean plannerManaged, String clientName, String clientPhone
    ) {}

    public record CeremonyRequest(@NotBlank String name, @NotNull LocalDate ceremonyDate, String venueNotes, Integer guestCount) {}
    public record TaskRequest(@NotBlank String title, String assigneeName, LocalDate dueDate, String priority) {}
    public record ExpenseRequest(@NotBlank String category, @NotBlank String title, @Min(1) long amountPaise, @Min(0) long paidPaise, @NotNull LocalDate expenseDate, String notes) {}
    public record GuestRequest(@NotBlank String fullName, String phone, String email, @Min(1) int partySize, String groupLabel, String accommodationNote) {}
    public record CollaboratorRequest(@NotBlank String email, @NotBlank String role) {}

    @GetMapping("/api/v1/events")
    public ApiResponse<List<EventSummaryDto>> myEvents() {
        var user = currentUserService.requireUser();
        return ApiResponse.ok(jdbc.sql("""
                SELECT e.id, e.title, e.event_type, e.city, e.start_date, e.end_date, e.guest_count,
                       e.total_budget_paise, e.status, e.is_planner_managed, e.client_name,
                       COALESCE((SELECT SUM(ex.amount_paise) FROM event_expenses ex WHERE ex.event_id = e.id), 0) AS exp_total,
                       COALESCE((SELECT SUM(b.total_customer_paise) FROM bookings b WHERE b.event_id = e.id AND b.status NOT IN ('CANCELLED','EXPIRED','FAILED')), 0) AS booked_total
                FROM events e
                WHERE e.owner_user_id = :uid
                   OR EXISTS (SELECT 1 FROM event_collaborators ec WHERE ec.event_id = e.id AND LOWER(ec.email) = LOWER(:email))
                ORDER BY e.start_date ASC
                """)
                .param("uid", user.userId()).param("email", user.email())
                .query((rs, rn) -> new EventSummaryDto(
                        rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("event_type"),
                        rs.getString("city"), rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class), rs.getInt("guest_count"),
                        rs.getLong("total_budget_paise"), rs.getLong("exp_total"), rs.getLong("booked_total"),
                        rs.getString("status"), rs.getBoolean("is_planner_managed"), rs.getString("client_name")))
                .list());
    }

    @PostMapping("/api/v1/events")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createEvent(@Valid @RequestBody CreateEventRequest req) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO events (id, owner_user_id, title, event_type, city, start_date, end_date,
                    guest_count, total_budget_paise, notes, is_planner_managed, client_name, client_phone)
                VALUES (:id, :uid, :title, :type, :city, :start, :end, :guests, :budget, :notes, :planner, :client, :cphone)
                """)
                .param("id", id).param("uid", currentUserService.requireUserId())
                .param("title", req.title()).param("type", req.eventType()).param("city", req.city())
                .param("start", req.startDate()).param("end", req.endDate()).param("guests", req.guestCount())
                .param("budget", req.totalBudgetPaise()).param("notes", req.notes())
                .param("planner", req.plannerManaged()).param("client", req.clientName()).param("cphone", req.clientPhone())
                .update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("id", id, "title", req.title())));
    }

    @GetMapping("/api/v1/events/{eventId}")
    public ApiResponse<Map<String, Object>> eventWorkspace(@PathVariable UUID eventId) {
        requireAccess(eventId);
        var event = jdbc.sql("SELECT id, title, event_type, city, start_date, end_date, guest_count, total_budget_paise, notes, status, is_planner_managed, client_name FROM events WHERE id = :id")
                .param("id", eventId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Event"));
        var ceremonies = jdbc.sql("SELECT id, name, ceremony_date, venue_notes, guest_count FROM event_ceremonies WHERE event_id = :id ORDER BY ceremony_date, sort_order")
                .param("id", eventId).query().listOfRows();
        var tasks = jdbc.sql("SELECT id, title, assignee_name, due_date, priority, status FROM event_tasks WHERE event_id = :id ORDER BY created_at DESC")
                .param("id", eventId).query().listOfRows();
        var expenses = jdbc.sql("SELECT id, category, title, amount_paise, paid_paise, expense_date, notes FROM event_expenses WHERE event_id = :id ORDER BY expense_date DESC")
                .param("id", eventId).query().listOfRows();
        var guests = jdbc.sql("SELECT id, full_name, phone, email, party_size, group_label, rsvp_status, accommodation_note, invite_token FROM event_guests WHERE event_id = :id ORDER BY full_name")
                .param("id", eventId).query().listOfRows();
        var collaborators = jdbc.sql("SELECT id, email, role FROM event_collaborators WHERE event_id = :id")
                .param("id", eventId).query().listOfRows();
        return ApiResponse.ok(Map.of(
                "event", event, "ceremonies", ceremonies, "tasks", tasks,
                "expenses", expenses, "guests", guests, "collaborators", collaborators));
    }

    @PostMapping("/api/v1/events/{eventId}/ceremonies")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> addCeremony(@PathVariable UUID eventId, @Valid @RequestBody CeremonyRequest req) {
        requireAccess(eventId);
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO event_ceremonies (id, event_id, name, ceremony_date, venue_notes, guest_count) VALUES (:id, :eid, :name, :dt, :notes, :gc)")
                .param("id", id).param("eid", eventId).param("name", req.name()).param("dt", req.ceremonyDate())
                .param("notes", req.venueNotes()).param("gc", req.guestCount()).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("id", id)));
    }

    @PostMapping("/api/v1/events/{eventId}/tasks")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> addTask(@PathVariable UUID eventId, @Valid @RequestBody TaskRequest req) {
        requireAccess(eventId);
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO event_tasks (id, event_id, title, assignee_name, due_date, priority) VALUES (:id, :eid, :title, :asg, :due, :pri)")
                .param("id", id).param("eid", eventId).param("title", req.title()).param("asg", req.assigneeName())
                .param("due", req.dueDate()).param("pri", req.priority() == null ? "MEDIUM" : req.priority()).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("id", id)));
    }

    @PatchMapping("/api/v1/events/{eventId}/tasks/{taskId}")
    public ApiResponse<Void> updateTaskStatus(@PathVariable UUID eventId, @PathVariable UUID taskId, @RequestBody Map<String, String> body) {
        requireAccess(eventId);
        jdbc.sql("UPDATE event_tasks SET status = :st WHERE id = :tid AND event_id = :eid")
                .param("st", body.getOrDefault("status", "DONE")).param("tid", taskId).param("eid", eventId).update();
        return ApiResponse.ok(null);
    }

    @PostMapping("/api/v1/events/{eventId}/expenses")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> addExpense(@PathVariable UUID eventId, @Valid @RequestBody ExpenseRequest req) {
        requireAccess(eventId);
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO event_expenses (id, event_id, category, title, amount_paise, paid_paise, expense_date, notes) VALUES (:id, :eid, :cat, :title, :amt, :paid, :dt, :notes)")
                .param("id", id).param("eid", eventId).param("cat", req.category()).param("title", req.title())
                .param("amt", req.amountPaise()).param("paid", req.paidPaise()).param("dt", req.expenseDate()).param("notes", req.notes()).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("id", id)));
    }

    @PostMapping("/api/v1/events/{eventId}/guests")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addGuest(@PathVariable UUID eventId, @Valid @RequestBody GuestRequest req) {
        requireAccess(eventId);
        UUID id = UUID.randomUUID();
        String token = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        jdbc.sql("INSERT INTO event_guests (id, event_id, full_name, phone, email, party_size, group_label, accommodation_note, invite_token) VALUES (:id, :eid, :name, :phone, :email, :size, :grp, :acc, :tok)")
                .param("id", id).param("eid", eventId).param("name", req.fullName()).param("phone", req.phone())
                .param("email", req.email()).param("size", req.partySize()).param("grp", req.groupLabel())
                .param("acc", req.accommodationNote()).param("tok", token).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("id", id, "inviteToken", token)));
    }

    @PostMapping("/api/v1/events/{eventId}/collaborators")
    public ResponseEntity<ApiResponse<Void>> addCollaborator(@PathVariable UUID eventId, @Valid @RequestBody CollaboratorRequest req) {
        requireAccess(eventId);
        jdbc.sql("INSERT INTO event_collaborators (id, event_id, email, role) VALUES (:id, :eid, :email, :role) ON CONFLICT (event_id, email) DO UPDATE SET role = EXCLUDED.role")
                .param("id", UUID.randomUUID()).param("eid", eventId).param("email", req.email().toLowerCase()).param("role", req.role()).update();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(null));
    }

    // Public digital invitation & RSVP endpoint
    @GetMapping("/api/v1/events/rsvp/{inviteToken}")
    public ApiResponse<Map<String, Object>> getInvite(@PathVariable String inviteToken) {
        var row = jdbc.sql("""
                SELECT g.full_name, g.party_size, g.rsvp_status, e.title AS event_title, e.start_date, e.end_date, e.city
                FROM event_guests g JOIN events e ON e.id = g.event_id WHERE g.invite_token = :tok
                """)
                .param("tok", inviteToken).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> AppException.notFound("Invitation"));
        return ApiResponse.ok(row);
    }

    @PostMapping("/api/v1/events/rsvp/{inviteToken}")
    public ApiResponse<Void> respondRsvp(@PathVariable String inviteToken, @RequestBody Map<String, String> body) {
        String status = body.getOrDefault("status", "ACCEPTED").toUpperCase();
        if (!List.of("ACCEPTED", "DECLINED", "TENTATIVE").contains(status)) {
            throw AppException.badRequest("INVALID_RSVP", "Invalid RSVP response.");
        }
        int updated = jdbc.sql("UPDATE event_guests SET rsvp_status = :st WHERE invite_token = :tok")
                .param("st", status).param("tok", inviteToken).update();
        if (updated == 0) {
            throw AppException.notFound("Invitation");
        }
        return ApiResponse.ok(null, "RSVP saved.");
    }

    @PreAuthorize("hasAnyRole('PLANNER','ADMIN')")
    @GetMapping("/api/v1/planner/events")
    public ApiResponse<List<Map<String, Object>>> plannerEvents() {
        return ApiResponse.ok(jdbc.sql("""
                SELECT id, title, event_type, city, start_date, end_date, guest_count,
                       total_budget_paise, status, client_name, client_phone
                FROM events WHERE owner_user_id = :uid OR is_planner_managed = TRUE
                ORDER BY start_date ASC
                """)
                .param("uid", currentUserService.requireUserId()).query().listOfRows());
    }

    private void requireAccess(UUID eventId) {
        var user = currentUserService.requireUser();
        if (user.isAdmin()) return;
        Integer count = jdbc.sql("""
                SELECT COUNT(1) FROM events e
                WHERE e.id = :eid AND (e.owner_user_id = :uid
                    OR EXISTS (SELECT 1 FROM event_collaborators ec WHERE ec.event_id = e.id AND LOWER(ec.email) = LOWER(:email)))
                """)
                .param("eid", eventId).param("uid", user.userId()).param("email", user.email())
                .query(Integer.class).single();
        if (count == null || count == 0) {
            throw AppException.forbidden("You do not have access to this event workspace.");
        }
    }
}
