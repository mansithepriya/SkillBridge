package com.skillbridge.service;

/**
 * Thrown when login credentials or session authorization checks fail.
 */
public class AuthenticationException extends SkillBridgeException {
    public AuthenticationException(String message) {
        super(message);
    }
}
