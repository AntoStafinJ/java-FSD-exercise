package com.ridehailing.check;

import com.ridehailing.exception.ActiveRideExistsException;
import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.exception.InvalidBookingException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.NotificationLog;
import com.ridehailing.notification.PushNotifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.notification.SmsNotifier;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;
import com.ridehailing.service.EarningsService;
import com.ridehailing.service.FareService;
import com.ridehailing.service.MatchingService;
import com.ridehailing.service.PaymentService;
import com.ridehailing.service.RatingService;
import com.ridehailing.service.RideService;
import com.ridehailing.time.SimulatedClock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Self-check test runner with 25+ automated assertions.
 */
public class SelfCheck {

    private int passed = 0;
    private int failed = 0;

    private void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("[PASS] " + name);
        } else {
            failed++;
            System.out.println("[FAIL] " + name);
        }
    }

    public static void main(String[] args) throws Exception {
        new SelfCheck().runAll();
    }

    public void runAll() throws Exception {
        // 1. Money rounding
        check("1. Money.of(\"10.005\") == ₹10.01", Money.of("10.005").equals(Money.of("10.01")));

        // 2. Negative money throws
        boolean negThrew = false;
        try {
            Money.of(10).minus(Money.of(20));
        } catch (IllegalArgumentException e) {
            negThrew = true;
        }
        check("2. Money.of(10).minus(Money.of(20)) throws IllegalArgumentException", negThrew);

        // 3. Non-TN plate throws
        boolean plateThrew = false;
        try {
            new Bike("KA-01-AB-1234", "Splendor");
        } catch (IllegalArgumentException e) {
            plateThrew = true;
        }
        check("3. Non-TN plate KA-01-AB-1234 throws IllegalArgumentException", plateThrew);

        // 4. Bike minimum fare
        Bike bike = new Bike("TN-09-AB-1234", "Splendor");
        check("4. Bike 1 km, 3 min -> minimum fare ₹25.00",
                bike.calculateBaseFare(1.0, 3).equals(Money.of(25)));

        // 5. Worked Example 1
        FareService fareService = new FareService();
        FareReceipt ex1 = fareService.buildReceipt(
                new CabEconomy("TN-09-AB-2222", "Dzire"),
                10.0, 25, 0, 1.0,
                LocalDateTime.of(2026, 12, 11, 14, 0),
                null, Money.ZERO, List.of());
        check("5. Worked Example 1 total == ₹238.88", ex1.getTotal().equals(Money.of("238.88")));

        // 6. Worked Example 2
        FareReceipt ex2 = fareService.buildReceipt(
                new Auto("TN-09-AB-3333", "Bajaj"),
                8.0, 20, 6, 1.2,
                LocalDateTime.of(2026, 12, 11, 23, 30),
                "FIRSTRIDE", Money.of(25), List.of());
        check("6. Worked Example 2 total == ₹178.00", ex2.getTotal().equals(Money.of("178.00")));

        // 7 & 8. Surge calculations
        Captain c1 = new Captain("C1", "+91 98401 00001", ChennaiPlaces.CHENNAI_CENTRAL,
                new Bike("TN-09-AA-0001", "Shine"));
        c1.verifyKyc();
        c1.goOnline(ChennaiPlaces.CHENNAI_CENTRAL, LocalDateTime.of(2026, 12, 11, 8, 30));
        Captain c2 = new Captain("C2", "+91 98401 00002", ChennaiPlaces.CHENNAI_CENTRAL,
                new Bike("TN-09-AA-0002", "Shine"));
        c2.verifyKyc();
        c2.goOnline(ChennaiPlaces.CHENNAI_CENTRAL, LocalDateTime.of(2026, 12, 11, 8, 30));

        // peak (+0.1) + hotspot (+0.3) + demand=5, supply=2 -> +0.25*(3/2)=0.375 -> 1.775 -> 1.8
        double surge18 = fareService.calculateSurge(
                ChennaiPlaces.CHENNAI_CENTRAL, VehicleType.BIKE,
                LocalDateTime.of(2026, 12, 11, 9, 0), 4, List.of(c1, c2));
        check("7. Surge peak+hotspot+4 open+2 free == 1.8", Double.compare(surge18, 1.8) == 0);

        double surge15 = fareService.calculateSurge(
                ChennaiPlaces.EGMORE, VehicleType.AUTO,
                LocalDateTime.of(2026, 12, 11, 15, 0), 0, List.of(c1, c2));
        check("8. Surge 0 free captains at 3 PM == 1.5", Double.compare(surge15, 1.5) == 0);

        // Setup services for lifecycle checks
        SimulatedClock clock = new SimulatedClock(LocalDateTime.of(2026, 12, 11, 10, 0));
        CustomerService custSvc = new CustomerService();
        CaptainService capSvc = new CaptainService();
        MatchingService matchSvc = new MatchingService();
        PaymentService paySvc = new PaymentService();
        EarningsService earnSvc = new EarningsService();
        NotificationLog log = new NotificationLog();
        RideService rideSvc = new RideService(
                capSvc, fareService, matchSvc, paySvc, earnSvc,
                List.of(new PushNotifier(log), new SmsNotifier(log)), clock, new Random(7L));

        Customer cust = custSvc.register(new Customer("Test Cust", "+91 98401 99991", ChennaiPlaces.EGMORE, "t@ok"));
        cust.topUpWallet(Money.of(50));
        Captain capBike = capSvc.register(new Captain("Test Cap", "+91 98402 99991", ChennaiPlaces.EGMORE,
                new Bike("TN-09-BB-0001", "Shine")));
        capBike.verifyKyc();
        capBike.goOnline(ChennaiPlaces.EGMORE, clock.now());

        // 9. Booking with active ride
        Ride activeRide = rideSvc.bookRide(cust, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                VehicleType.BIKE, 1, PaymentMethod.WALLET);
        boolean activeThrew = false;
        try {
            rideSvc.bookRide(cust, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, VehicleType.BIKE, 1);
        } catch (ActiveRideExistsException e) {
            activeThrew = true;
        }
        check("9. Booking with active ride throws ActiveRideExistsException", activeThrew);

        // 10. 4 passengers on Auto
        Customer cust2 = custSvc.register(new Customer("Test Cust 2", "+91 98401 99992", ChennaiPlaces.EGMORE, "t2@ok"));
        boolean seatThrew = false;
        try {
            rideSvc.bookRide(cust2, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, VehicleType.AUTO, 4);
        } catch (InvalidBookingException e) {
            seatThrew = true;
        }
        check("10. 4 passengers on Auto throws InvalidBookingException", seatThrew);

        // 11. Calling start() while CAPTAIN_ASSIGNED
        rideSvc.dispatch(activeRide, new ArrayList<>());
        boolean startEarlyThrew = false;
        try {
            activeRide.start("1234", clock.now(), 10);
        } catch (InvalidRideStatusException e) {
            startEarlyThrew = true;
        }
        check("11. start() while CAPTAIN_ASSIGNED throws InvalidRideStatusException", startEarlyThrew);

        // 12 & 14. Cancelling IN_PROGRESS + Changing destination twice
        clock.advanceMinutes(15);
        rideSvc.captainArrives(activeRide);
        rideSvc.startRide(activeRide, activeRide.revealOtpTo(cust));
        boolean cancelInProgThrew = false;
        try {
            activeRide.cancel(CancellationReason.CUSTOMER_CHANGED_PLANS, CancellationReason.Party.CUSTOMER, Money.ZERO, clock.now());
        } catch (InvalidRideStatusException e) {
            cancelInProgThrew = true;
        }
        check("12. Cancelling IN_PROGRESS ride throws InvalidRideStatusException", cancelInProgThrew);

        rideSvc.changeDestination(activeRide, ChennaiPlaces.GUINDY);
        boolean secondChangeThrew = false;
        try {
            rideSvc.changeDestination(activeRide, ChennaiPlaces.ADYAR);
        } catch (InvalidRideStatusException e) {
            secondChangeThrew = true;
        }
        check("14. Changing destination twice throws InvalidRideStatusException", secondChangeThrew);

        // 16. Wallet ₹50, fare > ₹50 -> InsufficientWalletBalanceException, balance still ₹50
        clock.advanceMinutes(40);
        boolean walletThrew = false;
        try {
            rideSvc.completeTripAndPay(activeRide);
        } catch (InsufficientWalletBalanceException e) {
            walletThrew = true;
        }
        // Also verify explicitly with ₹238.88
        boolean explicitWalletThrew = false;
        try {
            paySvc.collect(new com.ridehailing.model.payment.WalletPayment(cust), Money.of("238.88"));
        } catch (InsufficientWalletBalanceException e) {
            explicitWalletThrew = true;
        }
        check("16. Wallet ₹50 vs ₹238.88 throws InsufficientWalletBalanceException and keeps ₹50",
                walletThrew && explicitWalletThrew && cust.getWalletBalance().equals(Money.of(50)));

        // Complete activeRide with Cash so we can test #17 and #25
        rideSvc.retryPayment(activeRide, PaymentMethod.CASH);

        // 17. Paying COMPLETED ride again
        boolean payTwiceThrew = false;
        try {
            activeRide.complete(PaymentMethod.CASH, clock.now());
        } catch (InvalidRideStatusException e) {
            payTwiceThrew = true;
        }
        check("17. Paying COMPLETED ride again throws InvalidRideStatusException", payTwiceThrew);

        // 13. Third wrong OTP -> CANCELLED with OTP_FAILED, fee ₹0
        capBike.goOffline();
        capBike.goOnline(ChennaiPlaces.EGMORE, clock.now());
        cust2.updateLocation(ChennaiPlaces.EGMORE);
        Ride otpRide = rideSvc.bookRide(cust2, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, VehicleType.BIKE, 1);
        rideSvc.dispatch(otpRide, new ArrayList<>());
        clock.advanceMinutes(15);
        rideSvc.captainArrives(otpRide);
        for (int i = 0; i < 3; i++) {
            try {
                rideSvc.startRide(otpRide, "0000");
            } catch (InvalidOtpException ignored) {
            }
        }
        check("13. Third wrong OTP cancels ride with OTP_FAILED and ₹0 fee",
                otpRide.getStatus() == RideStatus.CANCELLED
                        && otpRide.getCancellationReason() == CancellationReason.OTP_FAILED
                        && otpRide.getCancellationFee().isZero());

        // 15. Customer cancels within 2 min -> fee ₹0
        Ride quickCancel = rideSvc.bookRide(cust2, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, VehicleType.BIKE, 1);
        rideSvc.dispatch(quickCancel, new ArrayList<>());
        clock.advanceMinutes(1);
        rideSvc.cancelByCustomer(quickCancel);
        check("15. Customer cancels within 2 min -> fee ₹0", quickCancel.getCancellationFee().isZero());

        // 18. Captain with ₹540 dues not eligible on cash ride
        Captain duesCap = new Captain("Dues Cap", "+91 98402 99992", ChennaiPlaces.EGMORE,
                new Auto("TN-09-BB-0002", "Bajaj"), 60.0, 0, 0, Money.of(540));
        duesCap.verifyKyc();
        duesCap.goOnline(ChennaiPlaces.EGMORE, clock.now());
        String duesReason = matchSvc.ineligibilityReason(duesCap, ChennaiPlaces.EGMORE, VehicleType.AUTO,
                PaymentMethod.CASH, clock.now(), java.util.Set.of());
        check("18. Captain with ₹540 dues not eligible for cash ride", duesReason != null);

        // 19. Captain on a ride calls goOffline() -> CaptainBusyException
        Ride busyRide = rideSvc.bookRide(cust2, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, VehicleType.BIKE, 1);
        rideSvc.dispatch(busyRide, new ArrayList<>());
        boolean busyThrew = false;
        try {
            capBike.goOffline();
        } catch (CaptainBusyException e) {
            busyThrew = true;
        }
        check("19. Captain on a ride calling goOffline() throws CaptainBusyException", busyThrew);

        // 20. Rating a cancelled ride -> InvalidRideStatusException
        RatingService ratingSvc = new RatingService();
        boolean rateCancelThrew = false;
        try {
            ratingSvc.rateCaptain(quickCancel, cust2, 5);
        } catch (InvalidRideStatusException e) {
            rateCancelThrew = true;
        }
        check("20. Rating a cancelled ride throws InvalidRideStatusException", rateCancelThrew);

        // 21. SmsNotifier.handles(RIDE_STARTED) == false
        SmsNotifier sms = new SmsNotifier(log);
        check("21. SmsNotifier.handles(RIDE_STARTED) is false", !sms.handles(RideEvent.RIDE_STARTED));

        // 22. Another customer asks for OTP -> IllegalArgumentException
        boolean otpStealThrew = false;
        try {
            busyRide.revealOtpTo(cust);
        } catch (IllegalArgumentException e) {
            otpStealThrew = true;
        }
        check("22. Another customer asking for OTP throws IllegalArgumentException", otpStealThrew);

        // 23. getRideHistory().add(...) -> UnsupportedOperationException
        boolean unmodThrew = false;
        try {
            cust.getRideHistory().add(busyRide);
        } catch (UnsupportedOperationException e) {
            unmodThrew = true;
        }
        check("23. getRideHistory().add(...) throws UnsupportedOperationException", unmodThrew);

        // 24. Two Money.of(20) objects equal
        check("24. Two Money.of(20) objects are equal", Money.of(20).equals(Money.of("20.00")));

        // 25. EarningsService.isBalanced() is true
        check("25. EarningsService.isBalanced() is true", earnSvc.isBalanced());

        System.out.println("\nSelfCheck Summary: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
