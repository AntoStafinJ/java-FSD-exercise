package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.VehicleType;
import java.util.Objects;

public final class FareEstimate {

    private final VehicleType vehicleType;
    private final double distanceKm;
    private final long estimatedMinutes;
    private final double surgeMultiplier;
    private final Money estimatedTotal;

    public FareEstimate(VehicleType vehicleType, double distanceKm, long estimatedMinutes,
                        double surgeMultiplier, Money estimatedTotal) {
        this.vehicleType = Objects.requireNonNull(vehicleType, "vehicleType cannot be null");
        this.distanceKm = distanceKm;
        this.estimatedMinutes = estimatedMinutes;
        this.surgeMultiplier = surgeMultiplier;
        this.estimatedTotal = Objects.requireNonNull(estimatedTotal, "estimatedTotal cannot be null");
    }

    public VehicleType getVehicleType() {
        return vehicleType;
    }

    public double getDistanceKm() {
        return distanceKm;
    }

    public long getEstimatedMinutes() {
        return estimatedMinutes;
    }

    public double getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public Money getEstimatedTotal() {
        return estimatedTotal;
    }

    @Override
    public String toString() {
        return String.format("%-12s | %.2f km | %2d min | surge %.1fx | Est: %s",
                vehicleType.getDisplayName(), distanceKm, estimatedMinutes, surgeMultiplier, estimatedTotal);
    }
}
