package com.sievehub.api.exception;

import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.sievehub.api.exception.custom.MailboxNotFoundException;
import com.sievehub.api.exception.custom.UsernameTakenException;
import com.sievehub.api.model.dto.common.ErrorResponseDto;

import lombok.extern.slf4j.Slf4j;

/**
 * Client errors (4xx) are logged at DEBUG with status and code only; unexpected errors once at ERROR
 * with the stack trace. Messages of client errors are never logged, they may echo request data.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Another client's mailbox and a missing one get exactly the same answer. */
    @ExceptionHandler(MailboxNotFoundException.class)
    public ResponseEntity<ErrorResponseDto> handleMailboxNotFound(MailboxNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Mailbox not found");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponseDto> handleNoResource(NoResourceFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Not found");
    }

    @ExceptionHandler(UsernameTakenException.class)
    public ResponseEntity<ErrorResponseDto> handleUsernameTaken(UsernameTakenException ex) {
        return error(HttpStatus.CONFLICT, "USERNAME_TAKEN", ex.getMessage());
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponseDto> handleBadCredentials(BadCredentialsException ex) {
        return error(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponseDto> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponseDto> handleUnreadable(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Malformed request");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDto> handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred");
    }

    private static ResponseEntity<ErrorResponseDto> error(HttpStatus status, String code, String message) {
        if (status.is4xxClientError()) {
            log.atDebug().addKeyValue("status", status.value()).addKeyValue("code", code).log("Client error");
        }
        return ResponseEntity.status(status).body(new ErrorResponseDto(code, message));
    }
}
