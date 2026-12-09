package com.gigstub.dto.event;

import com.gigstub.domain.enums.EventStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EventDetailDto(
        UUID id,
        String slug,
        String title,
        String artistLineup,
        String genre,
        String description,
        String posterTag,
        Instant eventDate,
        Instant doorsOpenAt,
        EventStatus status,
        VenueSummaryDto venue,
        List<PriceTierDto> priceTiers,
        long availableSeats,
        int totalCapacity) {
}
