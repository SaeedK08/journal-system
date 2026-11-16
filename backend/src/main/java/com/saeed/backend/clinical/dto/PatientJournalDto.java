package com.saeed.backend.clinical.dto;

import java.util.List;

public record PatientJournalDto(
        List<ConditionDto> conditions,
        List<EncounterDto> encounters,
        List<ObservationDto> observations
) {
}
