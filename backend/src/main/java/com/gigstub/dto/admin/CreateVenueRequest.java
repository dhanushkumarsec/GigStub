package com.gigstub.dto.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateVenueRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 300) String address,
        @NotEmpty @Valid List<SectionLayoutRequest> sections) {

    public record SectionLayoutRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 30) String code,
            @NotEmpty @Valid List<RowLayoutRequest> rows) {
    }

    public record RowLayoutRequest(
            @NotBlank @Size(max = 10) String rowLabel,
            @Min(1) @Max(50) int seatCount) {
    }
}
