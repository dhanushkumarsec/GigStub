package com.gigstub.dto.admin;

import com.gigstub.domain.enums.EventStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CreateEventRequest(
        @NotNull UUID venueId,
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 300) String artistLineup,
        @NotBlank @Size(max = 80) String genre,
        @NotBlank String description,
        @NotBlank @Size(max = 60) String posterTag,
        @NotNull Instant eventDate,
        @NotNull Instant doorsOpenAt,
        EventStatus status,
        @NotEmpty @Valid List<PriceTierInput> priceTiers) {

    public record PriceTierInput(
            @NotNull UUID sectionId,
            @NotBlank @Size(max = 80) String tierName,
            @Positive long pricePaise) {
    }
}
