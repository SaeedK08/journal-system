package com.saeed.message.message.dto;

import java.util.UUID;

public record SendMessageRequest(
        UUID recipientId,
        String subject,
        String content
) {}
