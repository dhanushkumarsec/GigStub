package com.gigstub.controller;

import com.gigstub.dto.event.VenueSummaryDto;
import com.gigstub.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/venues")
@Tag(name = "Venues", description = "Venue listing and section layouts")
public class VenueController {

    private final EventService eventService;

    public VenueController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping
    @Operation(summary = "List all venues with their sections")
    public List<VenueSummaryDto> listVenues() {
        return eventService.listVenues();
    }
}
