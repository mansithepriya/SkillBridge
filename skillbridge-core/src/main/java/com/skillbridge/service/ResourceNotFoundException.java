package com.skillbridge.service;

/**
 * Thrown when a requested domain entity (student, project, or invitation) does not exist.
 */
public class ResourceNotFoundException extends SkillBridgeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
