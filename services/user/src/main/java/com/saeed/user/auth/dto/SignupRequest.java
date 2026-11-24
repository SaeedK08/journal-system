package com.saeed.user.auth.dto;

import com.saeed.user.common.security.Role;

public record SignupRequest(
        String firstName,
        String lastName,
        Role role,
        String email,
        String password,
        String fhirId
) { }