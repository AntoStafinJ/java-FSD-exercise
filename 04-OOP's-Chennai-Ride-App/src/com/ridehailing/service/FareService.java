package com.ridehailing.service;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.model.vehicle.Vehicle;
import com.ridehailing.model.vehicle.VehicleType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class FareService {

    public static final String COUPON_FIRSTRIDE = "FIRSTRIDE";
    private static final Money COUPON_DISCOUNT = Money.of(50);
    private static final Money COUPON_MIN_TRIP_FARE = Money.of(100);
    private static final double MATCH_RADIUS_KM = 7.5;

    public double calculateSurge(Location pickup, VehicleType type, LocalDateTime time,
                                 int openRequestsNearPickup, List<Captain> captains) {
        double surge = 1.0;
        boolean peak = ServiceArea.isPeakHour(time);
        if (peak) {
            surge += 0.1;
            if (ServiceArea.isHotspot(pickup)) {
                surge += 0.3;
            }
        }
        int demand = openRequestsNearPickup + 1;
        long supply = captains.stream()
                .filter(c -> c.getStatus().canReceiveOffers())
                .filter(c -> c.getVehicle().getType() == type)
                .filter(c -> c.getLocation().isWithinKm(pickup, MATCH_RADIUS_KM))
                .count();

        if (supply == 0) {
            surge += 0.5;
        } else if (demand > supply) {
            surge += 0.25 * (demand - supply) / supply;
        }
        BigDecimal rounded = BigDecimal.valueOf(surge).setScale(1, RoundingMode.HALF_UP);
        double capped = Math.min(2.0, rounded.doubleValue());
        return capped;
    }

    public List<FareEstimate> estimateAll(Location pickup, Location drop, LocalDateTime time,
                                          int openRequestsNearPickup, List<Captain> captains) {
        List<FareEstimate> estimates = new ArrayList<>();
        for (VehicleType type : VehicleType.values()) {
            estimates.add(estimateFor(type, pickup, drop, time, openRequestsNearPickup, captains));
        }
        return estimates;
    }

    public FareEstimate estimateFor(VehicleType type, Location pickup, Location drop, LocalDateTime time,
                                    int openRequestsNearPickup, List<Captain> captains) {
        Vehicle sample = sampleVehicle(type);
        double km = pickup.distanceTo(drop);
        boolean peak = ServiceArea.isPeakHour(time);
        boolean congested = ServiceArea.isCongestedZone(pickup) || ServiceArea.isCongestedZone(drop);
        long minutes = sample.travelMinutes(km, peak, congested);
        double surge = calculateSurge(pickup, type, time, openRequestsNearPickup, captains);

        FareReceipt estReceipt = buildReceipt(sample, km, minutes, 0L, surge, time, null, Money.ZERO, List.of());
        return new FareEstimate(type, km, minutes, surge, estReceipt.getTotal());
    }

    public FareReceipt buildReceipt(Vehicle vehicle, double distanceKm, long tripMinutes,
                                    long waitingMinutes, double surgeMultiplier, LocalDateTime startedAt,
                                    String couponCode, Customer customer) {
        Money previousFees = customer.getTotalOutstandingFees();
        List<OutstandingFee> settled = customer.clearOutstandingFees();
        if (couponCode != null && !couponCode.isBlank()) {
            customer.markCouponUsed(couponCode);
        }
        return buildReceipt(vehicle, distanceKm, tripMinutes, waitingMinutes, surgeMultiplier,
                startedAt, couponCode, previousFees, settled);
    }

    public FareReceipt buildReceipt(Vehicle vehicle, double distanceKm, long tripMinutes,
                                    long waitingMinutes, double surgeMultiplier, LocalDateTime startedAt,
                                    String couponCode, Money previousFees, List<OutstandingFee> settledFees) {
        Money fareBeforeSurge = vehicle.calculateBaseFare(distanceKm, tripMinutes);
        Money waitingCharge = waitingMinutes > 3 ? Money.of(waitingMinutes - 3) : Money.ZERO;
        double surgeExtraFactor = Math.max(0.0, surgeMultiplier - 1.0);
        Money surgeCharge = fareBeforeSurge.times(surgeExtraFactor);

        Money nightCharge = ServiceArea.isNightHour(startedAt)
                ? fareBeforeSurge.plus(surgeCharge).percent(20)
                : Money.ZERO;

        Money tripFare = fareBeforeSurge.plus(waitingCharge).plus(surgeCharge).plus(nightCharge);

        Money couponDiscount = Money.ZERO;
        if (COUPON_FIRSTRIDE.equalsIgnoreCase(couponCode)
                && !tripFare.isLessThan(COUPON_MIN_TRIP_FARE)
                && tripFare.isGreaterThan(vehicle.minimumFare())) {
            Money maxAllowedDiscount = tripFare.minus(vehicle.minimumFare());
            couponDiscount = COUPON_DISCOUNT.min(maxAllowedDiscount);
        }

        return new FareReceipt(fareBeforeSurge, waitingCharge, surgeCharge, nightCharge,
                couponDiscount, previousFees, settledFees);
    }

    private Vehicle sampleVehicle(VehicleType type) {
        return switch (type) {
            case BIKE -> new Bike("TN-00-AA-0001", "Sample");
            case AUTO -> new Auto("TN-00-AA-0002", "Sample");
            case CAB_ECONOMY -> new CabEconomy("TN-00-AA-0003", "Sample");
            case CAB_PREMIUM -> new CabPremium("TN-00-AA-0004", "Sample");
        };
    }
}
