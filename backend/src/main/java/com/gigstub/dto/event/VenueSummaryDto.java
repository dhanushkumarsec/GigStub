package com.gigstub.dto.event;

import java.util.List;
import java.util.UUID;

public record VenueSummaryDto(
        UUID id,
        String name,
        String city,
        String address,
        int capacity,
        List<VenueSectionDto> sections) {
}
