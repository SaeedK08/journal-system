package com.saeed.user.common.security;

import java.util.UUID;

public record CurrentUser(
        UUID id,
        Role role,
        String fhirId
) {
}
