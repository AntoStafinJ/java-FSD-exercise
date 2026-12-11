package com.ridehailing.service;

import com.ridehailing.exception.ActiveRideExistsException;
import com.ridehailing.exception.InvalidBookingException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.exception.OutOfServiceAreaException;
import com.ridehailing.exception.PaymentPendingException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideRequest;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.user.User;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.time.SimulatedClock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

public class RideService {

    private static final double MIN_TRIP_KM = 0.5;
    private static final double MAX_TRIP_KM = 60.0;
    private static final double MAX_CUSTOMER_TO_PICKUP_KM = 1.0;

    private final CaptainService captainService;
    private final FareService fareService;
    private final MatchingService matchingService;
    private final PaymentService paymentService;
    private final EarningsService earningsService;
    private final List<Notifier> notifiers;
    private final SimulatedClock clock;
    private final Random random;

    private final List<Ride> allRides = new ArrayList<>();
    private final Map<String, Set<String>> excludedCaptainsByRide = new HashMap<>();
    private boolean upiBankOutage;

    public RideService(CaptainService captainService, FareService fareService,
                       MatchingService matchingService, PaymentService paymentService,
                       EarningsService earningsService, List<Notifier> notifiers,
                       SimulatedClock clock, Random random) {
        this.captainService = Objects.requireNonNull(captainService);
        this.fareService = Objects.requireNonNull(fareService);
        this.matchingService = Objects.requireNonNull(matchingService);
        this.paymentService = Objects.requireNonNull(paymentService);
        this.earningsService = Objects.requireNonNull(earningsService);
        this.notifiers = List.copyOf(Objects.requireNonNull(notifiers));
        this.clock = Objects.requireNonNull(clock);
        this.random = Objects.requireNonNull(random);
    }

    public void setUpiBankOutage(boolean upiBankOutage) {
        this.upiBankOutage = upiBankOutage;
    }

    public List<FareEstimate> getFareEstimates(Location pickup, Location drop) {
        int openNear = countOpenRequestsNear(pickup);
        return fareService.estimateAll(pickup, drop, clock.now(), openNear, captainService.allCaptains());
    }

    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers) throws RideHailingException {
        return bookRide(customer, pickup, drop, vehicleType, passengers, PaymentMethod.CASH, null);
    }

    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers, PaymentMethod paymentMethod)
            throws RideHailingException {
        return bookRide(customer, pickup, drop, vehicleType, passengers, paymentMethod, null);
    }

    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers, PaymentMethod paymentMethod,
                         String couponCode) throws RideHailingException {
        if (!ServiceArea.isInside(pickup) || !ServiceArea.isInside(drop)) {
            throw new OutOfServiceAreaException("Pickup and drop must both be inside Chennai Metro");
        }
        double distanceKm = pickup.distanceTo(drop);
        if (distanceKm < MIN_TRIP_KM || distanceKm > MAX_TRIP_KM) {
            throw new InvalidBookingException(String.format(
                    "Trip distance %.2f km must be between %.1f km and %.1f km", distanceKm, MIN_TRIP_KM, MAX_TRIP_KM));
        }
        for (Ride existing : customer.getRideHistory()) {
            if (existing.getStatus() == RideStatus.PAYMENT_PENDING) {
                throw new PaymentPendingException("Customer has an unpaid ride: " + existing.getId());
            }
            if (existing.getStatus().isActive()) {
                throw new ActiveRideExistsException("Customer already has an active ride: " + existing.getId());
            }
        }
        if (!vehicleType.canCarry(passengers)) {
            throw new InvalidBookingException(vehicleType.getDisplayName() + " cannot carry " + passengers + " passengers");
        }
        if (!customer.getLocation().isWithinKm(pickup, MAX_CUSTOMER_TO_PICKUP_KM)) {
            throw new InvalidBookingException("Pickup is more than 1 km from customer's current location");
        }
        if (couponCode != null && !couponCode.isBlank()) {
            if (!FareService.COUPON_FIRSTRIDE.equalsIgnoreCase(couponCode.trim())) {
                throw new InvalidBookingException("Unknown coupon code: " + couponCode);
            }
            if (customer.hasUsedCoupon(couponCode)) {
                throw new InvalidBookingException("Coupon already used by " + customer.getName() + ": " + couponCode);
            }
        }

        LocalDateTime now = clock.now();
        int openNear = countOpenRequestsNear(pickup);
        FareEstimate estimate = fareService.estimateFor(vehicleType, pickup, drop, now, openNear, captainService.allCaptains());
        RideRequest req = new RideRequest(customer, pickup, drop, vehicleType, passengers, paymentMethod, couponCode, now);
        Ride ride = new Ride(req, estimate.getSurgeMultiplier(), estimate, random);

        allRides.add(ride);
        customer.addRideToHistory(ride);
        excludedCaptainsByRide.put(ride.getId(), new HashSet<>());
        sendNotification(customer, RideEvent.RIDE_BOOKED, "Ride " + ride.getId() + " booked.");
        return ride;
    }

    public Captain dispatch(Ride ride, List<String> offerLog)
            throws NoCaptainAvailableException, InvalidRideStatusException {
        Set<String> excluded = excludedCaptainsByRide.computeIfAbsent(ride.getId(), id -> new HashSet<>());
        try {
            Captain assigned = matchingService.dispatch(ride, captainService.allCaptains(), clock.now(), excluded, offerLog);
            sendNotification(ride.getRequest().getCustomer(), RideEvent.CAPTAIN_ASSIGNED,
                    "Captain " + assigned.getName() + " assigned to " + ride.getId());
            sendNotification(assigned, RideEvent.CAPTAIN_ASSIGNED,
                    "Assigned ride " + ride.getId() + " for " + ride.getRequest().getCustomer().getName());
            return assigned;
        } catch (NoCaptainAvailableException ex) {
            sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                    "No captain available for " + ride.getId());
            throw ex;
        }
    }

    public void captainArrives(Ride ride) throws InvalidRideStatusException {
        ride.getCaptain().reachPickup(ride.getRequest().getPickup());
        ride.markArrived(clock.now());
        sendNotification(ride.getRequest().getCustomer(), RideEvent.CAPTAIN_ARRIVED,
                ride.getCaptain().getName() + " has arrived at pickup.");
    }

    public void startRide(Ride ride, String enteredOtp) throws InvalidRideStatusException, InvalidOtpException {
        double km = ride.getRequest().getPickup().distanceTo(ride.getActualDrop());
        boolean peak = ServiceArea.isPeakHour(clock.now());
        boolean congested = ServiceArea.isCongestedZone(ride.getRequest().getPickup())
                || ServiceArea.isCongestedZone(ride.getActualDrop());
        long expectedMins = ride.getCaptain().getVehicle().travelMinutes(km, peak, congested);
        try {
            ride.start(enteredOtp, clock.now(), expectedMins);
            sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_STARTED,
                    "Ride " + ride.getId() + " started.");
        } catch (InvalidOtpException ex) {
            if (ride.getStatus() == RideStatus.CANCELLED) {
                sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                        "Ride " + ride.getId() + " cancelled due to 3 wrong OTPs.");
            }
            throw ex;
        }
    }

    public void changeDestination(Ride ride, Location newDrop)
            throws InvalidRideStatusException, OutOfServiceAreaException {
        if (!ServiceArea.isInside(newDrop)) {
            throw new OutOfServiceAreaException("New destination must be inside Chennai Metro");
        }
        Location midPoint = ride.getRequest().getPickup().pointTowards(ride.getActualDrop(), 0.4, "Mid-trip point");
        ride.getCaptain().reachPickup(midPoint);
        double remainingKm = midPoint.distanceTo(newDrop);
        long addMins = ride.getCaptain().getVehicle().travelMinutes(
                remainingKm, ServiceArea.isPeakHour(clock.now()), ServiceArea.isCongestedZone(newDrop));
        ride.changeDestination(newDrop, clock.now(), addMins);
    }

    public void endEarly(Ride ride, double fractionTravelled) throws InvalidRideStatusException {
        Location stopPoint = ride.getRequest().getPickup()
                .pointTowards(ride.getActualDrop(), fractionTravelled, "Early stop");
        ride.getCaptain().reachPickup(stopPoint);
        ride.endEarly(clock.now());
    }

    public PaymentStatus completeTripAndPay(Ride ride) throws RideHailingException {
        ride.reachDestination(clock.now());
        long tripMinutes = Math.max(1L, Duration.between(ride.getStartedAt(), clock.now()).toMinutes());
        long waitingMinutes = ride.getArrivedAt() != null
                ? Math.max(0L, Duration.between(ride.getArrivedAt(), ride.getStartedAt()).toMinutes())
                : 0L;

        FareReceipt receipt = fareService.buildReceipt(
                ride.getCaptain().getVehicle(),
                ride.actualDistanceKm(),
                tripMinutes,
                waitingMinutes,
                ride.getSurgeMultiplier(),
                ride.getStartedAt(),
                ride.getRequest().getCouponCode(),
                ride.getRequest().getCustomer());
        ride.attachReceipt(receipt);

        return attemptPayment(ride, ride.getRequest().getPaymentMethod());
    }

    public PaymentStatus retryPayment(Ride ride, PaymentMethod method) throws RideHailingException {
        if (ride.getStatus() != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Ride is not in PAYMENT_PENDING: " + ride.getStatus());
        }
        return attemptPayment(ride, method);
    }

    private PaymentStatus attemptPayment(Ride ride, PaymentMethod method) throws RideHailingException {
        Customer customer = ride.getRequest().getCustomer();
        Payable payable = paymentService.createPayable(method, customer, ride.getCaptain(), upiBankOutage, random);
        try {
            PaymentStatus status = paymentService.collect(payable, ride.getReceipt().getTotal());
            if (status == PaymentStatus.SUCCESS) {
                ride.complete(method, clock.now());
                earningsService.recordPayment(ride, ride.getReceipt(), method);
                sendNotification(customer, RideEvent.PAYMENT_SUCCESS, payable.resultMessage());
                sendNotification(customer, RideEvent.RIDE_COMPLETED, "Ride " + ride.getId() + " completed.");
                sendNotification(ride.getCaptain(), RideEvent.RIDE_COMPLETED, "Ride " + ride.getId() + " completed.");
            } else {
                ride.markPaymentPending(clock.now(), payable.resultMessage());
                sendNotification(customer, RideEvent.PAYMENT_FAILED, payable.resultMessage());
            }
            return status;
        } catch (RideHailingException ex) {
            ride.markPaymentPending(clock.now(), ex.getMessage());
            sendNotification(customer, RideEvent.PAYMENT_FAILED, ex.getMessage());
            throw ex;
        }
    }

    public void cancelByCustomer(Ride ride) throws InvalidRideStatusException {
        Money fee = Money.ZERO;
        if (ride.getStatus() == RideStatus.CAPTAIN_ARRIVED) {
            fee = ride.getRequest().getVehicleType().getLateCancelFee();
        } else if (ride.getStatus() == RideStatus.CAPTAIN_ASSIGNED && ride.getAssignedAt() != null) {
            long minsSinceAssign = Duration.between(ride.getAssignedAt(), clock.now()).toMinutes();
            if (minsSinceAssign > 2) {
                fee = ride.getRequest().getVehicleType().getLateCancelFee();
            }
        }
        Captain captain = ride.getCaptain();
        ride.cancel(CancellationReason.CUSTOMER_CHANGED_PLANS, CancellationReason.Party.CUSTOMER, fee, clock.now());
        if (!fee.isZero() && captain != null) {
            ride.getRequest().getCustomer().addOutstandingFee(
                    new OutstandingFee(ride.getId(), fee, captain, CancellationReason.CUSTOMER_CHANGED_PLANS));
        }
        sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                "Ride " + ride.getId() + " cancelled. Fee: " + fee);
    }

    public void cancelForCustomerNoShow(Ride ride) throws InvalidRideStatusException {
        if (ride.getStatus() != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("Captain must have arrived to mark customer no-show");
        }
        long waitedMins = Duration.between(ride.getArrivedAt(), clock.now()).toMinutes();
        if (waitedMins < 5) {
            throw new InvalidRideStatusException("Captain must wait at least 5 minutes before no-show (waited " + waitedMins + ")");
        }
        Captain captain = ride.getCaptain();
        Money fee = ride.getRequest().getVehicleType().getNoShowFee();
        ride.cancel(CancellationReason.CUSTOMER_NO_SHOW, CancellationReason.Party.CAPTAIN, fee, clock.now());
        ride.getRequest().getCustomer().addOutstandingFee(
                new OutstandingFee(ride.getId(), fee, captain, CancellationReason.CUSTOMER_NO_SHOW));
        sendNotification(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                "Ride " + ride.getId() + " cancelled (no-show). Fee: " + fee);
    }

    public void cancelByCaptain(Ride ride) throws InvalidRideStatusException {
        Captain captain = ride.getCaptain();
        if (captain != null) {
            excludedCaptainsByRide.computeIfAbsent(ride.getId(), id -> new HashSet<>()).add(captain.getId());
        }
        ride.revertToRequestedForCaptainCancel(clock.now(), "Captain cancelled; returning to matching");
    }

    private int countOpenRequestsNear(Location pickup) {
        int count = 0;
        for (Ride r : allRides) {
            if (r.getStatus() == RideStatus.REQUESTED
                    && r.getRequest().getPickup().isWithinKm(pickup, 3.0)) {
                count++;
            }
        }
        return count;
    }

    private void sendNotification(User recipient, RideEvent event, String message) {
        for (Notifier notifier : notifiers) {
            if (notifier.handles(event)) {
                notifier.notify(recipient, event, message);
            }
        }
    }
}
