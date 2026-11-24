package com.saeed.clinical.clinical.dto;

public record ConditionDto(
        String id,
        String code,
        String display,
        String clinicalStatus,
        String date,
        String endDate,
        String note,
        String authorId,
        String authorName
) {
}
