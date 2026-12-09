package com.gigstub.dto.booking;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record SeatHoldRequest(
        @NotNull(message = "seatId is required") UUID seatId) {
}
