package com.saeed.user.auth.dto;

public record LoginRequest(
        String email,
        String password
) {
}
