package com.skillbridge.service;

/**
 * Thrown when input validation fails (missing fields, invalid bounds, duplicate state).
 */
public class ValidationException extends SkillBridgeException {
    public ValidationException(String message) {
        super(message);
    }
}
