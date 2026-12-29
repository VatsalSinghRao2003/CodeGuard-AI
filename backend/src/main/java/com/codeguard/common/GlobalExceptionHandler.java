package com.codeguard.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse.ErrorBody> handleApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new ApiResponse.ErrorBody(
                ex.getCode(),
                ex.getMessage(),
                MDC.get("correlationId"),
                Instant.now(),
                List.of()
        ));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse.ErrorBody> handleValidation(MethodArgumentNotValidException ex) {
        List<ApiResponse.FieldViolation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(this::toViolation)
                .toList();
        return ResponseEntity.badRequest().body(new ApiResponse.ErrorBody(
                "VALIDATION_ERROR",
                "Request validation failed",
                MDC.get("correlationId"),
                Instant.now(),
                violations
        ));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse.ErrorBody> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse.ErrorBody(
                "FORBIDDEN",
                "You do not have permission to perform this action",
                MDC.get("correlationId"),
                Instant.now(),
                List.of()
        ));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse.ErrorBody> handleUploadSize(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(new ApiResponse.ErrorBody(
                "UPLOAD_TOO_LARGE",
                "Uploaded file exceeds the maximum allowed size",
                MDC.get("correlationId"),
                Instant.now(),
                List.of()
        ));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse.ErrorBody> handleUnexpected(Exception ex) {
        log.error("Unhandled exception [correlationId={}]", MDC.get("correlationId"), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse.ErrorBody(
                "INTERNAL_ERROR",
                "An unexpected internal error occurred",
                MDC.get("correlationId"),
                Instant.now(),
                List.of()
        ));
    }

    private ApiResponse.FieldViolation toViolation(FieldError err) {
        return new ApiResponse.FieldViolation(err.getField(), err.getDefaultMessage());
    }
}
