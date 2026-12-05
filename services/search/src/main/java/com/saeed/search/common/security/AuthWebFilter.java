package com.saeed.search.common.security;

import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

@Component
public class AuthWebFilter implements WebFilter {
    private static final Set<String> OPEN_PATHS = Set.of("/api/ping");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        if (OPEN_PATHS.contains(request.getURI().getPath()) ||
                request.getMethod().equals(HttpMethod.OPTIONS)
        ) {
            return chain.filter(exchange);
        }
        String userIdHeader = request.getHeaders().getFirst("X-User-Id");
        String userRoleHeader = request.getHeaders().getFirst("X-User-Role");
        String userFhirIdHeader = request.getHeaders().getFirst("X-User-FhirId");
        String userNameHeader = request.getHeaders().getFirst("X-User-Name");
        if (userIdHeader == null || userRoleHeader == null || userFhirIdHeader == null || userNameHeader == null ||
                userIdHeader.isBlank() || userRoleHeader.isBlank() || userFhirIdHeader.isBlank() || userNameHeader.isBlank()) {
            return writeUnauthorizedResponse(
                    exchange,
                    "Unauthorized: Missing auth headers"
            );
        }
        CurrentUser currentUser;
        try {
            UUID userId = UUID.fromString(userIdHeader);
            Role role = Role.valueOf(userRoleHeader);
            currentUser = new CurrentUser(userId, role, userFhirIdHeader, userNameHeader.trim());
        } catch (IllegalArgumentException e) {
            return writeUnauthorizedResponse(
                    exchange,
                    "Unauthorized: Invalid auth header values"
            );
        }

        exchange.getAttributes().put("currentUser", currentUser);
        return chain.filter(exchange);
    }

    private Mono<Void> writeUnauthorizedResponse(ServerWebExchange exchange, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String jsonBody = "{\"message\":\"" + message + "\"}";
        byte[] body = jsonBody.getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }
}
