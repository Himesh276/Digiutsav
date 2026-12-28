package com.eventplatform.shared;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public record ErrorBody(
            boolean success,
            String code,
            String message,
            Map<String, String> fieldErrors,
            Instant timestamp
    ) {}

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ErrorBody> handleAppException(AppException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(new ErrorBody(false, ex.getCode(), ex.getMessage(), Map.of(), Instant.now()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorBody> handleUnreadableBody(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(new ErrorBody(false, "INVALID_REQUEST_BODY", "Malformed or incomplete request body.", Map.of(), Instant.now()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorBody> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError err : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(err.getField(), err.getDefaultMessage());
        }
        return ResponseEntity.badRequest()
                .body(new ErrorBody(false, "VALIDATION_ERROR", "Please check the submitted fields.", errors, Instant.now()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorBody> handleDataIntegrity(DataIntegrityViolationException ex) {
        String root = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : "";
        if (root.contains("excl_no_overlap_exclusive_allocations")) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ErrorBody(false, "RESOURCE_CONFLICT",
                            "This resource is already reserved or held for the selected time range.", Map.of(), Instant.now()));
        }
        if (root.contains("uq_users_email_lower")) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ErrorBody(false, "EMAIL_EXISTS", "An account with this email already exists.", Map.of(), Instant.now()));
        }
        log.warn("Data integrity violation handled: {}", root);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorBody(false, "DATA_CONFLICT", "The requested change conflicts with existing records.", Map.of(), Instant.now()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorBody> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ErrorBody(false, "FORBIDDEN", "You do not have permission to perform this action.", Map.of(), Instant.now()));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorBody> handleAuth(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ErrorBody(false, "UNAUTHORIZED", "Authentication required.", Map.of(), Instant.now()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorBody> handleIllegalArg(IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(new ErrorBody(false, "INVALID_ARGUMENT", ex.getMessage(), Map.of(), Instant.now()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorBody> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorBody(false, "INTERNAL_ERROR", "An unexpected error occurred. Please try again later.", Map.of(), Instant.now()));
    }
}
