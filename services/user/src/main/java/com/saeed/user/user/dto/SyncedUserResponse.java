package com.saeed.user.user.dto;

import com.saeed.user.common.security.Role;

import java.util.UUID;

public record SyncedUserResponse(
        UUID id,
        String firstName,
        String lastName,
        Role role,
        String fhirId
) {}
