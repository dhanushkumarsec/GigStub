package com.gigstub.service;

import com.gigstub.config.GigStubProperties;
import com.gigstub.domain.entity.Booking;
import com.gigstub.domain.entity.Event;
import com.gigstub.domain.entity.EventPriceTier;
import com.gigstub.domain.entity.Payment;
import com.gigstub.domain.entity.Seat;
import com.gigstub.domain.entity.Ticket;
import com.gigstub.domain.entity.User;
import com.gigstub.domain.enums.BookingStatus;
import com.gigstub.domain.enums.EventStatus;
import com.gigstub.domain.enums.PaymentStatus;
import com.gigstub.domain.enums.TicketStatus;
import com.gigstub.dto.booking.BookingResponse;
import com.gigstub.dto.booking.CreateBookingRequest;
import com.gigstub.dto.booking.TicketDto;
import com.gigstub.exception.BadRequestException;
import com.gigstub.exception.ConflictException;
import com.gigstub.exception.ForbiddenException;
import com.gigstub.exception.GatewayTimeoutException;
import com.gigstub.exception.PaymentFailedException;
import com.gigstub.exception.ResourceNotFoundException;
import com.gigstub.repository.BookingRepository;
import com.gigstub.repository.EventRepository;
import com.gigstub.repository.PaymentRepository;
import com.gigstub.repository.SeatRepository;
import com.gigstub.repository.TicketRepository;
import com.gigstub.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final TicketRepository ticketRepository;
    private final PaymentRepository paymentRepository;
    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;
    private final UserRepository userRepository;
    private final SeatHoldService seatHoldService;
    private final RedisRateLimiterService rateLimiter;
    private final MockPaymentGateway paymentGateway;
    private final QrSigningService qrSigningService;
    private final SeatEventBroadcaster broadcaster;
    private final GigStubProperties properties;
    private final TransactionTemplate transactionTemplate;

    public BookingService(
            BookingRepository bookingRepository,
            TicketRepository ticketRepository,
            PaymentRepository paymentRepository,
            EventRepository eventRepository,
            SeatRepository seatRepository,
            UserRepository userRepository,
            SeatHoldService seatHoldService,
            RedisRateLimiterService rateLimiter,
            MockPaymentGateway paymentGateway,
            QrSigningService qrSigningService,
            SeatEventBroadcaster broadcaster,
            GigStubProperties properties,
            TransactionTemplate transactionTemplate) {
        this.bookingRepository = bookingRepository;
        this.ticketRepository = ticketRepository;
        this.paymentRepository = paymentRepository;
        this.eventRepository = eventRepository;
        this.seatRepository = seatRepository;
        this.userRepository = userRepository;
        this.seatHoldService = seatHoldService;
        this.rateLimiter = rateLimiter;
        this.paymentGateway = paymentGateway;
        this.qrSigningService = qrSigningService;
        this.broadcaster = broadcaster;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
    }

    public BookingResponse confirmBooking(UUID userId, String idempotencyKey, CreateBookingRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BadRequestException("Idempotency-Key header is required");
        }
        String normalizedKey = idempotencyKey.trim();

        rateLimiter.checkBookingLimit(userId);

        Optional<Booking> existingOpt = bookingRepository.findByUserIdAndIdempotencyKey(userId, normalizedKey);
        if (existingOpt.isPresent()) {
            return resolveIdempotentOutcome(existingOpt.get().getId());
        }

        List<UUID> uniqueSeatIds = new ArrayList<>(new LinkedHashSet<>(request.seatIds()));
        if (uniqueSeatIds.size() > properties.getBooking().getMaxSeatsPerHold()) {
            throw new BadRequestException("Maximum " + properties.getBooking().getMaxSeatsPerHold() + " seats per booking");
        }

        PendingCheckout pending;
        try {
            pending = transactionTemplate.execute(status -> createPendingBooking(
                    userId, request.eventId(), uniqueSeatIds, normalizedKey));
        } catch (DataIntegrityViolationException ex) {
            Optional<Booking> retryExisting = bookingRepository.findByUserIdAndIdempotencyKey(userId, normalizedKey);
            if (retryExisting.isPresent()) {
                return resolveIdempotentOutcome(retryExisting.get().getId());
            }
            throw new ConflictException("SEAT_ALREADY_BOOKED", "One or more selected seats are already booked");
        }

        if (pending == null) {
            throw new IllegalStateException("Failed to initialize pending booking");
        }

        MockPaymentGateway.ChargeResult charge = paymentGateway.charge(
                normalizedKey,
                pending.totalPaise(),
                request.paymentMethodToken());

        if (charge.outcome() == MockPaymentGateway.Outcome.TIMEOUT) {
            throw new GatewayTimeoutException(
                    "Payment gateway timed out; booking is pending reconciliation.");
        }

        BookingResponse response = transactionTemplate.execute(status -> finalizeBooking(
                pending.bookingId(),
                userId,
                pending.eventId(),
                uniqueSeatIds,
                charge));

        if (charge.outcome() == MockPaymentGateway.Outcome.FAILED) {
            throw new PaymentFailedException(charge.failureReason());
        }

        return response;
    }

    private PendingCheckout createPendingBooking(
            UUID userId,
            UUID eventId,
            List<UUID> seatIds,
            String idempotencyKey) {

        Event event = eventRepository.findDetailById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new BadRequestException("Event is not open for booking");
        }
        if (!Instant.now().isBefore(event.getEventDate())) {
            throw new BadRequestException("Event has already started");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // Re-check Redis holds inside the DB transaction before creating PENDING tickets.
        if (!seatHoldService.verifyHoldsOwnedByUser(eventId, userId, seatIds)) {
            throw new ConflictException(
                    "HOLD_EXPIRED_OR_MISSING",
                    "Your 5-minute seat hold expired or is missing. Please re-select seats.");
        }

        List<Seat> seats = seatRepository.findByVenueIdAndIdIn(event.getVenue().getId(), seatIds);
        if (seats.size() != seatIds.size()) {
            throw new BadRequestException("One or more seats do not belong to this event's venue");
        }

        Map<UUID, EventPriceTier> tiersBySection = event.getPriceTiers().stream()
                .collect(Collectors.toMap(t -> t.getSection().getId(), Function.identity()));

        Booking booking = new Booking();
        booking.setBookingCode("GS-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        booking.setUser(user);
        booking.setEvent(event);
        booking.setStatus(BookingStatus.PENDING);
        booking.setIdempotencyKey(idempotencyKey);
        booking.setExpiresAt(Instant.now().plusSeconds(properties.getBooking().getPendingTimeoutSeconds()));

        long totalPaise = 0L;
        for (Seat seat : seats) {
            EventPriceTier tier = tiersBySection.get(seat.getSection().getId());
            if (tier == null) {
                throw new BadRequestException("No price tier configured for section " + seat.getSection().getCode());
            }
            String ticketCode = "TKT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
            Ticket ticket = new Ticket();
            ticket.setTicketCode(ticketCode);
            ticket.setBooking(booking);
            ticket.setEvent(event);
            ticket.setSeat(seat);
            ticket.setPricePaise(tier.getPricePaise());
            ticket.setStatus(TicketStatus.PENDING);
            ticket.setQrPayload(qrSigningService.createPayload(ticketCode, eventId, seat.getSeatCode()));
            booking.getTickets().add(ticket);
            totalPaise += tier.getPricePaise();
        }
        booking.setTotalPaise(totalPaise);

        // Flush immediately so PostgreSQL enforces uq_tickets_active_event_seat before payment runs.
        Booking savedBooking = bookingRepository.saveAndFlush(booking);

        Payment payment = new Payment();
        payment.setBooking(savedBooking);
        payment.setIdempotencyKey(idempotencyKey);
        payment.setAmountPaise(totalPaise);
        payment.setCurrency("INR");
        payment.setStatus(PaymentStatus.INITIATED);
        paymentRepository.saveAndFlush(payment);

        return new PendingCheckout(savedBooking.getId(), eventId, totalPaise);
    }

    private BookingResponse finalizeBooking(
            UUID bookingId,
            UUID userId,
            UUID eventId,
            List<UUID> seatIds,
            MockPaymentGateway.ChargeResult charge) {

        Booking booking = bookingRepository.findDetailById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        Payment payment = paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found"));

        if (charge.outcome() == MockPaymentGateway.Outcome.SUCCEEDED) {
            Instant now = Instant.now();
            payment.setStatus(PaymentStatus.SUCCEEDED);
            payment.setGatewayRef(charge.gatewayRef());
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setConfirmedAt(now);
            booking.setExpiresAt(null);
            for (Ticket ticket : booking.getTickets()) {
                ticket.setStatus(TicketStatus.CONFIRMED);
            }
            bookingRepository.save(booking);
            paymentRepository.save(payment);

            seatHoldService.releaseSeatsOwnedByUser(eventId, userId, seatIds);
            broadcaster.publish(eventId, seatIds, "BOOKED");
            return toBookingResponse(booking, payment);
        } else {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(charge.failureReason());
            booking.setStatus(BookingStatus.FAILED);
            booking.setExpiresAt(null);
            for (Ticket ticket : booking.getTickets()) {
                ticket.setStatus(TicketStatus.FAILED);
            }
            bookingRepository.save(booking);
            paymentRepository.save(payment);

            seatHoldService.releaseSeatsOwnedByUser(eventId, userId, seatIds);
            return null;
        }
    }

    private BookingResponse resolveIdempotentOutcome(UUID bookingId) {
        return transactionTemplate.execute(status -> {
            Booking existing = bookingRepository.findDetailById(bookingId)
                    .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
            Payment payment = paymentRepository.findByBookingId(bookingId).orElse(null);

            return switch (existing.getStatus()) {
                case CONFIRMED, CANCELLED -> toBookingResponse(existing, payment);
                case FAILED, EXPIRED -> throw new PaymentFailedException(
                        payment != null && payment.getFailureReason() != null
                                ? payment.getFailureReason()
                                : "Previous payment attempt failed for this idempotency key");
                case PENDING -> throw new ConflictException(
                        "BOOKING_IN_PROGRESS",
                        "A checkout with this Idempotency-Key is currently in progress");
            };
        });
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getMyBookings(UUID userId) {
        List<Booking> bookings = bookingRepository.findAllByUserIdWithDetails(userId);
        return bookings.stream()
                .map(b -> toBookingResponse(b, paymentRepository.findByBookingId(b.getId()).orElse(null)))
                .toList();
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(UUID userId, UUID bookingId) {
        Booking booking = bookingRepository.findDetailById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (!booking.getUser().getId().equals(userId)) {
            throw new ForbiddenException("You do not have access to this booking");
        }
        Payment payment = paymentRepository.findByBookingId(bookingId).orElse(null);
        return toBookingResponse(booking, payment);
    }

    @Transactional
    public BookingResponse cancelBooking(UUID userId, UUID bookingId) {
        Booking booking = bookingRepository.findDetailById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (!booking.getUser().getId().equals(userId)) {
            throw new ForbiddenException("You do not have access to this booking");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be cancelled");
        }
        if (!Instant.now().isBefore(booking.getEvent().getEventDate())) {
            throw new BadRequestException("Cannot cancel tickets after the event has started");
        }

        Instant now = Instant.now();
        List<UUID> freedSeats = new ArrayList<>();
        for (Ticket ticket : booking.getTickets()) {
            if (ticket.getStatus() == TicketStatus.CONFIRMED) {
                ticket.setStatus(TicketStatus.CANCELLED);
                ticket.setCancelledAt(now);
                freedSeats.add(ticket.getSeat().getId());
            }
        }
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(now);
        bookingRepository.save(booking);

        Payment payment = paymentRepository.findByBookingId(bookingId).orElse(null);
        if (payment != null && payment.getStatus() == PaymentStatus.SUCCEEDED) {
            payment.setStatus(PaymentStatus.REFUNDED);
            paymentRepository.save(payment);
        }

        broadcaster.publish(booking.getEvent().getId(), freedSeats, "RELEASED");
        return toBookingResponse(booking, payment);
    }

    @Transactional
    public BookingResponse cancelTicket(UUID userId, UUID ticketId) {
        Ticket ticket = ticketRepository.findDetailById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found"));
        Booking booking = bookingRepository.findDetailById(ticket.getBooking().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (!booking.getUser().getId().equals(userId)) {
            throw new ForbiddenException("You do not have access to this ticket");
        }
        if (ticket.getStatus() != TicketStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed tickets can be cancelled");
        }
        if (!Instant.now().isBefore(booking.getEvent().getEventDate())) {
            throw new BadRequestException("Cannot cancel tickets after the event has started");
        }

        Instant now = Instant.now();
        ticket.setStatus(TicketStatus.CANCELLED);
        ticket.setCancelledAt(now);
        ticketRepository.save(ticket);

        boolean anyRemaining = booking.getTickets().stream()
                .anyMatch(t -> t.getId().equals(ticketId) ? false : t.getStatus() == TicketStatus.CONFIRMED);

        Payment payment = paymentRepository.findByBookingId(booking.getId()).orElse(null);
        if (!anyRemaining) {
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancelledAt(now);
            bookingRepository.save(booking);
            if (payment != null && payment.getStatus() == PaymentStatus.SUCCEEDED) {
                payment.setStatus(PaymentStatus.REFUNDED);
                paymentRepository.save(payment);
            }
        }

        broadcaster.publish(booking.getEvent().getId(), List.of(ticket.getSeat().getId()), "RELEASED");
        return toBookingResponse(booking, payment);
    }

    private BookingResponse toBookingResponse(Booking booking, Payment payment) {
        Event event = booking.getEvent();
        List<TicketDto> ticketDtos = booking.getTickets().stream()
                .sorted(Comparator.comparing(t -> t.getSeat().getSeatCode()))
                .map(t -> new TicketDto(
                        t.getId(),
                        t.getTicketCode(),
                        t.getSeat().getId(),
                        t.getSeat().getSeatCode(),
                        t.getSeat().getSection().getName(),
                        t.getSeat().getRowLabel(),
                        t.getSeat().getSeatNumber(),
                        t.getPricePaise(),
                        t.getStatus(),
                        t.getQrPayload(),
                        t.getCancelledAt()))
                .toList();

        return new BookingResponse(
                booking.getId(),
                booking.getBookingCode(),
                event.getId(),
                event.getSlug(),
                event.getTitle(),
                event.getArtistLineup(),
                event.getVenue().getName(),
                event.getVenue().getCity(),
                event.getEventDate(),
                event.getDoorsOpenAt(),
                booking.getStatus(),
                payment != null ? payment.getStatus() : PaymentStatus.INITIATED,
                payment != null ? payment.getGatewayRef() : null,
                booking.getTotalPaise(),
                booking.getCurrency(),
                booking.getConfirmedAt(),
                booking.getCancelledAt(),
                booking.getCreatedAt(),
                ticketDtos);
    }

    private record PendingCheckout(UUID bookingId, UUID eventId, long totalPaise) {
    }
}
