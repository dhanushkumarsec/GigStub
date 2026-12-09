package com.gigstub.service;

import com.gigstub.domain.entity.Event;
import com.gigstub.domain.entity.EventPriceTier;
import com.gigstub.domain.entity.Seat;
import com.gigstub.domain.enums.TicketStatus;
import com.gigstub.dto.booking.SeatMapResponse;
import com.gigstub.exception.ResourceNotFoundException;
import com.gigstub.repository.EventRepository;
import com.gigstub.repository.SeatRepository;
import com.gigstub.repository.TicketRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeatMapService {

    private static final List<TicketStatus> ACTIVE_TICKET_STATUSES =
            List.of(TicketStatus.PENDING, TicketStatus.CONFIRMED);

    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;
    private final TicketRepository ticketRepository;
    private final StringRedisTemplate redisTemplate;
    private final SeatHoldService seatHoldService;

    public SeatMapService(
            EventRepository eventRepository,
            SeatRepository seatRepository,
            TicketRepository ticketRepository,
            StringRedisTemplate redisTemplate,
            SeatHoldService seatHoldService) {
        this.eventRepository = eventRepository;
        this.seatRepository = seatRepository;
        this.ticketRepository = ticketRepository;
        this.redisTemplate = redisTemplate;
        this.seatHoldService = seatHoldService;
    }

    @Transactional(readOnly = true)
    public SeatMapResponse getSeatMap(UUID eventId, UUID currentUserId) {
        Event event = eventRepository.findDetailById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));

        List<Seat> seats = seatRepository.findAllByVenueIdWithSection(event.getVenue().getId());
        Set<UUID> bookedSeatIds = new HashSet<>(
                ticketRepository.findSeatIdsByEventIdAndStatusIn(eventId, ACTIVE_TICKET_STATUSES));

        Map<UUID, EventPriceTier> tierBySection = new HashMap<>();
        for (EventPriceTier tier : event.getPriceTiers()) {
            tierBySection.put(tier.getSection().getId(), tier);
        }

        // Batch-read all Redis hold keys for this event's seats in one MGET call.
        List<String> keys = seats.stream()
                .map(seat -> SeatHoldService.holdKey(eventId, seat.getId()))
                .toList();
        List<String> holdOwners = keys.isEmpty() ? List.of() : redisTemplate.opsForValue().multiGet(keys);

        Map<UUID, List<Seat>> seatsBySection = new LinkedHashMap<>();
        Map<UUID, SeatMapResponse.SeatAvailability> availabilityBySeat = new HashMap<>();
        List<UUID> myHeldSeatIds = new ArrayList<>();
        String userIdStr = currentUserId != null ? currentUserId.toString() : null;

        for (int i = 0; i < seats.size(); i++) {
            Seat seat = seats.get(i);
            seatsBySection.computeIfAbsent(seat.getSection().getId(), k -> new ArrayList<>()).add(seat);

            SeatMapResponse.SeatAvailability availability;
            if (bookedSeatIds.contains(seat.getId())) {
                availability = SeatMapResponse.SeatAvailability.BOOKED;
            } else {
                String owner = (holdOwners != null && i < holdOwners.size()) ? holdOwners.get(i) : null;
                if (owner != null) {
                    if (userIdStr != null && userIdStr.equals(owner)) {
                        availability = SeatMapResponse.SeatAvailability.MINE;
                        myHeldSeatIds.add(seat.getId());
                    } else {
                        availability = SeatMapResponse.SeatAvailability.HELD;
                    }
                } else {
                    availability = SeatMapResponse.SeatAvailability.FREE;
                }
            }
            availabilityBySeat.put(seat.getId(), availability);
        }

        long holdTtlRemaining = myHeldSeatIds.isEmpty()
                ? 0L
                : seatHoldService.getRemainingHoldTtlSeconds(eventId, myHeldSeatIds.get(0));

        List<SeatMapResponse.SectionSeatsDto> sectionDtos = new ArrayList<>();
        event.getPriceTiers().stream()
                .sorted(Comparator.comparingInt(t -> t.getSection().getDisplayOrder()))
                .forEach(tier -> {
                    UUID secId = tier.getSection().getId();
                    List<Seat> secSeats = seatsBySection.getOrDefault(secId, List.of());

                    Map<String, List<SeatMapResponse.SeatNodeDto>> rowsMap = new LinkedHashMap<>();
                    for (Seat seat : secSeats) {
                        rowsMap.computeIfAbsent(seat.getRowLabel(), k -> new ArrayList<>())
                                .add(new SeatMapResponse.SeatNodeDto(
                                        seat.getId(),
                                        seat.getSeatCode(),
                                        seat.getSeatNumber(),
                                        availabilityBySeat.get(seat.getId())));
                    }

                    List<SeatMapResponse.RowSeatsDto> rowDtos = rowsMap.entrySet().stream()
                            .map(e -> new SeatMapResponse.RowSeatsDto(e.getKey(), e.getValue()))
                            .toList();

                    sectionDtos.add(new SeatMapResponse.SectionSeatsDto(
                            secId,
                            tier.getSection().getName(),
                            tier.getSection().getCode(),
                            tier.getTierName(),
                            tier.getPricePaise(),
                            tier.getCurrency(),
                            rowDtos));
                });

        return new SeatMapResponse(eventId, holdTtlRemaining, myHeldSeatIds, sectionDtos);
    }
}
