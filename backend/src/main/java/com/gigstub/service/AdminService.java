package com.gigstub.service;

import com.gigstub.domain.entity.Event;
import com.gigstub.domain.entity.EventPriceTier;
import com.gigstub.domain.entity.Seat;
import com.gigstub.domain.entity.User;
import com.gigstub.domain.entity.Venue;
import com.gigstub.domain.entity.VenueSection;
import com.gigstub.domain.enums.EventStatus;
import com.gigstub.domain.enums.TicketStatus;
import com.gigstub.dto.admin.AdminSalesDashboardDto;
import com.gigstub.dto.admin.CreateEventRequest;
import com.gigstub.dto.admin.CreateVenueRequest;
import com.gigstub.dto.event.EventDetailDto;
import com.gigstub.dto.event.EventSummaryDto;
import com.gigstub.dto.event.VenueSummaryDto;
import com.gigstub.exception.BadRequestException;
import com.gigstub.exception.ResourceNotFoundException;
import com.gigstub.repository.EventRepository;
import com.gigstub.repository.SeatRepository;
import com.gigstub.repository.TicketRepository;
import com.gigstub.repository.UserRepository;
import com.gigstub.repository.VenueRepository;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {

    private final VenueRepository venueRepository;
    private final SeatRepository seatRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;
    private final EventService eventService;

    public AdminService(
            VenueRepository venueRepository,
            SeatRepository seatRepository,
            EventRepository eventRepository,
            UserRepository userRepository,
            TicketRepository ticketRepository,
            EventService eventService) {
        this.venueRepository = venueRepository;
        this.seatRepository = seatRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
        this.eventService = eventService;
    }

    @Transactional
    public VenueSummaryDto createVenue(CreateVenueRequest request) {
        Venue venue = new Venue();
        venue.setName(request.name().trim());
        venue.setCity(request.city().trim());
        venue.setAddress(request.address().trim());

        Set<String> seenSectionCodes = new HashSet<>();
        List<Seat> seatsToSave = new ArrayList<>();
        int order = 1;

        for (CreateVenueRequest.SectionLayoutRequest secReq : request.sections()) {
            String code = secReq.code().trim().toUpperCase(Locale.ROOT);
            if (!seenSectionCodes.add(code)) {
                throw new BadRequestException("Duplicate section code: " + code);
            }

            VenueSection section = new VenueSection();
            section.setVenue(venue);
            section.setName(secReq.name().trim());
            section.setCode(code);
            section.setDisplayOrder(order++);
            venue.getSections().add(section);

            Set<String> seenRows = new HashSet<>();
            for (CreateVenueRequest.RowLayoutRequest rowReq : secReq.rows()) {
                String rowLabel = rowReq.rowLabel().trim().toUpperCase(Locale.ROOT);
                if (!seenRows.add(rowLabel)) {
                    throw new BadRequestException("Duplicate row " + rowLabel + " in section " + code);
                }
                for (int num = 1; num <= rowReq.seatCount(); num++) {
                    Seat seat = new Seat();
                    seat.setVenue(venue);
                    seat.setSection(section);
                    seat.setRowLabel(rowLabel);
                    seat.setSeatNumber(num);
                    seat.setSeatCode(code + "-" + rowLabel + String.format("%02d", num));
                    seatsToSave.add(seat);
                }
            }
        }

        venue.setCapacity(seatsToSave.size());
        Venue savedVenue = venueRepository.save(venue);
        seatRepository.saveAll(seatsToSave);
        return eventService.toVenueSummaryDto(savedVenue);
    }

    @Transactional
    public EventDetailDto createEvent(CreateEventRequest request, UUID adminUserId) {
        if (request.doorsOpenAt().isAfter(request.eventDate())) {
            throw new BadRequestException("doorsOpenAt cannot be after eventDate");
        }

        Venue venue = venueRepository.findById(request.venueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found"));
        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found"));

        Map<UUID, VenueSection> venueSections = venue.getSections().stream()
                .collect(Collectors.toMap(VenueSection::getId, Function.identity()));

        Set<UUID> tieredSections = new HashSet<>();
        Event event = new Event();
        event.setVenue(venue);
        event.setTitle(request.title().trim());
        event.setSlug(generateUniqueSlug(request.title()));
        event.setArtistLineup(request.artistLineup().trim());
        event.setGenre(request.genre().trim());
        event.setDescription(request.description().trim());
        event.setPosterTag(request.posterTag().trim().toUpperCase(Locale.ROOT));
        event.setEventDate(request.eventDate());
        event.setDoorsOpenAt(request.doorsOpenAt());
        event.setStatus(request.status() != null ? request.status() : EventStatus.PUBLISHED);
        event.setCreatedBy(admin);

        for (CreateEventRequest.PriceTierInput tierInput : request.priceTiers()) {
            VenueSection section = venueSections.get(tierInput.sectionId());
            if (section == null) {
                throw new BadRequestException("Section " + tierInput.sectionId() + " does not belong to this venue");
            }
            if (!tieredSections.add(section.getId())) {
                throw new BadRequestException("Duplicate price tier for section " + section.getCode());
            }
            EventPriceTier tier = new EventPriceTier();
            tier.setEvent(event);
            tier.setSection(section);
            tier.setTierName(tierInput.tierName().trim());
            tier.setPricePaise(tierInput.pricePaise());
            tier.setCurrency("INR");
            event.getPriceTiers().add(tier);
        }

        if (tieredSections.size() != venueSections.size()) {
            throw new BadRequestException("A price tier must be configured for every section of the venue");
        }

        Event saved = eventRepository.save(event);
        return eventService.toDetailDto(saved, 0L);
    }

    @Transactional(readOnly = true)
    public List<EventSummaryDto> listAllEvents() {
        List<Event> events = eventRepository.findAll(Sort.by(Sort.Direction.ASC, "eventDate"));
        List<UUID> ids = events.stream().map(Event::getId).toList();
        Map<UUID, Long> occupied = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Object[] row : ticketRepository.countActiveByEventIds(
                    ids, List.of(TicketStatus.PENDING, TicketStatus.CONFIRMED))) {
                occupied.put((UUID) row[0], (Long) row[1]);
            }
        }
        return events.stream()
                .map(e -> eventService.toSummaryDto(e, occupied.getOrDefault(e.getId(), 0L)))
                .toList();
    }

    @Transactional
    public EventDetailDto updateEventStatus(UUID eventId, EventStatus status) {
        Event event = eventRepository.findDetailById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        event.setStatus(status);
        Event saved = eventRepository.save(event);
        long occupied = ticketRepository.countByEventIdAndStatusIn(
                eventId, List.of(TicketStatus.PENDING, TicketStatus.CONFIRMED));
        return eventService.toDetailDto(saved, occupied);
    }

    @Transactional(readOnly = true)
    public AdminSalesDashboardDto getSalesDashboard() {
        List<Event> events = eventRepository.findAll(Sort.by(Sort.Direction.ASC, "eventDate"));
        Map<UUID, long[]> salesByEvent = new HashMap<>();
        for (Object[] row : ticketRepository.aggregateConfirmedSalesByEvent(TicketStatus.CONFIRMED)) {
            UUID eventId = (UUID) row[0];
            long count = (Long) row[1];
            long revenue = (Long) row[2];
            salesByEvent.put(eventId, new long[]{count, revenue});
        }

        long totalRevenue = 0L;
        long totalConfirmed = 0L;
        List<AdminSalesDashboardDto.EventSalesRow> rows = new ArrayList<>();

        for (Event event : events) {
            long[] stats = salesByEvent.getOrDefault(event.getId(), new long[]{0L, 0L});
            long confirmed = stats[0];
            long revenue = stats[1];
            totalConfirmed += confirmed;
            totalRevenue += revenue;
            int capacity = event.getVenue().getCapacity();
            rows.add(new AdminSalesDashboardDto.EventSalesRow(
                    event.getId(),
                    event.getSlug(),
                    event.getTitle(),
                    event.getVenue().getCity(),
                    event.getVenue().getName(),
                    event.getEventDate(),
                    event.getStatus(),
                    capacity,
                    confirmed,
                    Math.max(0L, capacity - confirmed),
                    revenue));
        }

        long totalCancelled = ticketRepository.countByStatus(TicketStatus.CANCELLED);
        return new AdminSalesDashboardDto(totalRevenue, totalConfirmed, totalCancelled, events.size(), rows);
    }

    private String generateUniqueSlug(String title) {
        String normalized = Normalizer.normalize(title, Normalizer.Form.NFD)
                .replaceAll("[^\\p{ASCII}]", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        String base = normalized.isBlank() ? "gigstub-event" : normalized;
        if (!eventRepository.existsBySlug(base)) {
            return base;
        }
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        return base + "-" + suffix;
    }
}
