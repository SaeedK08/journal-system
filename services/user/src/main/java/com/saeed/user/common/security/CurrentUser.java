package com.saeed.user.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public record CurrentUser(
        UUID id,
        Role role,
        String fhirId,
        String firstName,
        String lastName,
        String email
) {
    public CurrentUser(UUID id, Role role, String fhirId) {
        this(id, role, fhirId, "", "", "");
    }

    public static CurrentUser fromJwt(Jwt jwt) {
        UUID id = UUID.fromString(jwt.getSubject());
        Role role = extractRole(jwt);

        String fhirId = jwt.getClaimAsString("fhirId");
        if (fhirId == null || fhirId.isBlank()) {
            throw new IllegalArgumentException("JWT is missing required 'fhirId' claim");
        }

        String firstName = jwt.getClaimAsString("given_name");
        String lastName = jwt.getClaimAsString("family_name");
        String fullName = jwt.getClaimAsString("name");

        if ((firstName == null || firstName.isBlank()) && fullName != null && !fullName.isBlank()) {
            String[] parts = fullName.trim().split("\\s+", 2);
            firstName = parts[0];
            if (lastName == null || lastName.isBlank()) {
                lastName = parts.length > 1 ? parts[1] : "";
            }
        }

        if (firstName == null || firstName.isBlank()) {
            throw new IllegalArgumentException("JWT is missing required user name claims");
        }

        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            email = jwt.getClaimAsString("preferred_username");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("JWT is missing required 'email' claim");
        }

        return new CurrentUser(
                id,
                role,
                fhirId.trim(),
                firstName.trim(),
                lastName != null ? lastName.trim() : "",
                email.trim()
        );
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
