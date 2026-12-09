package com.gigstub.controller;

import com.gigstub.dto.booking.SeatMapResponse;
import com.gigstub.security.AuthenticatedUser;
import com.gigstub.service.SeatEventBroadcaster;
import com.gigstub.service.SeatMapService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/events/{eventId}/seats")
@Tag(name = "Seat Map", description = "Live seat availability and SSE stream")
public class SeatMapController {

    private final SeatMapService seatMapService;
    private final SeatEventBroadcaster broadcaster;

    public SeatMapController(SeatMapService seatMapService, SeatEventBroadcaster broadcaster) {
        this.seatMapService = seatMapService;
        this.broadcaster = broadcaster;
    }

    @GetMapping
    @Operation(summary = "Get seat map with live FREE, HELD, BOOKED, and MINE states")
    public SeatMapResponse getSeatMap(
            @PathVariable UUID eventId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        UUID userId = currentUser != null ? currentUser.userId() : null;
        return seatMapService.getSeatMap(eventId, userId);
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to real-time seat status updates via SSE")
    public SseEmitter streamSeatUpdates(@PathVariable UUID eventId) {
        return broadcaster.subscribe(eventId);
    }
}
