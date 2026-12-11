package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.CaptainStatus;
import com.ridehailing.model.vehicle.VehicleType;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public class MatchingService {

    public static final double MAX_MATCH_RADIUS_KM = 7.5;
    private static final int MAX_REJECTIONS = 3;

    public String ineligibilityReason(Captain captain, Location pickup, VehicleType requestedType,
                                      PaymentMethod paymentMethod, LocalDateTime now,
                                      Set<String> excludedCaptainIds) {
        if (captain.getStatus() == CaptainStatus.KYC_PENDING) {
            return "KYC pending";
        }
        if (captain.getStatus() == CaptainStatus.OFFLINE) {
            return "offline";
        }
        if (captain.getStatus() == CaptainStatus.ON_RIDE) {
            return "on another ride";
        }
        if (captain.getLastDropTime() != null && now.isBefore(captain.getLastDropTime())) {
            return "not free before last drop time";
        }
        if (captain.getVehicle().getType() != requestedType) {
            return "wrong vehicle type (" + captain.getVehicle().getType().getDisplayName() + ")";
        }
        double distanceKm = captain.getLocation().distanceTo(pickup);
        if (distanceKm > MAX_MATCH_RADIUS_KM) {
            return String.format("too far (%.1f km at %s)", distanceKm, captain.getLocation().getName());
        }
        if (paymentMethod == PaymentMethod.CASH && captain.isBlockedForCash()) {
            return "blocked for cash rides (owes " + captain.getDuesOwed() + ")";
        }
        if (excludedCaptainIds != null && excludedCaptainIds.contains(captain.getId())) {
            return "already rejected or cancelled this ride";
        }
        return null;
    }

    public Captain dispatch(Ride ride, List<Captain> allCaptains, LocalDateTime now,
                            Set<String> excludedCaptainIds, List<String> offerLog)
            throws NoCaptainAvailableException, InvalidRideStatusException {
        Location pickup = ride.getRequest().getPickup();
        Location drop = ride.getRequest().getDrop();
        VehicleType type = ride.getRequest().getVehicleType();
        PaymentMethod method = ride.getRequest().getPaymentMethod();
        double tripDistanceKm = pickup.distanceTo(drop);

        List<Captain> eligible = new ArrayList<>();
        for (Captain c : allCaptains) {
            String reason = ineligibilityReason(c, pickup, type, method, now, excludedCaptainIds);
            if (reason == null) {
                eligible.add(c);
            } else if (offerLog != null && c.getVehicle().getType() == type) {
                offerLog.add("  Skipped " + c.getName() + " (" + c.getId() + "): " + reason);
            }
        }

        eligible.sort(Comparator
                .comparingDouble((Captain c) -> c.getLocation().distanceTo(pickup))
                .thenComparing(Captain::getId));

        int rejections = 0;
        for (Captain candidate : eligible) {
            candidate.recordOfferReceived();
            if (tripDistanceKm > candidate.getMaxPreferredTripKm()) {
                rejections++;
                if (offerLog != null) {
                    offerLog.add(String.format("  Offer to %s (%.2f km away) -> REJECTED (trip %.1f km > max %.1f km)",
                            candidate.getName(), candidate.getLocation().distanceTo(pickup),
                            tripDistanceKm, candidate.getMaxPreferredTripKm()));
                }
                excludedCaptainIds.add(candidate.getId());
                if (rejections >= MAX_REJECTIONS) {
                    break;
                }
                continue;
            }

            try {
                candidate.acceptRide(ride.getId(), now);
                double distToPickup = candidate.getLocation().distanceTo(pickup);
                long etaMins = candidate.getVehicle().travelMinutes(
                        distToPickup,
                        ServiceArea.isPeakHour(now),
                        ServiceArea.isCongestedZone(pickup));
                ride.assignCaptain(candidate, now, now.plusMinutes(etaMins));
                if (offerLog != null) {
                    offerLog.add(String.format("  Offer to %s (%.2f km away) -> ACCEPTED (ETA %d min)",
                            candidate.getName(), distToPickup, etaMins));
                }
                return candidate;
            } catch (Exception e) {
                if (offerLog != null) {
                    offerLog.add("  Offer to " + candidate.getName() + " failed: " + e.getMessage());
                }
            }
        }

        ride.cancel(CancellationReason.NO_CAPTAIN_AVAILABLE, CancellationReason.Party.SYSTEM, Money.ZERO, now);
        throw new NoCaptainAvailableException("No eligible captain available for " + ride.getId());
    }
}
