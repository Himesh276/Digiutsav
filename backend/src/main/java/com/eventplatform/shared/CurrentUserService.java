package com.eventplatform.shared;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CurrentUserService {

    public Optional<AuthUser> getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof Jwt jwt)) {
            return Optional.empty();
        }
        String sub = jwt.getSubject();
        if (sub == null || sub.isBlank()) {
            return Optional.empty();
        }
        Set<String> roles = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        return Optional.of(new AuthUser(
                UUID.fromString(sub),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"),
                roles
        ));
    }

    public AuthUser requireUser() {
        return getCurrentUser().orElseThrow(() -> AppException.unauthorized("Authentication required"));
    }

    public UUID requireUserId() {
        return requireUser().userId();
    }
}
