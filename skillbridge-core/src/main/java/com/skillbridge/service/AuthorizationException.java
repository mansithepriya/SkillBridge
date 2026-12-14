package com.skillbridge.service;

/**
 * Thrown when an authenticated actor attempts an operation they do not own or lack permission for.
 */
public class AuthorizationException extends SkillBridgeException {
    public AuthorizationException(String message) {
        super(message);
    }
}
