package com.gigstub.dto.booking;

import com.gigstub.domain.enums.TicketStatus;
import java.time.Instant;
import java.util.UUID;

public record TicketDto(
        UUID id,
        String ticketCode,
        UUID seatId,
        String seatCode,
        String sectionName,
        String rowLabel,
        int seatNumber,
        long pricePaise,
        TicketStatus status,
        String qrPayload,
        Instant cancelledAt) {
}
