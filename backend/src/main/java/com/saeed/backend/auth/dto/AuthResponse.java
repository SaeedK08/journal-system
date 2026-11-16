package com.saeed.backend.auth.dto;

import com.saeed.backend.common.security.Role;

import java.util.UUID;

public record AuthResponse(
        UUID id,
        String firstName,
        String lastName,
        Role role,
        String fhirId
) {
}
