package com.upimesh.exception;

import com.upimesh.exception.DomainExceptions.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> validation(MethodArgumentNotValidException ex) {
        Map<String, Object> body = base("VALIDATION_FAILED", ex.getMessage());
        Map<String, String> fields = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(f -> fields.put(f.getField(), f.getDefaultMessage()));
        body.put("fieldErrors", fields);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(UnknownAccountException.class)
    public ResponseEntity<Map<String, Object>> unknownAccount(UnknownAccountException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(base("UNKNOWN_ACCOUNT", ex.getMessage()));
    }

    @ExceptionHandler(InsufficientFundsException.class)
    public ResponseEntity<Map<String, Object>> insufficientFunds(InsufficientFundsException ex) {
        return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(base("INSUFFICIENT_FUNDS", ex.getMessage()));
    }

    @ExceptionHandler(BlockedDeviceException.class)
    public ResponseEntity<Map<String, Object>> blockedDevice(BlockedDeviceException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(base("BLOCKED_DEVICE", ex.getMessage()));
    }

    @ExceptionHandler({TamperedPacketException.class, StalePacketException.class,
            FutureDatedPacketException.class, HighRiskTransactionException.class})
    public ResponseEntity<Map<String, Object>> badPacket(Exception ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(base("INVALID_PACKET", ex.getMessage()));
    }

    @ExceptionHandler(DuplicatePacketException.class)
    public ResponseEntity<Map<String, Object>> duplicate(DuplicatePacketException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(base("DUPLICATE_PACKET", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> illegalArg(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(base("BAD_REQUEST", ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> generic(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(base("INTERNAL_ERROR", "Internal server error"));
    }

    private Map<String, Object> base(String code, String message) {
        Map<String, Object> m = new HashMap<>();
        m.put("timestamp", Instant.now().toString());
        m.put("errorCode", code);
        m.put("message", message);
        return m;
    }
}
