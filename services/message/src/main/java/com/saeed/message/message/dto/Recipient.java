package com.saeed.message.message.dto;

import com.saeed.message.common.security.Role;

import java.util.UUID;

public record Recipient(
        UUID id,
        String firstName,
        String lastName,
        Role role
) {}
