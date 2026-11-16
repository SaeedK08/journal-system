package com.saeed.backend.clinical.dto;

import com.saeed.backend.common.security.Role;

public record ClinicalIdentity(
        String fhirId,
        String firstName,
        String lastName,
        Role role
) { }
