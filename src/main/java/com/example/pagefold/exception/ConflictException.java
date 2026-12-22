package com.example.pagefold.exception;

/** The request is valid, but conflicts with the current state (duplicate email, not enough stock...). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
