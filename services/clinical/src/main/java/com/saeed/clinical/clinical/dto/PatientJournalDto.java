package com.saeed.clinical.clinical.dto;

import java.util.List;

public record PatientJournalDto(
        List<ConditionDto> conditions,
        List<EncounterDto> encounters,
        List<ObservationDto> observations
) {
}
