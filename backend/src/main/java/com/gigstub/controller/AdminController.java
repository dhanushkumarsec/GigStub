package com.gigstub.controller;

import com.gigstub.dto.admin.AdminSalesDashboardDto;
import com.gigstub.dto.admin.CreateEventRequest;
import com.gigstub.dto.admin.CreateVenueRequest;
import com.gigstub.dto.admin.UpdateEventStatusRequest;
import com.gigstub.dto.event.EventDetailDto;
import com.gigstub.dto.event.EventSummaryDto;
import com.gigstub.dto.event.VenueSummaryDto;
import com.gigstub.security.AuthenticatedUser;
import com.gigstub.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Admin venue, event, and sales management")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @PostMapping("/venues")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a venue with sections and seat layout")
    public VenueSummaryDto createVenue(@Valid @RequestBody CreateVenueRequest request) {
        return adminService.createVenue(request);
    }

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an event with section price tiers")
    public EventDetailDto createEvent(
            @Valid @RequestBody CreateEventRequest request,
            @AuthenticationPrincipal AuthenticatedUser adminUser) {
        return adminService.createEvent(request, adminUser.userId());
    }

    @GetMapping("/events")
    @Operation(summary = "List all events across all statuses")
    public List<EventSummaryDto> listAllEvents() {
        return adminService.listAllEvents();
    }

    @PatchMapping("/events/{eventId}/status")
    @Operation(summary = "Update an event's status")
    public EventDetailDto updateEventStatus(
            @PathVariable UUID eventId,
            @Valid @RequestBody UpdateEventStatusRequest request) {
        return adminService.updateEventStatus(eventId, request.status());
    }

    @GetMapping("/sales")
    @Operation(summary = "Get ticket sales and revenue dashboard")
    public AdminSalesDashboardDto getSalesDashboard() {
        return adminService.getSalesDashboard();
    }
}
