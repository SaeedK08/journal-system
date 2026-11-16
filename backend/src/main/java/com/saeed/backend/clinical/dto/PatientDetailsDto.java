package com.saeed.backend.clinical.dto;

public record PatientDetailsDto(
        String id,
        String firstName,
        String lastName,
        String personnummer,
        String gender,
        String birthDate,
        String phone,
        String address,
        String maritalStatus,
        String language
) {
}
