package com.gigstub.service;

import com.gigstub.domain.entity.Event;
import com.gigstub.domain.entity.EventPriceTier;
import com.gigstub.domain.entity.Venue;
import com.gigstub.domain.entity.VenueSection;
import com.gigstub.domain.enums.EventStatus;
import com.gigstub.domain.enums.TicketStatus;
import com.gigstub.dto.common.PageResponse;
import com.gigstub.dto.event.EventDetailDto;
import com.gigstub.dto.event.EventSummaryDto;
import com.gigstub.dto.event.PriceTierDto;
import com.gigstub.dto.event.VenueSectionDto;
import com.gigstub.dto.event.VenueSummaryDto;
import com.gigstub.exception.ResourceNotFoundException;
import com.gigstub.repository.EventRepository;
import com.gigstub.repository.TicketRepository;
import com.gigstub.repository.VenueRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventService {

    private static final List<TicketStatus> OCCUPIED_STATUSES = List.of(TicketStatus.PENDING, TicketStatus.CONFIRMED);

    private final EventRepository eventRepository;
    private final VenueRepository venueRepository;
    private final TicketRepository ticketRepository;

    public EventService(
            EventRepository eventRepository,
            VenueRepository venueRepository,
            TicketRepository ticketRepository) {
        this.eventRepository = eventRepository;
        this.venueRepository = venueRepository;
        this.ticketRepository = ticketRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<EventSummaryDto> listPublishedEvents(
            String query,
            String city,
            Instant fromDate,
            Instant toDate,
            int page,
            int size) {
        int clampedPage = Math.max(0, page);
        int clampedSize = Math.min(Math.max(1, size), 50);

        Specification<Event> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), EventStatus.PUBLISHED));

            Join<Event, Venue> venueJoin = root.join("venue");

            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("artistLineup")), pattern),
                        cb.like(cb.lower(root.get("genre")), pattern),
                        cb.like(cb.lower(venueJoin.get("name")), pattern)));
            }

            if (city != null && !city.isBlank()) {
                predicates.add(cb.equal(cb.lower(venueJoin.get("city")), city.trim().toLowerCase(Locale.ROOT)));
            }

            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("eventDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("eventDate"), toDate));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        PageRequest pageable = PageRequest.of(clampedPage, clampedSize, Sort.by(Sort.Direction.ASC, "eventDate"));
        Page<Event> eventPage = eventRepository.findAll(spec, pageable);

        List<UUID> eventIds = eventPage.getContent().stream().map(Event::getId).toList();
        Map<UUID, Long> occupiedCounts = new HashMap<>();
        if (!eventIds.isEmpty()) {
            for (Object[] row : ticketRepository.countActiveByEventIds(eventIds, OCCUPIED_STATUSES)) {
                occupiedCounts.put((UUID) row[0], (Long) row[1]);
            }
        }

        List<EventSummaryDto> summaries = eventPage.getContent().stream()
                .map(event -> toSummaryDto(event, occupiedCounts.getOrDefault(event.getId(), 0L)))
                .toList();

        return new PageResponse<>(
                summaries,
                eventPage.getNumber(),
                eventPage.getSize(),
                eventPage.getTotalElements(),
                eventPage.getTotalPages(),
                eventPage.hasNext(),
                eventPage.hasPrevious());
    }

    @Transactional(readOnly = true)
    public EventDetailDto getEventDetail(String idOrSlug) {
        Event event = resolveEvent(idOrSlug);
        long occupied = ticketRepository.countByEventIdAndStatusIn(event.getId(), OCCUPIED_STATUSES);
        return toDetailDto(event, occupied);
    }

    @Transactional(readOnly = true)
    public List<VenueSummaryDto> listVenues() {
        return venueRepository.findAllByOrderByCityAscNameAsc().stream()
                .map(this::toVenueSummaryDto)
                .toList();
    }

    private Event resolveEvent(String idOrSlug) {
        try {
            UUID id = UUID.fromString(idOrSlug);
            return eventRepository.findDetailById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        } catch (IllegalArgumentException ignored) {
            return eventRepository.findDetailBySlug(idOrSlug)
                    .orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        }
    }

    public EventSummaryDto toSummaryDto(Event event, long occupiedSeats) {
        Venue venue = event.getVenue();
        long minPrice = event.getPriceTiers().stream()
                .mapToLong(EventPriceTier::getPricePaise)
                .min()
                .orElse(0L);
        long maxPrice = event.getPriceTiers().stream()
                .mapToLong(EventPriceTier::getPricePaise)
                .max()
                .orElse(0L);
        long available = Math.max(0L, venue.getCapacity() - occupiedSeats);

        return new EventSummaryDto(
                event.getId(),
                event.getSlug(),
                event.getTitle(),
                event.getArtistLineup(),
                event.getGenre(),
                event.getPosterTag(),
                event.getEventDate(),
                event.getDoorsOpenAt(),
                event.getStatus(),
                venue.getId(),
                venue.getName(),
                venue.getCity(),
                minPrice,
                maxPrice,
                venue.getCapacity(),
                available);
    }

    public EventDetailDto toDetailDto(Event event, long occupiedSeats) {
        Venue venue = event.getVenue();
        List<PriceTierDto> tiers = event.getPriceTiers().stream()
                .sorted(Comparator.comparingInt(t -> t.getSection().getDisplayOrder()))
                .map(t -> new PriceTierDto(
                        t.getId(),
                        t.getSection().getId(),
                        t.getSection().getName(),
                        t.getSection().getCode(),
                        t.getTierName(),
                        t.getPricePaise(),
                        t.getCurrency()))
                .toList();

        long available = Math.max(0L, venue.getCapacity() - occupiedSeats);
        return new EventDetailDto(
                event.getId(),
                event.getSlug(),
                event.getTitle(),
                event.getArtistLineup(),
                event.getGenre(),
                event.getDescription(),
                event.getPosterTag(),
                event.getEventDate(),
                event.getDoorsOpenAt(),
                event.getStatus(),
                toVenueSummaryDto(venue),
                tiers,
                available,
                venue.getCapacity());
    }

    public VenueSummaryDto toVenueSummaryDto(Venue venue) {
        List<VenueSectionDto> sections = venue.getSections().stream()
                .sorted(Comparator.comparingInt(VenueSection::getDisplayOrder))
                .map(s -> new VenueSectionDto(s.getId(), s.getName(), s.getCode(), s.getDisplayOrder()))
                .toList();
        return new VenueSummaryDto(
                venue.getId(),
                venue.getName(),
                venue.getCity(),
                venue.getAddress(),
                venue.getCapacity(),
                sections);
    }
}
