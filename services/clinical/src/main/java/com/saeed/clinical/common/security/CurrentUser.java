package com.saeed.clinical.common.security;

import java.util.UUID;

public record CurrentUser(
        UUID id,
        Role role,
        String fhirId,
        String fullName
) {}
