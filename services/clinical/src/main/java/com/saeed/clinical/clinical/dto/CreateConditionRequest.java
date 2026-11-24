package com.saeed.clinical.clinical.dto;

public record CreateConditionRequest(
    String diagnosis,
    String note
) {
}
