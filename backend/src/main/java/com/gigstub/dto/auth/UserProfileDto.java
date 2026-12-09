package com.gigstub.dto.auth;

import com.gigstub.domain.enums.UserRole;
import java.util.UUID;

public record UserProfileDto(
        UUID id,
        String email,
        String fullName,
        UserRole role) {
}
