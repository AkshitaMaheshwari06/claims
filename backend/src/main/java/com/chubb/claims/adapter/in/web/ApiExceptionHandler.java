package com.chubb.claims.adapter.in.web;

import com.chubb.claims.adapter.in.web.dto.ClaimDtos;
import com.chubb.claims.application.ClaimAccessDeniedException;
import com.chubb.claims.application.ClaimNotFoundException;
import com.chubb.claims.domain.InvalidClaimTransitionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * Translates domain and application failures into HTTP once, here, so that controllers stay
 * free of try/catch and every endpoint returns the same error shape.
 *
 * <p>Status choices worth defending: an illegal lifecycle move is 409 Conflict, not 400 — the
 * request was well formed, the claim was simply not in a state that permits it, and the client
 * should re-read the claim rather than re-write the payload. An access-denied claim returns
 * 404, not 403, so the API does not confirm the existence of other people's claims.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ClaimNotFoundException.class)
    public ResponseEntity<ClaimDtos.ApiError> notFound(ClaimNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ClaimDtos.ApiError.of("CLAIM_NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(ClaimAccessDeniedException.class)
    public ResponseEntity<ClaimDtos.ApiError> accessDenied(ClaimAccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ClaimDtos.ApiError.of("CLAIM_NOT_FOUND", "claim not found"));
    }

    @ExceptionHandler(InvalidClaimTransitionException.class)
    public ResponseEntity<ClaimDtos.ApiError> invalidTransition(InvalidClaimTransitionException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ClaimDtos.ApiError.of("INVALID_CLAIM_TRANSITION", ex.getMessage()));
    }

    /** Bean-validation failures on the request body. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ClaimDtos.ApiError> validation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest()
                .body(ClaimDtos.ApiError.of("VALIDATION_FAILED", detail));
    }

    /** Domain invariant breaches (negative money, blank reason, future incident date). */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ClaimDtos.ApiError> badInput(IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(ClaimDtos.ApiError.of("INVALID_REQUEST", ex.getMessage()));
    }
}
