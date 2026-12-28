package com.eventplatform.catalog;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
public class CatalogController {

    private final CatalogService catalogService;
    private final CurrentUserService currentUserService;

    public CatalogController(CatalogService catalogService, CurrentUserService currentUserService) {
        this.catalogService = catalogService;
        this.currentUserService = currentUserService;
    }

    public record CreateCategoryRequest(
            @NotBlank String slug,
            @NotBlank String name,
            String nameTe,
            String description,
            String iconName,
            @NotBlank String defaultResourceType,
            @NotBlank String pricingModel,
            boolean supportsMultiDay,
            boolean supportsPartialQty,
            @Min(0) int defaultBufferMins,
            int sortOrder
    ) {}

    public record AddAttributeRequest(
            @NotBlank String attributeKey,
            @NotBlank String label,
            @NotBlank String dataType,
            String optionsJson,
            boolean filterable,
            boolean required
    ) {}

    @GetMapping("/api/v1/categories")
    public ApiResponse<List<CatalogService.CategoryDto>> listCategories() {
        return ApiResponse.ok(catalogService.listCategories(false));
    }

    @GetMapping("/api/v1/categories/{slug}")
    public ApiResponse<CatalogService.CategoryDto> getCategory(@PathVariable String slug) {
        return ApiResponse.ok(catalogService.getBySlug(slug));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/categories")
    public ResponseEntity<ApiResponse<CatalogService.CategoryDto>> createCategory(
            @Valid @RequestBody CreateCategoryRequest req) {
        var created = catalogService.createCategory(
                new CatalogService.CreateCategoryCommand(
                        req.slug(), req.name(), req.nameTe(), req.description(), req.iconName(),
                        req.defaultResourceType(), req.pricingModel(), req.supportsMultiDay(),
                        req.supportsPartialQty(), req.defaultBufferMins(), req.sortOrder()),
                currentUserService.requireUser());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/categories/{categoryId}/attributes")
    public ResponseEntity<ApiResponse<CatalogService.CategoryAttributeDto>> addAttribute(
            @PathVariable UUID categoryId,
            @Valid @RequestBody AddAttributeRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                catalogService.addAttribute(categoryId, req.attributeKey(), req.label(),
                        req.dataType(), req.optionsJson(), req.filterable(), req.required())));
    }
}
