package com.ridehailing.time;

import java.time.LocalDateTime;

/**
 * Deterministic simulated clock for reproducible runs.
 */
public final class SimulatedClock {

    private LocalDateTime currentTime;

    public SimulatedClock(LocalDateTime initialTime) {
        if (initialTime == null) {
            throw new IllegalArgumentException("Initial time cannot be null");
        }
        this.currentTime = initialTime;
    }

    public LocalDateTime now() {
        return currentTime;
    }

    public LocalDateTime advanceMinutes(long minutes) {
        if (minutes < 0) {
            throw new IllegalArgumentException("Cannot move simulated clock backwards");
        }
        currentTime = currentTime.plusMinutes(minutes);
        return currentTime;
    }

    public LocalDateTime advanceTo(LocalDateTime target) {
        if (target == null || target.isBefore(currentTime)) {
            throw new IllegalArgumentException("Target time cannot be null or in the past");
        }
        currentTime = target;
        return currentTime;
    }
}
