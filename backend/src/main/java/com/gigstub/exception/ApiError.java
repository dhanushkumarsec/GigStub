package com.gigstub.exception;

import java.time.Instant;
import java.util.Map;

public record ApiError(
        int status,
        String code,
        String message,
        Instant timestamp,
        Map<String, String> details) {

    public static ApiError of(int status, String code, String message) {
        return new ApiError(status, code, message, Instant.now(), Map.of());
    }

    public static ApiError of(int status, String code, String message, Map<String, String> details) {
        return new ApiError(status, code, message, Instant.now(), details);
    }
}
