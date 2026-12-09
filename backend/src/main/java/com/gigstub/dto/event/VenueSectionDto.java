package com.gigstub.dto.event;

import java.util.UUID;

public record VenueSectionDto(
        UUID id,
        String name,
        String code,
        int displayOrder) {
}
