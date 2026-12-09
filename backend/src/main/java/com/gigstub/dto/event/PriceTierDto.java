package com.gigstub.dto.event;

import java.util.UUID;

public record PriceTierDto(
        UUID id,
        UUID sectionId,
        String sectionName,
        String sectionCode,
        String tierName,
        long pricePaise,
        String currency) {
}
