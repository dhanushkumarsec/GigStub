package com.gigstub.dto.admin;

import com.gigstub.domain.enums.EventStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminSalesDashboardDto(
        long totalRevenuePaise,
        long totalConfirmedTickets,
        long totalCancelledTickets,
        long totalEvents,
        List<EventSalesRow> events) {

    public record EventSalesRow(
            UUID eventId,
            String slug,
            String title,
            String city,
            String venueName,
            Instant eventDate,
            EventStatus status,
            int totalCapacity,
            long confirmedTickets,
            long remainingSeats,
            long revenuePaise) {
    }
}
