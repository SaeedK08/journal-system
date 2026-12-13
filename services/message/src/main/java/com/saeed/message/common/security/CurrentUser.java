package com.saeed.message.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public record CurrentUser(
        UUID id,
        Role role,
        String fhirId,
        String fullName,
        String token
) {
    public CurrentUser(UUID id, Role role, String fhirId, String fullName) {
        this(id, role, fhirId, fullName, null);
    }

    public static CurrentUser fromJwt(Jwt jwt) {
        UUID id = UUID.fromString(jwt.getSubject());
        Role role = extractRole(jwt);

        String fhirId = jwt.getClaimAsString("fhirId");
        if (fhirId == null || fhirId.isBlank()) {
            throw new IllegalArgumentException("JWT is missing required 'fhirId' claim");
        }

        String fullName = jwt.getClaimAsString("name");
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("JWT is missing required 'name' claim");
        }

        return new CurrentUser(id, role, fhirId.trim(), fullName.trim(), jwt.getTokenValue());
    }

    private static Role extractRole(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess != null && realmAccess.get("roles") instanceof Collection<?> roles) {
            for (Object r : roles) {
                if (r instanceof String roleName) {
                    try {
                        return Role.valueOf(roleName);
                    } catch (IllegalArgumentException ignored) {
                        // Ignore Keycloak internal roles such as offline_access / uma_authorization
                    }
                }
            }
        }
        throw new IllegalArgumentException("JWT is missing a valid application role (PATIENT, STAFF, DOCTOR)");
    }
}
