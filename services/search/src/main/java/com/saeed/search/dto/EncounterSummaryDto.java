package com.saeed.search.dto;

public record EncounterSummaryDto(
        String id,
        String status,
        String classCode,
        String type,
        String reason,
        String periodStart,
        String periodEnd,
        String patientId,
        String patientName,
        String organizationName
) {}
