package com.mytaxi.service;

import org.springframework.http.HttpStatus;

/** A rule of the business was broken (driver offline, no balance, ...). Maps to HTTP 409/400. */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;

    public BusinessException(String message) {
        this(message, HttpStatus.CONFLICT);
    }

    public BusinessException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
