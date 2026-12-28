package com.eventplatform.quote;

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
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class EnquiryQuoteController {

    private final EnquiryQuoteService service;
    private final CurrentUserService currentUser;

    public EnquiryQuoteController(EnquiryQuoteService service, CurrentUserService currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    public record CreateEnquiryRequest(
            String clientRequestId, UUID eventId, @NotNull UUID vendorId, UUID resourceId,
            @NotNull Instant eventStartAt, @NotNull Instant eventEndAt, String slotLabel,
            @Min(0) Integer roomQuantity, @Min(1) int guestCount, String notes
    ) {}

    public record PostMessageRequest(String visibility, @NotBlank String body) {}
    public record DeclineRequest(@NotBlank String reason) {}
    public record IssueQuoteRequest(
            @NotNull Instant validUntil, String exclusionsSummary, String cancellationTerms,
            String changeSummary, @NotNull List<EnquiryQuoteService.LineItemInput> lineItems
    ) {}

    @PostMapping("/api/v1/enquiries")
    public ResponseEntity<ApiResponse<EnquiryQuoteService.EnquiryDto>> createEnquiry(@Valid @RequestBody CreateEnquiryRequest req) {
        var created = service.createEnquiry(currentUser.requireUser(), req.clientRequestId(), req.eventId(),
                req.vendorId(), req.resourceId(), req.eventStartAt(), req.eventEndAt(),
                req.slotLabel(), req.roomQuantity() == null ? 0 : req.roomQuantity(), req.guestCount(), req.notes());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created, "Enquiry sent. Dates remain open until a hold succeeds."));
    }

    @GetMapping("/api/v1/enquiries/mine")
    public ApiResponse<List<EnquiryQuoteService.EnquiryDto>> myEnquiries() {
        return ApiResponse.ok(service.listCustomerEnquiries(currentUser.requireUserId()));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/enquiries")
    public ApiResponse<List<EnquiryQuoteService.EnquiryDto>> vendorEnquiries(@RequestParam(required = false) UUID vendorId) {
        return ApiResponse.ok(service.listVendorEnquiries(currentUser.requireUser(), vendorId));
    }

    @GetMapping("/api/v1/enquiries/{enquiryId}/messages")
    public ApiResponse<List<EnquiryQuoteService.EnquiryMessageDto>> listMessages(@PathVariable UUID enquiryId) {
        return ApiResponse.ok(service.listMessages(currentUser.requireUser(), enquiryId));
    }

    @PostMapping("/api/v1/enquiries/{enquiryId}/messages")
    public ResponseEntity<ApiResponse<EnquiryQuoteService.EnquiryMessageDto>> postMessage(
            @PathVariable UUID enquiryId, @Valid @RequestBody PostMessageRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                service.postMessage(currentUser.requireUser(), enquiryId, req.visibility(), req.body())));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/enquiries/{enquiryId}/decline")
    public ApiResponse<EnquiryQuoteService.EnquiryDto> decline(
            @PathVariable UUID enquiryId, @Valid @RequestBody DeclineRequest req) {
        return ApiResponse.ok(service.declineEnquiry(currentUser.requireUser(), enquiryId, req.reason()));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/enquiries/{enquiryId}/quotes")
    public ResponseEntity<ApiResponse<EnquiryQuoteService.QuoteDto>> issueQuote(
            @PathVariable UUID enquiryId, @Valid @RequestBody IssueQuoteRequest req) {
        var q = service.issueQuoteVersion(currentUser.requireUser(), enquiryId, req.validUntil(),
                req.exclusionsSummary(), req.cancellationTerms(), req.changeSummary(), req.lineItems());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(q, "Itemized quote sent."));
    }

    @GetMapping("/api/v1/enquiries/{enquiryId}/quotes")
    public ApiResponse<List<EnquiryQuoteService.QuoteDto>> listQuotes(@PathVariable UUID enquiryId) {
        return ApiResponse.ok(service.listQuotesForEnquiry(currentUser.requireUser(), enquiryId));
    }

    @GetMapping("/api/v1/quotes/{quoteId}")
    public ApiResponse<EnquiryQuoteService.QuoteDto> getQuote(@PathVariable UUID quoteId) {
        return ApiResponse.ok(service.getQuote(currentUser.requireUser(), quoteId));
    }

    @PostMapping("/api/v1/quotes/{quoteId}/accept")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acceptQuote(
            @PathVariable UUID quoteId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.acceptQuoteAndHold(currentUser.requireUser(), quoteId, idempotencyKey)));
    }
}
