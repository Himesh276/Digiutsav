package com.eventplatform.catalog;

import com.eventplatform.shared.AppException;
import com.eventplatform.shared.AuditService;
import com.eventplatform.shared.AuthUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CatalogService {

    private final JdbcClient jdbc;
    private final AuditService auditService;

    public CatalogService(JdbcClient jdbc, AuditService auditService) {
        this.jdbc = jdbc;
        this.auditService = auditService;
    }

    public record CategoryAttributeDto(
            UUID id,
            UUID categoryId,
            String attributeKey,
            String label,
            String dataType,
            String optionsJson,
            boolean filterable,
            boolean required,
            int sortOrder
    ) {}

    public record CategoryDto(
            UUID id,
            String slug,
            String name,
            String nameTe,
            String description,
            String iconName,
            String defaultResourceType,
            String pricingModel,
            boolean supportsMultiDay,
            boolean supportsPartialQty,
            int defaultBufferMins,
            int sortOrder,
            boolean active,
            long vendorCount,
            List<CategoryAttributeDto> attributes
    ) {}

    public record CreateCategoryCommand(
            String slug,
            String name,
            String nameTe,
            String description,
            String iconName,
            String defaultResourceType,
            String pricingModel,
            boolean supportsMultiDay,
            boolean supportsPartialQty,
            int defaultBufferMins,
            int sortOrder
    ) {}

    public List<CategoryDto> listCategories(boolean includeInactive) {
        String sql = """
                SELECT c.id, c.slug, c.name, c.name_te, c.description, c.icon_name,
                       c.default_resource_type, c.pricing_model, c.supports_multi_day,
                       c.supports_partial_qty, c.default_buffer_mins, c.sort_order, c.active,
                       (SELECT COUNT(1) FROM vendors v WHERE v.primary_category_id = c.id
                         AND v.active = TRUE AND v.verification_status = 'APPROVED') AS vendor_count
                FROM categories c
                WHERE (:includeInactive = TRUE OR c.active = TRUE)
                ORDER BY c.sort_order, c.name
                """;
        List<CategoryDto> base = jdbc.sql(sql)
                .param("includeInactive", includeInactive)
                .query((rs, rowNum) -> new CategoryDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("slug"),
                        rs.getString("name"),
                        rs.getString("name_te"),
                        rs.getString("description"),
                        rs.getString("icon_name"),
                        rs.getString("default_resource_type"),
                        rs.getString("pricing_model"),
                        rs.getBoolean("supports_multi_day"),
                        rs.getBoolean("supports_partial_qty"),
                        rs.getInt("default_buffer_mins"),
                        rs.getInt("sort_order"),
                        rs.getBoolean("active"),
                        rs.getLong("vendor_count"),
                        List.of()
                ))
                .list();

        return base.stream()
                .map(c -> new CategoryDto(
                        c.id(), c.slug(), c.name(), c.nameTe(), c.description(), c.iconName(),
                        c.defaultResourceType(), c.pricingModel(), c.supportsMultiDay(), c.supportsPartialQty(),
                        c.defaultBufferMins(), c.sortOrder(), c.active(), c.vendorCount(),
                        listAttributes(c.id())))
                .toList();
    }

    public CategoryDto getBySlug(String slug) {
        var cat = jdbc.sql("""
                SELECT c.id, c.slug, c.name, c.name_te, c.description, c.icon_name,
                       c.default_resource_type, c.pricing_model, c.supports_multi_day,
                       c.supports_partial_qty, c.default_buffer_mins, c.sort_order, c.active,
                       (SELECT COUNT(1) FROM vendors v WHERE v.primary_category_id = c.id
                         AND v.active = TRUE AND v.verification_status = 'APPROVED') AS vendor_count
                FROM categories c
                WHERE c.slug = :slug
                """)
                .param("slug", slug)
                .query((rs, rowNum) -> new CategoryDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("slug"),
                        rs.getString("name"),
                        rs.getString("name_te"),
                        rs.getString("description"),
                        rs.getString("icon_name"),
                        rs.getString("default_resource_type"),
                        rs.getString("pricing_model"),
                        rs.getBoolean("supports_multi_day"),
                        rs.getBoolean("supports_partial_qty"),
                        rs.getInt("default_buffer_mins"),
                        rs.getInt("sort_order"),
                        rs.getBoolean("active"),
                        rs.getLong("vendor_count"),
                        List.of()
                ))
                .optional()
                .orElseThrow(() -> AppException.notFound("Category"));
        return new CategoryDto(
                cat.id(), cat.slug(), cat.name(), cat.nameTe(), cat.description(), cat.iconName(),
                cat.defaultResourceType(), cat.pricingModel(), cat.supportsMultiDay(), cat.supportsPartialQty(),
                cat.defaultBufferMins(), cat.sortOrder(), cat.active(), cat.vendorCount(),
                listAttributes(cat.id()));
    }

    public List<CategoryAttributeDto> listAttributes(UUID categoryId) {
        return jdbc.sql("""
                SELECT id, category_id, attribute_key, label, data_type, options::text AS options_json,
                       filterable, required, sort_order
                FROM category_attributes
                WHERE category_id = :cid
                ORDER BY sort_order, label
                """)
                .param("cid", categoryId)
                .query((rs, rowNum) -> new CategoryAttributeDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("category_id", UUID.class),
                        rs.getString("attribute_key"),
                        rs.getString("label"),
                        rs.getString("data_type"),
                        rs.getString("options_json"),
                        rs.getBoolean("filterable"),
                        rs.getBoolean("required"),
                        rs.getInt("sort_order")
                ))
                .list();
    }

    @Transactional
    public CategoryDto createCategory(CreateCategoryCommand cmd, AuthUser actor) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO categories (id, slug, name, name_te, description, icon_name,
                    default_resource_type, pricing_model, supports_multi_day, supports_partial_qty,
                    default_buffer_mins, sort_order)
                VALUES (:id, :slug, :name, :nameTe, :desc, :icon, :resType, :pricing, :multiDay, :partialQty, :buffer, :sort)
                """)
                .param("id", id)
                .param("slug", cmd.slug().trim().toLowerCase())
                .param("name", cmd.name().trim())
                .param("nameTe", cmd.nameTe())
                .param("desc", cmd.description())
                .param("icon", cmd.iconName())
                .param("resType", cmd.defaultResourceType())
                .param("pricing", cmd.pricingModel())
                .param("multiDay", cmd.supportsMultiDay())
                .param("partialQty", cmd.supportsPartialQty())
                .param("buffer", cmd.defaultBufferMins())
                .param("sort", cmd.sortOrder())
                .update();
        auditService.record(actor, "CATEGORY_CREATED", "CATEGORY", id.toString(),
                "Created category " + cmd.name(), "{}");
        return getBySlug(cmd.slug().trim().toLowerCase());
    }

    @Transactional
    public CategoryAttributeDto addAttribute(UUID categoryId, String attributeKey, String label,
                                             String dataType, String optionsJson, boolean filterable, boolean required) {
        UUID id = UUID.randomUUID();
        String safeOpts = (optionsJson == null || optionsJson.isBlank()) ? "[]" : optionsJson;
        jdbc.sql("""
                INSERT INTO category_attributes (id, category_id, attribute_key, label, data_type, options, filterable, required)
                VALUES (:id, :cid, :key, :label, :dt, CAST(:opts AS jsonb), :filterable, :required)
                """)
                .param("id", id)
                .param("cid", categoryId)
                .param("key", attributeKey.trim().toLowerCase())
                .param("label", label.trim())
                .param("dt", dataType)
                .param("opts", safeOpts)
                .param("filterable", filterable)
                .param("required", required)
                .update();
        return new CategoryAttributeDto(id, categoryId, attributeKey, label, dataType, safeOpts, filterable, required, 0);
    }
}
