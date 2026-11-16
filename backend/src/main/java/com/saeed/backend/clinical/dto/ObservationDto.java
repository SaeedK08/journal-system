package com.saeed.backend.clinical.dto;

public record ObservationDto(
        String id,
        String code,
        String category,
        String display,
        String value,
        String note,
        String date,
        String authorId,
        String authorName
) {
}
