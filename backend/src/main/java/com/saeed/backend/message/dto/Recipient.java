package com.saeed.backend.message.dto;

import com.saeed.backend.common.security.Role;

import java.util.UUID;

public record Recipient(
        UUID id,
        String firstName,
        String lastName,
        Role role
) {
}
