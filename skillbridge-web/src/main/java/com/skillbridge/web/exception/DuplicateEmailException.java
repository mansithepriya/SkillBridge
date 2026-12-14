package com.skillbridge.web.exception;

/**
 * Signals a conflict caused by attempting to register an already-used email address.
 */
public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException(String message) {
        super(message);
    }
}
