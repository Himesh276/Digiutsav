package com.eventplatform.vendor;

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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class VendorController {

    private final VendorService vendorService;
    private final CurrentUserService currentUserService;

    public VendorController(VendorService vendorService, CurrentUserService currentUserService) {
        this.vendorService = vendorService;
        this.currentUserService = currentUserService;
    }

    public record CreateVendorRequest(
            @NotBlank String businessName,
            String tagline,
            String description,
            @NotNull UUID primaryCategoryId,
            @NotBlank String city,
            String state,
            String addressLine,
            String postalCode,
            String contactEmail,
            String contactPhone,
            String gstin,
            @Min(0) long startingPricePaise,
            @Min(0) int maxGuestCapacity,
            String amenitiesJson
    ) {}

    public record KycRequest(String payoutAccountRef, String gstin) {}

    public record CreatePackageRequest(
            @NotNull UUID categoryId,
            @NotBlank String name,
            String description,
            @NotBlank String pricingModel,
            @Min(0) long pricePaise,
            Integer minGuests,
            Integer maxGuests,
            Integer durationHours,
            String inclusionsJson,
            boolean popular
    ) {}

    public record AddBranchRequest(
            @NotBlank String name, @NotBlank String city, @NotBlank String state,
            @NotBlank String addressLine, String postalCode, String phone, boolean primary
    ) {}

    public record AddStaffRequest(
            @NotBlank String fullName, @NotBlank String roleTitle, String phone, String email
    ) {}

    public record AddExpenseRequest(
            @NotBlank String category, @NotBlank String description,
            @Min(1) long amountPaise, @NotNull LocalDate expenseDate
    ) {}

    public record VerifyVendorRequest(@NotBlank String status, String notes) {}

    // Public vendor detail
    @GetMapping("/api/v1/vendors/{slug}")
    public ApiResponse<VendorService.VendorDetailDto> getPublicVendor(@PathVariable String slug) {
        return ApiResponse.ok(vendorService.getPublicBySlug(slug));
    }

    // Customer shortlist
    @GetMapping("/api/v1/customer/shortlist")
    public ApiResponse<List<VendorService.VendorSummaryDto>> listShortlist() {
        return ApiResponse.ok(vendorService.listShortlisted(currentUserService.requireUserId()));
    }

    @PostMapping("/api/v1/customer/shortlist/{vendorId}")
    public ApiResponse<Map<String, Boolean>> toggleShortlist(
            @PathVariable UUID vendorId, @RequestBody(required = false) Map<String, String> body) {
        boolean saved = vendorService.toggleShortlist(
                currentUserService.requireUserId(), vendorId, body != null ? body.get("notes") : null);
        return ApiResponse.ok(Map.of("shortlisted", saved));
    }

    // Vendor portal endpoints (strictly tenant-isolated)
    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/profile")
    public ApiResponse<VendorService.VendorDetailDto> myProfile(@RequestParam(required = false) UUID vendorId) {
        UUID owned = vendorService.requireOwnedVendorId(currentUserService.requireUser(), vendorId);
        return ApiResponse.ok(vendorService.getDetail(owned));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/onboarding")
    public ResponseEntity<ApiResponse<VendorService.VendorDetailDto>> onboard(
            @Valid @RequestBody CreateVendorRequest req) {
        var created = vendorService.registerVendor(new VendorService.CreateVendorCommand(
                req.businessName(), req.tagline(), req.description(), req.primaryCategoryId(),
                req.city(), req.state(), req.addressLine(), req.postalCode(),
                req.contactEmail(), req.contactPhone(), req.gstin(),
                req.startingPricePaise(), req.maxGuestCapacity(), req.amenitiesJson()
        ), currentUserService.requireUser());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created, "Vendor profile submitted for review."));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/kyc")
    public ApiResponse<VendorService.VendorDetailDto> submitKyc(
            @RequestParam(required = false) UUID vendorId, @RequestBody KycRequest req) {
        return ApiResponse.ok(vendorService.submitKyc(
                currentUserService.requireUser(), vendorId, req.payoutAccountRef(), req.gstin()));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/packages")
    public ResponseEntity<ApiResponse<VendorService.PackageDto>> createPackage(
            @RequestParam(required = false) UUID vendorId, @Valid @RequestBody CreatePackageRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                vendorService.createPackage(currentUserService.requireUser(), vendorId,
                        new VendorService.CreatePackageCommand(
                                req.categoryId(), req.name(), req.description(), req.pricingModel(),
                                req.pricePaise(), req.minGuests(), req.maxGuests(), req.durationHours(),
                                req.inclusionsJson(), req.popular()))));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/branches")
    public ResponseEntity<ApiResponse<VendorService.BranchDto>> addBranch(
            @RequestParam(required = false) UUID vendorId, @Valid @RequestBody AddBranchRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                vendorService.addBranch(currentUserService.requireUser(), vendorId,
                        req.name(), req.city(), req.state(), req.addressLine(),
                        req.postalCode(), req.phone(), req.primary())));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/staff")
    public ApiResponse<List<VendorService.StaffDto>> listStaff(@RequestParam(required = false) UUID vendorId) {
        return ApiResponse.ok(vendorService.listStaff(currentUserService.requireUser(), vendorId));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/staff")
    public ResponseEntity<ApiResponse<VendorService.StaffDto>> addStaff(
            @RequestParam(required = false) UUID vendorId, @Valid @RequestBody AddStaffRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                vendorService.addStaff(currentUserService.requireUser(), vendorId,
                        req.fullName(), req.roleTitle(), req.phone(), req.email())));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @GetMapping("/api/v1/vendor/expenses")
    public ApiResponse<List<VendorService.ExpenseDto>> listExpenses(@RequestParam(required = false) UUID vendorId) {
        return ApiResponse.ok(vendorService.listExpenses(currentUserService.requireUser(), vendorId));
    }

    @PreAuthorize("hasAnyRole('VENDOR','ADMIN')")
    @PostMapping("/api/v1/vendor/expenses")
    public ResponseEntity<ApiResponse<VendorService.ExpenseDto>> addExpense(
            @RequestParam(required = false) UUID vendorId, @Valid @RequestBody AddExpenseRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                vendorService.addExpense(currentUserService.requireUser(), vendorId,
                        req.category(), req.description(), req.amountPaise(), req.expenseDate())));
    }

    // Admin vendor verification
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE_ADMIN')")
    @GetMapping("/api/v1/admin/vendors")
    public ApiResponse<List<VendorService.VendorSummaryDto>> adminList(@RequestParam(required = false) String status) {
        return ApiResponse.ok(vendorService.listAllForAdmin(status));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/vendors/{vendorId}/verify")
    public ApiResponse<Void> verify(@PathVariable UUID vendorId, @Valid @RequestBody VerifyVendorRequest req) {
        vendorService.verifyVendor(currentUserService.requireUser(), vendorId, req.status(), req.notes());
        return ApiResponse.ok(null, "Vendor verification updated.");
    }
}
