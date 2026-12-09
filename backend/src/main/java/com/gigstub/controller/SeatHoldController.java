package com.gigstub.controller;

import com.gigstub.dto.booking.SeatHoldRequest;
import com.gigstub.dto.booking.SeatHoldResponse;
import com.gigstub.security.AuthenticatedUser;
import com.gigstub.service.SeatHoldService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events/{eventId}/holds")
@Tag(name = "Seat Holds", description = "Atomic Redis 5-minute seat holds")
public class SeatHoldController {

    private final SeatHoldService seatHoldService;

    public SeatHoldController(SeatHoldService seatHoldService) {
        this.seatHoldService = seatHoldService;
    }

    @PostMapping
    @Operation(summary = "Acquire a 5-minute Redis NX hold on a seat and refresh user hold TTL")
    public SeatHoldResponse holdSeat(
            @PathVariable UUID eventId,
            @Valid @RequestBody SeatHoldRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return seatHoldService.holdSeat(eventId, request.seatId(), currentUser.userId());
    }

    @DeleteMapping("/{seatId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Release a held seat owned by the authenticated user")
    public void releaseSeat(
            @PathVariable UUID eventId,
            @PathVariable UUID seatId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        seatHoldService.releaseSeat(eventId, seatId, currentUser.userId());
    }
}
