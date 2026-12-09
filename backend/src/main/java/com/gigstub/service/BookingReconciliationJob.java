package com.gigstub.service;

import com.gigstub.domain.entity.Booking;
import com.gigstub.domain.entity.Payment;
import com.gigstub.domain.entity.Ticket;
import com.gigstub.domain.enums.BookingStatus;
import com.gigstub.domain.enums.PaymentStatus;
import com.gigstub.domain.enums.TicketStatus;
import com.gigstub.repository.BookingRepository;
import com.gigstub.repository.PaymentRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reconciles stale PENDING bookings whose payment timed out or crashed before completion,
 * freeing seats in PostgreSQL, cleaning up lingering Redis holds, and notifying SSE listeners.
 */
@Service
public class BookingReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(BookingReconciliationJob.class);

    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final SeatHoldService seatHoldService;
    private final SeatEventBroadcaster broadcaster;

    public BookingReconciliationJob(
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            SeatHoldService seatHoldService,
            SeatEventBroadcaster broadcaster) {
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.seatHoldService = seatHoldService;
        this.broadcaster = broadcaster;
    }

    @Scheduled(fixedDelay = 30_000L)
    @Transactional
    public int reconcileExpiredPendingBookings() {
        List<Booking> staleBookings = bookingRepository.findExpiredPendingBookings(
                BookingStatus.PENDING, Instant.now());

        if (staleBookings.isEmpty()) {
            return 0;
        }

        int reconciled = 0;
        for (Booking booking : staleBookings) {
            booking.setStatus(BookingStatus.EXPIRED);
            booking.setExpiresAt(null);

            List<UUID> freedSeatIds = booking.getTickets().stream()
                    .peek(t -> {
                        if (t.getStatus() == TicketStatus.PENDING) {
                            t.setStatus(TicketStatus.EXPIRED);
                        }
                    })
                    .map(t -> t.getSeat().getId())
                    .toList();

            bookingRepository.save(booking);

            Payment payment = paymentRepository.findByBookingId(booking.getId()).orElse(null);
            if (payment != null && payment.getStatus() == PaymentStatus.INITIATED) {
                payment.setStatus(PaymentStatus.FAILED);
                payment.setFailureReason("Payment timed out and was expired by reconciliation");
                paymentRepository.save(payment);
            }

            seatHoldService.releaseSeatsOwnedByUser(
                    booking.getEvent().getId(),
                    booking.getUser().getId(),
                    freedSeatIds);
            broadcaster.publish(booking.getEvent().getId(), freedSeatIds, "RELEASED");
            reconciled++;
        }

        log.info("Reconciled {} expired pending booking(s)", reconciled);
        return reconciled;
    }
}
