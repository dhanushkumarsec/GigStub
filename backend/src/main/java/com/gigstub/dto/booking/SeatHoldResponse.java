package com.gigstub.dto.booking;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SeatHoldResponse(
        UUID eventId,
        List<UUID> heldSeatIds,
        long expiresInSeconds,
        Instant expiresAt) {
}
