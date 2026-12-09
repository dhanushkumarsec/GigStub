package com.gigstub.controller;

import com.gigstub.dto.common.PageResponse;
import com.gigstub.dto.event.EventDetailDto;
import com.gigstub.dto.event.EventSummaryDto;
import com.gigstub.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
@Tag(name = "Events", description = "Public event discovery and details")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping
    @Operation(summary = "Browse published events with search, city, date range, and pagination")
    public PageResponse<EventSummaryDto> listEvents(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return eventService.listPublishedEvents(q, city, fromDate, toDate, page, size);
    }

    @GetMapping("/{idOrSlug}")
    @Operation(summary = "Get event details by UUID or URL slug")
    public EventDetailDto getEvent(@PathVariable String idOrSlug) {
        return eventService.getEventDetail(idOrSlug);
    }
}
