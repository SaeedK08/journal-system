package com.saeed.message.client.dto;

import com.saeed.message.common.security.Role;

import java.util.UUID;

public record UserDto(
        UUID id,
        String firstName,
        String lastName,
        Role role
) {}
