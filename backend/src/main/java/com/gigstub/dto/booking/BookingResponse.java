package com.gigstub.dto.booking;

import com.gigstub.domain.enums.BookingStatus;
import com.gigstub.domain.enums.PaymentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        String bookingCode,
        UUID eventId,
        String eventSlug,
        String eventTitle,
        String artistLineup,
        String venueName,
        String city,
        Instant eventDate,
        Instant doorsOpenAt,
        BookingStatus status,
        PaymentStatus paymentStatus,
        String gatewayRef,
        long totalPaise,
        String currency,
        Instant confirmedAt,
        Instant cancelledAt,
        Instant createdAt,
        List<TicketDto> tickets) {
}
