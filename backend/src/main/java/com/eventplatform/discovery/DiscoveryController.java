package com.eventplatform.discovery;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.CurrentUserService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/discovery")
public class DiscoveryController {

    private final DiscoveryService discoveryService;
    private final CurrentUserService currentUserService;

    public DiscoveryController(DiscoveryService discoveryService, CurrentUserService currentUserService) {
        this.discoveryService = discoveryService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/search")
    public ApiResponse<DiscoveryService.SearchResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Integer minGuests,
            @RequestParam(required = false) Long maxPricePaise,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startAt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endAt,
            @RequestParam(required = false, defaultValue = "RELEVANCE") String sortBy,
            @RequestParam(required = false, defaultValue = "20") int limit,
            @RequestParam(required = false, defaultValue = "0") int offset
    ) {
        return ApiResponse.ok(discoveryService.search(new DiscoveryService.SearchCriteria(
                q, city, category, minGuests, maxPricePaise, startAt, endAt, sortBy, limit, offset)));
    }

    @PostMapping("/ads/{campaignId}/track")
    public ApiResponse<Void> trackAd(@PathVariable UUID campaignId, @RequestBody Map<String, String> body) {
        String eventType = body.getOrDefault("eventType", "CLICK").toUpperCase();
        UUID userId = currentUserService.getCurrentUser().map(u -> u.userId()).orElse(null);
        discoveryService.trackAdEvent(campaignId, eventType, userId);
        return ApiResponse.ok(null);
    }
}
