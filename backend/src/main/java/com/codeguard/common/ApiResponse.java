package com.codeguard.common;

import java.time.Instant;
import java.util.List;

public class ApiResponse {
    public record ErrorBody(
            String code,
            String message,
            String correlationId,
            Instant timestamp,
            List<FieldViolation> violations
    ) {}

    public record FieldViolation(String field, String message) {}

    public record PageResult<T>(
            List<T> items,
            int page,
            int size,
            long totalItems,
            int totalPages
    ) {}

    public record MessageResponse(String message) {}
}
