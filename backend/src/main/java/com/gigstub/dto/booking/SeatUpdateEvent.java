package com.gigstub.dto.booking;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SeatUpdateEvent(
        UUID eventId,
        List<UUID> seatIds,
        String action,
        Instant timestamp) {
}
