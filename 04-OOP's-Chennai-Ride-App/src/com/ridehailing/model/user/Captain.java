package com.ridehailing.model.user;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.Vehicle;
import java.time.LocalDateTime;

public class Captain extends User {

    private static int idCounter = 2001;
    private static final Money CASH_DUES_LIMIT = Money.of(500);

    private final Vehicle vehicle;
    private CaptainStatus status;
    private final double maxPreferredTripKm;
    private Money duesOwed;
    private int offersReceived;
    private int offersAccepted;
    private LocalDateTime lastDropTime;
    private String currentRideId;

    public Captain(String name, String phone, Location location, Vehicle vehicle) {
        this(name, phone, location, vehicle, 60.0);
    }

    public Captain(String name, String phone, Location location, Vehicle vehicle, double maxPreferredTripKm) {
        this(name, phone, location, vehicle, maxPreferredTripKm, 0, 0, Money.ZERO);
    }

    public Captain(String name, String phone, Location location, Vehicle vehicle,
                   double maxPreferredTripKm, int pastRatingCount, int pastRatingTotal, Money openingDues) {
        super("CAP-" + (idCounter++), name, phone, location, pastRatingCount, pastRatingTotal);
        if (vehicle == null) {
            throw new IllegalArgumentException("Captain must have a vehicle");
        }
        if (maxPreferredTripKm <= 0) {
            throw new IllegalArgumentException("Max preferred trip km must be positive");
        }
        if (openingDues == null) {
            throw new IllegalArgumentException("Opening dues cannot be null");
        }
        this.vehicle = vehicle;
        this.status = CaptainStatus.KYC_PENDING;
        this.maxPreferredTripKm = maxPreferredTripKm;
        this.duesOwed = openingDues;
    }

    @Override
    public String getRole() {
        return "CAPTAIN";
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public CaptainStatus getStatus() {
        return status;
    }

    public double getMaxPreferredTripKm() {
        return maxPreferredTripKm;
    }

    public Money getDuesOwed() {
        return duesOwed;
    }

    public LocalDateTime getLastDropTime() {
        return lastDropTime;
    }

    public String getCurrentRideId() {
        return currentRideId;
    }

    public void verifyKyc() {
        if (status != CaptainStatus.KYC_PENDING) {
            throw new IllegalStateException("KYC can only be verified from KYC_PENDING, current: " + status);
        }
        this.status = CaptainStatus.OFFLINE;
    }

    public void goOnline(Location location, LocalDateTime time) throws CaptainNotEligibleException {
        if (status != CaptainStatus.OFFLINE) {
            throw new CaptainNotEligibleException(getName() + " cannot go online from status " + status);
        }
        moveTo(location);
        this.status = CaptainStatus.AVAILABLE;
    }

    public void goOffline() throws CaptainBusyException {
        if (status == CaptainStatus.ON_RIDE) {
            throw new CaptainBusyException(getName() + " is currently on a ride (" + currentRideId + ")");
        }
        this.status = CaptainStatus.OFFLINE;
    }

    public void recordOfferReceived() {
        offersReceived++;
    }

    public void acceptRide(String rideId, LocalDateTime time) throws CaptainBusyException {
        if (status != CaptainStatus.AVAILABLE) {
            throw new CaptainBusyException(getName() + " is not available (status=" + status + ")");
        }
        this.status = CaptainStatus.ON_RIDE;
        this.currentRideId = rideId;
        this.offersAccepted++;
    }

    public void reachPickup(Location pickup) {
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain must be ON_RIDE to reach pickup");
        }
        moveTo(pickup);
    }

    public void finishRide(Location drop, LocalDateTime time) {
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain must be ON_RIDE to finish ride");
        }
        moveTo(drop);
        this.lastDropTime = time;
        this.currentRideId = null;
        this.status = CaptainStatus.AVAILABLE;
    }

    public void releaseFromCancelledRide() {
        if (status == CaptainStatus.ON_RIDE) {
            this.currentRideId = null;
            this.status = CaptainStatus.AVAILABLE;
        }
    }

    public boolean isBlockedForCash() {
        return duesOwed.isGreaterThan(CASH_DUES_LIMIT);
    }

    public void addDues(Money amount) {
        if (amount != null && !amount.isZero()) {
            this.duesOwed = this.duesOwed.plus(amount);
        }
    }

    public void settleDues() {
        this.duesOwed = Money.ZERO;
    }

    public boolean isFlagged() {
        return getRatingCount() >= 5 && getAverageRating() < 4.0;
    }

    public double getAcceptanceRate() {
        if (offersReceived == 0) {
            return 0.0;
        }
        return (offersAccepted * 100.0) / offersReceived;
    }
}
