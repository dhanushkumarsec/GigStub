package com.gigstub.dto.booking;

import java.util.List;
import java.util.UUID;

public record SeatMapResponse(
        UUID eventId,
        long holdExpiresInSeconds,
        List<UUID> myHeldSeatIds,
        List<SectionSeatsDto> sections) {

    public enum SeatAvailability {
        FREE,
        HELD,
        BOOKED,
        MINE
    }

    public record SectionSeatsDto(
            UUID sectionId,
            String sectionName,
            String sectionCode,
            String tierName,
            long pricePaise,
            String currency,
            List<RowSeatsDto> rows) {
    }

    public record RowSeatsDto(
            String rowLabel,
            List<SeatNodeDto> seats) {
    }

    public record SeatNodeDto(
            UUID seatId,
            String seatCode,
            int seatNumber,
            SeatAvailability status) {
    }
}
