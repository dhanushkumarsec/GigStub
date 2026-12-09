package com.gigstub.controller;

import com.gigstub.dto.booking.BookingResponse;
import com.gigstub.dto.booking.CreateBookingRequest;
import com.gigstub.security.AuthenticatedUser;
import com.gigstub.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Bookings & Tickets", description = "Idempotent checkout, My Tickets, and cancellations")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Confirm held seats and execute idempotent payment")
    public BookingResponse createBooking(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return bookingService.confirmBooking(currentUser.userId(), idempotencyKey, request);
    }

    @GetMapping("/bookings/me")
    @Operation(summary = "List the authenticated user's bookings and tickets")
    public List<BookingResponse> getMyBookings(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return bookingService.getMyBookings(currentUser.userId());
    }

    @GetMapping("/bookings/{bookingId}")
    @Operation(summary = "Get a specific booking owned by the authenticated user")
    public BookingResponse getBooking(
            @PathVariable UUID bookingId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return bookingService.getBooking(currentUser.userId(), bookingId);
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    @Operation(summary = "Cancel a confirmed booking and release all its seats")
    public BookingResponse cancelBooking(
            @PathVariable UUID bookingId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return bookingService.cancelBooking(currentUser.userId(), bookingId);
    }

    @PostMapping("/tickets/{ticketId}/cancel")
    @Operation(summary = "Cancel a single confirmed ticket and release its seat")
    public BookingResponse cancelTicket(
            @PathVariable UUID ticketId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return bookingService.cancelTicket(currentUser.userId(), ticketId);
    }
}
