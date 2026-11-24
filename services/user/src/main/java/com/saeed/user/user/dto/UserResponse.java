package com.saeed.user.user.dto;

import com.saeed.user.common.security.Role;
import java.util.UUID;

public record UserResponse(
    UUID id,
    String firstName,
    String lastName,
    Role role
) {}
