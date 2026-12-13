package com.skillbridge.service;

/**
 * Base runtime exception for SkillBridge business and persistence errors.
 */
public class SkillBridgeException extends RuntimeException {
    public SkillBridgeException(String message) {
        super(message);
    }

    public SkillBridgeException(String message, Throwable cause) {
        super(message, cause);
    }
}
