package com.eventplatform.discovery;

import com.eventplatform.vendor.VendorService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
public class DiscoveryService {

    private final JdbcClient jdbc;

    public DiscoveryService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record SearchCriteria(
            String query,
            String city,
            String categorySlug,
            Integer minGuests,
            Long maxPricePaise,
            Instant startAt,
            Instant endAt,
            String sortBy,
            int limit,
            int offset
    ) {}

    public record SearchResponse(
            List<VendorService.VendorSummaryDto> results,
            long totalMatching,
            List<String> availableCities
    ) {}

    public SearchResponse search(SearchCriteria criteria) {
        int safeLimit = Math.min(Math.max(criteria.limit(), 1), 50);
        int safeOffset = Math.max(criteria.offset(), 0);
        String q = (criteria.query() == null || criteria.query().isBlank()) ? null : criteria.query().trim();
        String city = (criteria.city() == null || criteria.city().isBlank()) ? null : criteria.city().trim();
        String cat = (criteria.categorySlug() == null || criteria.categorySlug().isBlank()) ? null : criteria.categorySlug().trim();
        OffsetDateTime startOdt = criteria.startAt() != null ? criteria.startAt().atOffset(ZoneOffset.UTC) : null;
        OffsetDateTime endOdt = criteria.endAt() != null ? criteria.endAt().atOffset(ZoneOffset.UTC) : null;

        String orderBy = switch (criteria.sortBy() == null ? "RELEVANCE" : criteria.sortBy().toUpperCase()) {
            case "PRICE_ASC" -> "is_sponsored DESC, v.starting_price_paise ASC, v.id ASC";
            case "PRICE_DESC" -> "is_sponsored DESC, v.starting_price_paise DESC, v.id ASC";
            case "RATING" -> "is_sponsored DESC, v.rating_avg DESC, v.review_count DESC, v.id ASC";
            case "RELIABILITY" -> "is_sponsored DESC, v.reliability_score DESC, v.id ASC";
            default -> "is_sponsored DESC, v.reliability_score DESC, v.rating_avg DESC, v.id ASC";
        };

        String baseWhere = """
                WHERE v.active = TRUE
                  AND v.is_published = TRUE
                  AND v.verification_status = 'APPROVED'
                  AND (CAST(:city AS text) IS NULL OR LOWER(v.city) = LOWER(CAST(:city AS text)))
                  AND (CAST(:cat AS text) IS NULL OR c.slug = CAST(:cat AS text))
                  AND (CAST(:minGuests AS integer) IS NULL OR v.max_guest_capacity >= CAST(:minGuests AS integer))
                  AND (CAST(:maxPrice AS bigint) IS NULL OR v.starting_price_paise <= CAST(:maxPrice AS bigint))
                  AND (
                      CAST(:q AS text) IS NULL
                      OR to_tsvector('english', COALESCE(v.business_name,'') || ' ' || COALESCE(v.tagline,'') || ' ' || COALESCE(v.description,'') || ' ' || COALESCE(v.city,''))
                         @@ plainto_tsquery('english', CAST(:q AS text))
                      OR LOWER(v.business_name) LIKE LOWER('%' || CAST(:q AS text) || '%')
                      OR LOWER(c.name) LIKE LOWER('%' || CAST(:q AS text) || '%')
                  )
                  AND (
                      CAST(:startAt AS timestamptz) IS NULL OR CAST(:endAt AS timestamptz) IS NULL
                      OR EXISTS (
                          SELECT 1 FROM availability_resources ar
                          WHERE ar.vendor_id = v.id AND ar.active = TRUE
                            AND (
                                (ar.is_exclusive = TRUE AND NOT EXISTS (
                                    SELECT 1 FROM resource_allocations ra
                                    WHERE ra.resource_id = ar.id
                                      AND ra.status IN ('HELD','CONFIRMED','BLOCKED')
                                      AND ra.allocation_range && tstzrange(CAST(:startAt AS timestamptz), CAST(:endAt AS timestamptz), '[)')
                                ))
                                OR (ar.is_exclusive = FALSE AND ar.total_capacity > COALESCE((
                                    SELECT SUM(ra.quantity) FROM resource_allocations ra
                                    WHERE ra.resource_id = ar.id
                                      AND ra.status IN ('HELD','CONFIRMED','BLOCKED')
                                      AND ra.allocation_range && tstzrange(CAST(:startAt AS timestamptz), CAST(:endAt AS timestamptz), '[)')
                                ), 0))
                            )
                      )
                  )
                """;

        // Sponsored ads only surface if the vendor ALREADY satisfies the customer's search + availability filters
        String dataSql = """
                SELECT v.id, v.slug, v.business_name, v.tagline, c.slug AS cat_slug, c.name AS cat_name,
                       v.city, v.state, v.starting_price_paise, v.max_guest_capacity, v.cover_image_url,
                       v.verification_status, v.kyc_status, v.rating_avg, v.review_count,
                       v.reliability_score, v.completed_bookings_count, v.is_demo, v.amenities::text AS amenities_json,
                       (ad.id IS NOT NULL) AS is_sponsored,
                       ad.id AS active_campaign_id
                FROM vendors v
                JOIN categories c ON c.id = v.primary_category_id
                LEFT JOIN LATERAL (
                    SELECT ac.id
                    FROM ad_campaigns ac
                    WHERE ac.vendor_id = v.id
                      AND ac.status = 'ACTIVE'
                      AND NOW() BETWEEN ac.start_at AND ac.end_at
                      AND (ac.target_city IS NULL OR LOWER(ac.target_city) = LOWER(v.city))
                      AND (ac.target_category_id IS NULL OR ac.target_category_id = v.primary_category_id)
                    ORDER BY ac.budget_paise DESC
                    LIMIT 1
                ) ad ON TRUE
                """ + baseWhere + " ORDER BY " + orderBy + " LIMIT :limit OFFSET :offset";

        List<VendorService.VendorSummaryDto> rows = jdbc.sql(dataSql)
                .param("city", city).param("cat", cat).param("minGuests", criteria.minGuests())
                .param("maxPrice", criteria.maxPricePaise()).param("q", q)
                .param("startAt", startOdt).param("endAt", endOdt)
                .param("limit", safeLimit).param("offset", safeOffset)
                .query((rs, rn) -> new VendorService.VendorSummaryDto(
                        rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("business_name"),
                        rs.getString("tagline"), rs.getString("cat_slug"), rs.getString("cat_name"),
                        rs.getString("city"), rs.getString("state"), rs.getLong("starting_price_paise"),
                        rs.getInt("max_guest_capacity"), rs.getString("cover_image_url"),
                        rs.getString("verification_status"), rs.getString("kyc_status"),
                        rs.getBigDecimal("rating_avg"), rs.getInt("review_count"),
                        rs.getBigDecimal("reliability_score"), rs.getInt("completed_bookings_count"),
                        rs.getBoolean("is_demo"), rs.getString("amenities_json"),
                        rs.getBoolean("is_sponsored"),
                        rs.getObject("active_campaign_id", UUID.class)))
                .list();

        String countSql = "SELECT COUNT(1) FROM vendors v JOIN categories c ON c.id = v.primary_category_id " + baseWhere;
        Long total = jdbc.sql(countSql)
                .param("city", city).param("cat", cat).param("minGuests", criteria.minGuests())
                .param("maxPrice", criteria.maxPricePaise()).param("q", q)
                .param("startAt", startOdt).param("endAt", endOdt)
                .query(Long.class).single();

        List<String> cities = jdbc.sql("SELECT DISTINCT city FROM vendors WHERE active = TRUE AND verification_status = 'APPROVED' ORDER BY city")
                .query(String.class).list();

        return new SearchResponse(rows, total == null ? 0L : total, cities);
    }

    @Transactional
    public void trackAdEvent(UUID campaignId, String eventType, UUID userId) {
        if (!List.of("IMPRESSION", "CLICK", "ENQUIRY").contains(eventType)) {
            return;
        }
        jdbc.sql("INSERT INTO ad_events (campaign_id, event_type, user_id) VALUES (:cid, :et, :uid)")
                .param("cid", campaignId).param("et", eventType).param("uid", userId).update();
        String col = switch (eventType) {
            case "IMPRESSION" -> "impressions";
            case "CLICK" -> "clicks";
            default -> "enquiries";
        };
        jdbc.sql("UPDATE ad_campaigns SET " + col + " = " + col + " + 1, updated_at = NOW() WHERE id = :cid")
                .param("cid", campaignId).update();
    }
}
