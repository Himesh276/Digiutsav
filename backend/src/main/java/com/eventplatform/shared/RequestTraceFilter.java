package com.eventplatform.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Structured request/response observability filter.
 * Populates MDC traceId, echoes X-Request-Id, and records timestamped method/path/status/durationMs/actor.
 * Never logs Authorization headers, cookies, passwords, tokens, or request bodies.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestTraceFilter.class);
    private static final String HEADER = "X-Request-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String incoming = request.getHeader(HEADER);
        String traceId = (incoming != null && incoming.matches("^[a-zA-Z0-9_-]{8,64}$"))
                ? incoming
                : UUID.randomUUID().toString().replace("-", "").substring(0, 16);

        MDC.put("traceId", traceId);
        response.setHeader(HEADER, traceId);
        long startNs = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            String path = request.getRequestURI();
            if (!path.startsWith("/actuator/health")) {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                String actor = (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName()))
                        ? auth.getName()
                        : "anonymous";
                log.info("HTTP {} {} -> {} ({} ms) actor={} ip={}",
                        request.getMethod(), path, response.getStatus(), durationMs, actor, request.getRemoteAddr());
            }
            MDC.remove("traceId");
        }
    }
}
