package com.saeed.backend.auth.dto;

import com.saeed.backend.common.security.Role;

public record SignupRequest(
        String firstName,
        String lastName,
        Role role,
        String email,
        String password,
        String fhirId
) { }