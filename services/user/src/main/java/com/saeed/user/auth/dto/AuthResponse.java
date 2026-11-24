package com.saeed.user.auth.dto;

import com.saeed.user.common.security.Role;

import java.util.UUID;

public record AuthResponse(
        UUID id,
        String firstName,
        String lastName,
        Role role,
        String fhirId
) {
}
