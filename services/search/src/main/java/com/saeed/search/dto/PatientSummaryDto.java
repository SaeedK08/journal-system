package com.saeed.search.dto;

public record PatientSummaryDto(
        String id,
        String firstName,
        String lastName,
        String personnummer,
        String gender,
        String birthDate
) {}
