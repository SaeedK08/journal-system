package com.saeed.backend.clinical.dto;

public record CreateConditionRequest(
    String diagnosis,
    String note
) {
}
