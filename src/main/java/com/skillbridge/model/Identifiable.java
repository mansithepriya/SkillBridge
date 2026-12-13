package com.skillbridge.model;

/**
 * Common contract for domain entities persisted with a surrogate primary key.
 */
public interface Identifiable {
    long getId();
    void setId(long id);
}
