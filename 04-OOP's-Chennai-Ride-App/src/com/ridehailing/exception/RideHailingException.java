package com.ridehailing.exception;

/**
 * Base checked exception for domain/business failures in the ride-hailing engine.
 */
public class RideHailingException extends Exception {

    public RideHailingException(String message) {
        super(message);
    }
}
