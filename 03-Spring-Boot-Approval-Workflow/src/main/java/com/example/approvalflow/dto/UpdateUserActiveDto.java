package com.example.approvalflow.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateUserActiveDto(
        @NotNull Boolean active
) {
}
