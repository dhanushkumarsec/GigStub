package com.gigstub.dto.event;

import com.gigstub.domain.enums.EventStatus;
import java.time.Instant;
import java.util.UUID;

public record EventSummaryDto(
        UUID id,
        String slug,
        String title,
        String artistLineup,
        String genre,
        String posterTag,
        Instant eventDate,
        Instant doorsOpenAt,
        EventStatus status,
        UUID venueId,
        String venueName,
        String city,
        long minPricePaise,
        long maxPricePaise,
        int totalCapacity,
        long availableSeats) {
}
