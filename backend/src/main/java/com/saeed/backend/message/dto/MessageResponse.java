package com.saeed.backend.message.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

public record MessageResponse(
    UUID id,
    UUID conversationId,
    UUID senderId,
    String senderName,
    UUID recipientId,
    String recipientName,
    String subject,
    String content,
    Instant sentAt
) { }
