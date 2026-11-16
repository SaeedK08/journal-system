package com.saeed.backend.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

@Component
public class AuthFilter extends OncePerRequestFilter {
    private static final Set<String> OPEN_PATHS = Set.of("/api/auth/signup", "/api/auth/login", "/api/clinical/lookup");
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
        return "OPTIONS".equals(request.getMethod()) ||
                OPEN_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String userIdHeader = request.getHeader("X-User-Id");
        String userRoleHeader = request.getHeader("X-User-Role");
        String userFhirIdHeader = request.getHeader("X-User-FhirId");

        if (userIdHeader == null || userRoleHeader == null || userFhirIdHeader == null ||
                userIdHeader.isBlank() || userRoleHeader.isBlank() || userFhirIdHeader.isBlank()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Unauthorized: Missing auth headers\"}");
            return;
        }
        CurrentUser currentUser;
        try {
            UUID userId = UUID.fromString(userIdHeader);
            Role role = Role.valueOf(userRoleHeader);
            currentUser = new CurrentUser(userId, role, userFhirIdHeader);
        } catch (IllegalArgumentException e) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Unauthorized: Invalid auth header values\"}");
            return;
        }
        request.setAttribute("currentUser", currentUser);
        filterChain.doFilter(request, response);
    }
}
