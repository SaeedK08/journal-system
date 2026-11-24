package com.saeed.clinical.clinical.dto;

public record EncounterDto(
        String id,
        String type,
        String classCode,
        String reason,
        String periodStart,
        String periodEnd,
        String practitionerId,
        String practitionerName,
        String patientId,
        String patientName,
        String organizationName
) {
}
