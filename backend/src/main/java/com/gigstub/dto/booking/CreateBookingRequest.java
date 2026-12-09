package com.gigstub.dto.booking;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record CreateBookingRequest(
        @NotNull(message = "eventId is required") UUID eventId,
        @NotEmpty(message = "At least one seat must be selected")
        @Size(max = 6, message = "Maximum 6 seats per booking")
        List<UUID> seatIds,
        String paymentMethodToken) {
}
