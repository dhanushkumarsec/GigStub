package com.gigstub.dto.admin;

import com.gigstub.domain.enums.EventStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateEventStatusRequest(@NotNull EventStatus status) {
}
