package com.ridehailing.model.ride;

import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Ride entity with encapsulated state machine (no setStatus).
 */
public class Ride {

    private static int idCounter = 5001;
    private static final int MAX_OTP_ATTEMPTS = 3;

    private final String id;
    private final RideRequest request;
    private final String otp;
    private final double surgeMultiplier;
    private final FareEstimate fareEstimate;

    private RideStatus status;
    private Captain captain;
    private Location actualDrop;
    private boolean destinationChanged;
    private final List<Double> legDistancesKm = new ArrayList<>();
    private Location currentLegStart;

    private LocalDateTime assignedAt;
    private LocalDateTime expectedArrivalTime;
    private LocalDateTime arrivedAt;
    private LocalDateTime startedAt;
    private LocalDateTime expectedDropTime;
    private LocalDateTime completedAt;

    private int wrongOtpAttempts;
    private CancellationReason cancellationReason;
    private CancellationReason.Party cancelledBy;
    private Money cancellationFee = Money.ZERO;
    private FareReceipt receipt;
    private PaymentMethod paidWith;
    private boolean ratedByCustomer;
    private boolean ratedByCaptain;

    private final List<TimelineEntry> timeline = new ArrayList<>();

    public Ride(RideRequest request, double surgeMultiplier, FareEstimate fareEstimate, Random random) {
        this.id = "RIDE-" + (idCounter++);
        this.request = Objects.requireNonNull(request, "request cannot be null");
        this.surgeMultiplier = surgeMultiplier;
        this.fareEstimate = Objects.requireNonNull(fareEstimate, "fareEstimate cannot be null");
        Objects.requireNonNull(random, "random cannot be null");
        int otpNum = 1000 + random.nextInt(9000);
        this.otp = String.valueOf(otpNum);
        this.status = RideStatus.REQUESTED;
        this.actualDrop = request.getDrop();
        this.currentLegStart = request.getPickup();
        timeline.add(new TimelineEntry(request.getRequestedTime(), RideStatus.REQUESTED,
                "Booked " + request.getVehicleType().getDisplayName() + " from "
                        + request.getPickup().getName() + " to " + request.getDrop().getName()));
    }

    public String getId() {
        return id;
    }

    public RideRequest getRequest() {
        return request;
    }

    public double getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public FareEstimate getFareEstimate() {
        return fareEstimate;
    }

    public RideStatus getStatus() {
        return status;
    }

    public Captain getCaptain() {
        return captain;
    }

    public Location getActualDrop() {
        return actualDrop;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public LocalDateTime getArrivedAt() {
        return arrivedAt;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public LocalDateTime getExpectedDropTime() {
        return expectedDropTime;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public CancellationReason getCancellationReason() {
        return cancellationReason;
    }

    public Money getCancellationFee() {
        return cancellationFee;
    }

    public FareReceipt getReceipt() {
        return receipt;
    }

    public PaymentMethod getPaidWith() {
        return paidWith;
    }

    public boolean isRatedByCustomer() {
        return ratedByCustomer;
    }

    public boolean isRatedByCaptain() {
        return ratedByCaptain;
    }

    public void markRatedByCustomer() {
        this.ratedByCustomer = true;
    }

    public void markRatedByCaptain() {
        this.ratedByCaptain = true;
    }

    public void attachReceipt(FareReceipt receipt) {
        this.receipt = Objects.requireNonNull(receipt, "receipt cannot be null");
    }

    public List<TimelineEntry> getTimeline() {
        return Collections.unmodifiableList(timeline);
    }

    public String timelineAsText() {
        StringBuilder sb = new StringBuilder();
        for (TimelineEntry entry : timeline) {
            sb.append("  ").append(entry).append("\n");
        }
        return sb.toString();
    }

    public void assignCaptain(Captain captain, LocalDateTime at, LocalDateTime eta)
            throws InvalidRideStatusException {
        if (status != RideStatus.REQUESTED) {
            throw new InvalidRideStatusException("Cannot assign captain when ride is " + status);
        }
        Objects.requireNonNull(captain, "captain cannot be null");
        if (captain.getVehicle().getType() != request.getVehicleType()) {
            throw new IllegalArgumentException("Captain vehicle type mismatch");
        }
        this.captain = captain;
        this.assignedAt = at;
        this.expectedArrivalTime = eta;
        this.status = RideStatus.CAPTAIN_ASSIGNED;
        timeline.add(new TimelineEntry(at, status, "Assigned " + captain.getName() + " (" + captain.getVehicle() + ")"));
    }

    public void markArrived(LocalDateTime at) throws InvalidRideStatusException {
        if (status != RideStatus.CAPTAIN_ASSIGNED) {
            throw new InvalidRideStatusException("Cannot mark arrived when ride is " + status);
        }
        if (at.isBefore(expectedArrivalTime)) {
            throw new InvalidRideStatusException("Captain cannot arrive before ETA (" + expectedArrivalTime + ")");
        }
        if (!captain.getLocation().isWithinMeters(request.getPickup(), 100.0)) {
            throw new InvalidRideStatusException("Captain must be within 100 m of pickup to mark arrived");
        }
        this.arrivedAt = at;
        this.status = RideStatus.CAPTAIN_ARRIVED;
        timeline.add(new TimelineEntry(at, status, captain.getName() + " arrived at " + request.getPickup().getName()));
    }

    public String revealOtpTo(Customer caller) {
        if (caller == null || !caller.equals(request.getCustomer())) {
            throw new IllegalArgumentException("Only the ride's own customer may view the OTP");
        }
        return otp;
    }

    public void start(String enteredOtp, LocalDateTime at, long expectedTripMinutes)
            throws InvalidRideStatusException, InvalidOtpException {
        if (status != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("Cannot start ride when status is " + status);
        }
        if (!otp.equals(enteredOtp)) {
            wrongOtpAttempts++;
            int left = MAX_OTP_ATTEMPTS - wrongOtpAttempts;
            if (left <= 0) {
                this.status = RideStatus.CANCELLED;
                this.cancellationReason = CancellationReason.OTP_FAILED;
                this.cancelledBy = CancellationReason.Party.SYSTEM;
                this.cancellationFee = Money.ZERO;
                captain.releaseFromCancelledRide();
                timeline.add(new TimelineEntry(at, RideStatus.CANCELLED, "Auto-cancelled after 3 wrong OTP attempts"));
                throw new InvalidOtpException("Wrong OTP (3/3). Ride auto-cancelled with no fee.", 0);
            }
            timeline.add(new TimelineEntry(at, status, "Wrong OTP entered (" + left + " attempts left)"));
            throw new InvalidOtpException("Invalid OTP. Attempts left: " + left, left);
        }
        this.startedAt = at;
        this.expectedDropTime = at.plusMinutes(expectedTripMinutes);
        this.status = RideStatus.IN_PROGRESS;
        timeline.add(new TimelineEntry(at, status, "OTP verified, trip started"));
    }

    public void changeDestination(Location newDrop, LocalDateTime at, long additionalMinutes)
            throws InvalidRideStatusException {
        if (status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Can only change destination while IN_PROGRESS");
        }
        if (destinationChanged) {
            throw new InvalidRideStatusException("Destination can only be changed once per ride");
        }
        Objects.requireNonNull(newDrop, "newDrop cannot be null");
        Location currentPos = captain.getLocation();
        legDistancesKm.add(currentLegStart.distanceTo(currentPos));
        this.currentLegStart = currentPos;
        this.actualDrop = newDrop;
        this.destinationChanged = true;
        this.expectedDropTime = at.plusMinutes(additionalMinutes);
        timeline.add(new TimelineEntry(at, status, "Destination changed at " + currentPos.getName() + " -> " + newDrop.getName()));
    }

    public void endEarly(LocalDateTime at) throws InvalidRideStatusException {
        if (status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Can only end early while IN_PROGRESS");
        }
        Location currentPos = captain.getLocation();
        this.actualDrop = currentPos;
        this.expectedDropTime = at;
        timeline.add(new TimelineEntry(at, status, "Trip ended early at " + currentPos.getName()));
    }

    public void reachDestination(LocalDateTime at) throws InvalidRideStatusException {
        if (status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Cannot reach destination when status is " + status);
        }
        if (at.isBefore(expectedDropTime)) {
            throw new InvalidRideStatusException("Cannot reach destination before expected drop time (" + expectedDropTime + ")");
        }
        legDistancesKm.add(currentLegStart.distanceTo(actualDrop));
        captain.finishRide(actualDrop, at);
        request.getCustomer().updateLocation(actualDrop);
        timeline.add(new TimelineEntry(at, status, "Reached destination " + actualDrop.getName()));
    }

    public void markPaymentPending(LocalDateTime at, String note) throws InvalidRideStatusException {
        if (status != RideStatus.IN_PROGRESS && status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Cannot mark payment pending from " + status);
        }
        this.status = RideStatus.PAYMENT_PENDING;
        timeline.add(new TimelineEntry(at, status, note));
    }

    public void complete(PaymentMethod method, LocalDateTime at) throws InvalidRideStatusException {
        if (status != RideStatus.IN_PROGRESS && status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Cannot complete ride from status " + status);
        }
        if (receipt == null) {
            throw new InvalidRideStatusException("Cannot complete ride without a fare receipt");
        }
        this.paidWith = Objects.requireNonNull(method, "payment method cannot be null");
        this.completedAt = at;
        this.status = RideStatus.COMPLETED;
        timeline.add(new TimelineEntry(at, status, "Paid " + receipt.getTotal() + " via " + method));
    }

    public void cancel(CancellationReason reason, CancellationReason.Party party, Money fee, LocalDateTime at)
            throws InvalidRideStatusException {
        if (!status.canBeCancelled()) {
            throw new InvalidRideStatusException("Ride cannot be cancelled in status " + status);
        }
        if (!reason.isAllowedFor(party)) {
            throw new IllegalArgumentException(reason + " is not allowed for party " + party);
        }
        this.status = RideStatus.CANCELLED;
        this.cancellationReason = reason;
        this.cancelledBy = party;
        this.cancellationFee = fee == null ? Money.ZERO : fee;
        if (captain != null) {
            captain.releaseFromCancelledRide();
        }
        timeline.add(new TimelineEntry(at, status, "Cancelled (" + reason + ") by " + party + ", fee=" + this.cancellationFee));
    }

    public void revertToRequestedForCaptainCancel(LocalDateTime at, String note) throws InvalidRideStatusException {
        if (status != RideStatus.CAPTAIN_ASSIGNED && status != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("Cannot revert to REQUESTED from " + status);
        }
        if (captain != null) {
            captain.releaseFromCancelledRide();
            this.captain = null;
        }
        this.assignedAt = null;
        this.expectedArrivalTime = null;
        this.arrivedAt = null;
        this.status = RideStatus.REQUESTED;
        timeline.add(new TimelineEntry(at, status, note));
    }

    public double actualDistanceKm() {
        double sum = 0.0;
        for (double leg : legDistancesKm) {
            sum += leg;
        }
        return sum > 0.0 ? sum : request.getPickup().distanceTo(actualDrop);
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Ride other)) return false;
        return id.equals(other.id);
    }

    @Override
    public final int hashCode() {
        return Objects.hash(id);
    }
}
