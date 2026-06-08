package com.recurrentsolution.trading.infrastructure.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Principal stored in the Spring Security context after JWT validation.
 */
public record AuthenticatedUserPrincipal(
        String userId,
        String email,
        String displayName
) {

    /** Resolve the authenticated user from the security context, or null if anonymous. */
    public static AuthenticatedUserPrincipal current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUserPrincipal principal) {
            return principal;
        }
        return null;
    }

    public static String requireUserId() {
        AuthenticatedUserPrincipal principal = current();
        if (principal == null) {
            throw new org.springframework.security.access.AccessDeniedException("Authentication required");
        }
        return principal.userId();
    }
}
