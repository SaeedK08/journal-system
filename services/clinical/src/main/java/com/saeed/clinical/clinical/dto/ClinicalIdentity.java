package com.saeed.clinical.clinical.dto;

import com.saeed.clinical.common.security.Role;

public record ClinicalIdentity(
        String fhirId,
        String firstName,
        String lastName,
        Role role
) { }
