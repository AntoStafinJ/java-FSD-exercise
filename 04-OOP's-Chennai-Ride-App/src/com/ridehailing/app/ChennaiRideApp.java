package com.ridehailing.app;

import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.NotificationLog;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.PushNotifier;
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
 * Simulates one full working day in Chennai across all 12 required scenarios.
 */
public class ChennaiRideApp {

    public static void main(String[] args) {
        SimulatedClock clock = new SimulatedClock(LocalDateTime.of(2026, 12, 11, 8, 30));
        Random random = new Random(42L);

        CustomerService customerService = new CustomerService();
        CaptainService captainService = new CaptainService();
        FareService fareService = new FareService();
        MatchingService matchingService = new MatchingService();
        PaymentService paymentService = new PaymentService();
        EarningsService earningsService = new EarningsService();
        RatingService ratingService = new RatingService();
        NotificationLog notificationLog = new NotificationLog();
        List<Notifier> notifiers = List.of(new PushNotifier(notificationLog), new SmsNotifier(notificationLog));

        RideService rideService = new RideService(
                captainService, fareService, matchingService, paymentService,
                earningsService, notifiers, clock, random);

        ChennaiWorld.SeedData world = ChennaiWorld.seed(customerService, captainService, clock.now());
        List<Ride> completedRides = new ArrayList<>();

        System.out.println("=== CHENNAI RIDE APP — SIMULATED DAY ===");

        // 1. Fare estimates at 9:10 AM (Egmore -> Tambaram)
        clock.advanceTo(LocalDateTime.of(2026, 12, 11, 9, 10));
        System.out.println("\n1) Fare estimates Egmore -> Tambaram at 09:10:");
        for (FareEstimate est : rideService.getFareEstimates(ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM)) {
            System.out.println("  " + est);
        }

        // 2 & 3. Happy path + Rejection (Egmore -> Tambaram, Cab Economy, Wallet)
        // Nearest CabEconomy captain (Suresh Pillai, max 10 km) rejects; Ravi Kumar accepts.
        System.out.println("\n2 & 3) Happy path + Rejection (Egmore -> Tambaram, Cab Economy, Wallet):");
        try {
            Ride r1 = rideService.bookRide(world.asha(), ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM,
                    VehicleType.CAB_ECONOMY, 2, PaymentMethod.WALLET);
            List<String> offerLog = new ArrayList<>();
            rideService.dispatch(r1, offerLog);
            offerLog.forEach(System.out::println);

            clock.advanceMinutes(10);
            rideService.captainArrives(r1);
            clock.advanceMinutes(2);
            String otp = r1.revealOtpTo(world.asha());
            rideService.startRide(r1, otp);
            clock.advanceMinutes(45);
            rideService.completeTripAndPay(r1);
            completedRides.add(r1);
            System.out.println("Timeline:\n" + r1.timelineAsText());
            System.out.println("Receipt:\n" + r1.getReceipt().format());
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        // 4. Late cancellation: customer cancels 4 minutes after assignment; fee appears on next ride
        System.out.println("\n4) Late cancellation (fee carried to next ride):");
        try {
            world.karthik().updateLocation(ChennaiPlaces.T_NAGAR);
            Ride r2 = rideService.bookRide(world.karthik(), ChennaiPlaces.T_NAGAR, ChennaiPlaces.CHENNAI_AIRPORT,
                    VehicleType.CAB_PREMIUM, 2, PaymentMethod.CASH);
            rideService.dispatch(r2, new ArrayList<>());
            clock.advanceMinutes(4);
            rideService.cancelByCustomer(r2);
            System.out.println("  Cancelled " + r2.getId() + ", outstanding fee on Karthik: " + world.karthik().getTotalOutstandingFees());
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        // 5. No-show: captain waits 5 minutes and cancels; fee carried forward
        System.out.println("\n5) Customer no-show (captain waits 5 min):");
        try {
            world.divya().updateLocation(ChennaiPlaces.GUINDY);
            Ride r3 = rideService.bookRide(world.divya(), ChennaiPlaces.GUINDY, ChennaiPlaces.ADYAR,
                    VehicleType.AUTO, 1, PaymentMethod.CASH);
            rideService.dispatch(r3, new ArrayList<>());
            clock.advanceMinutes(10);
            rideService.captainArrives(r3);
            clock.advanceMinutes(6);
            rideService.cancelForCustomerNoShow(r3);
            System.out.println("  No-show on " + r3.getId() + ", outstanding fee on Divya: " + world.divya().getTotalOutstandingFees());
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        // 6. Wrong OTP twice then right one; then 3 wrong OTPs (auto-cancelled)
        System.out.println("\n6) OTP checks (2 wrong + 1 right, then 3 wrong auto-cancel):");
        try {
            world.karthik().updateLocation(ChennaiPlaces.T_NAGAR);
            Ride r4 = rideService.bookRide(world.karthik(), ChennaiPlaces.T_NAGAR, ChennaiPlaces.GUINDY,
                    VehicleType.CAB_PREMIUM, 1, PaymentMethod.WALLET);
            rideService.dispatch(r4, new ArrayList<>());
            clock.advanceMinutes(10);
            rideService.captainArrives(r4);
            for (int i = 0; i < 2; i++) {
                try {
                    rideService.startRide(r4, "0000");
                } catch (RideHailingException ex) {
                    System.out.println("  Expected OTP error: " + ex.getMessage());
                }
            }
            rideService.startRide(r4, r4.revealOtpTo(world.karthik()));
            clock.advanceMinutes(25);
            rideService.completeTripAndPay(r4);
            completedRides.add(r4);
            System.out.println("  Ride " + r4.getId() + " completed (settled late fee=" + r4.getReceipt().getPreviousFees() + ").");
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        try {
            world.vikram().updateLocation(ChennaiPlaces.EGMORE);
            Ride r5 = rideService.bookRide(world.vikram(), ChennaiPlaces.EGMORE, ChennaiPlaces.CHENNAI_CENTRAL,
                    VehicleType.BIKE, 1, PaymentMethod.CASH);
            rideService.dispatch(r5, new ArrayList<>());
            clock.advanceMinutes(10);
            rideService.captainArrives(r5);
            for (int i = 0; i < 3; i++) {
                try {
                    rideService.startRide(r5, "9999");
                } catch (RideHailingException ex) {
                    System.out.println("  Wrong OTP attempt " + (i + 1) + ": " + ex.getMessage());
                }
            }
            System.out.println("  Ride " + r5.getId() + " status=" + r5.getStatus() + ", reason=" + r5.getCancellationReason());
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        // 7. Change destination mid-trip and end early on another ride
        System.out.println("\n7) Change destination mid-trip & End early on another ride:");
        try {
            world.asha().updateLocation(ChennaiPlaces.TAMBARAM);
            Ride r6 = rideService.bookRide(world.asha(), ChennaiPlaces.TAMBARAM, ChennaiPlaces.CHROMEPET,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET);
            rideService.dispatch(r6, new ArrayList<>());
            clock.advanceMinutes(25);
            rideService.captainArrives(r6);
            rideService.startRide(r6, r6.revealOtpTo(world.asha()));
            clock.advanceMinutes(5);
            rideService.changeDestination(r6, ChennaiPlaces.GUINDY);
            clock.advanceMinutes(30);
            rideService.completeTripAndPay(r6);
            completedRides.add(r6);
            System.out.println("  Changed destination ride " + r6.getId() + " total=" + r6.getReceipt().getTotal());
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        try {
            world.karthik().updateLocation(ChennaiPlaces.GUINDY);
            Ride r7 = rideService.bookRide(world.karthik(), ChennaiPlaces.GUINDY, ChennaiPlaces.SHOLINGANALLUR,
                    VehicleType.CAB_PREMIUM, 1, PaymentMethod.WALLET);
            rideService.dispatch(r7, new ArrayList<>());
            clock.advanceMinutes(15);
            rideService.captainArrives(r7);
            rideService.startRide(r7, r7.revealOtpTo(world.karthik()));
            clock.advanceMinutes(10);
            rideService.endEarly(r7, 0.5);
            rideService.completeTripAndPay(r7);
            completedRides.add(r7);
            System.out.println("  Ended early ride " + r7.getId() + " total=" + r7.getReceipt().getTotal());
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        // 8. UPI failure during bank outage -> PAYMENT_PENDING -> booking refused -> retry with Cash succeeds
        System.out.println("\n8) UPI outage -> PAYMENT_PENDING -> booking refused -> Cash retry:");
        try {
            world.vikram().updateLocation(ChennaiPlaces.EGMORE);
            rideService.setUpiBankOutage(true);
            Ride r8 = rideService.bookRide(world.vikram(), ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR,
                    VehicleType.BIKE, 1, PaymentMethod.UPI);
            rideService.dispatch(r8, new ArrayList<>());
            clock.advanceMinutes(15);
            rideService.captainArrives(r8);
            rideService.startRide(r8, r8.revealOtpTo(world.vikram()));
            clock.advanceMinutes(20);
            rideService.completeTripAndPay(r8);
            System.out.println("  After UPI outage, status=" + r8.getStatus());

            try {
                rideService.bookRide(world.vikram(), ChennaiPlaces.T_NAGAR, ChennaiPlaces.ADYAR,
                        VehicleType.BIKE, 1, PaymentMethod.CASH);
            } catch (RideHailingException ex) {
                System.out.println("  Booking refused while pending: " + ex.getMessage());
            }

            rideService.setUpiBankOutage(false);
            rideService.retryPayment(r8, PaymentMethod.CASH);
            completedRides.add(r8);
            System.out.println("  Retry with Cash succeeded: status=" + r8.getStatus());
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        // 9. Cash dues: Murugan (Auto, ₹460 opening dues) collects cash and crosses ₹500, then skipped
        System.out.println("\n9) Cash dues > ₹500 blocks next cash ride:");
        try {
            world.divya().updateLocation(ChennaiPlaces.GUINDY);
            Ride r9 = rideService.bookRide(world.divya(), ChennaiPlaces.GUINDY, ChennaiPlaces.PERUNGUDI,
                    VehicleType.AUTO, 1, PaymentMethod.CASH);
            rideService.dispatch(r9, new ArrayList<>());
            clock.advanceMinutes(10);
            rideService.captainArrives(r9);
            rideService.startRide(r9, r9.revealOtpTo(world.divya()));
            clock.advanceMinutes(25);
            rideService.completeTripAndPay(r9);
            completedRides.add(r9);
            System.out.println("  " + world.highDuesAutoCaptain().getName() + " dues now: " + world.highDuesAutoCaptain().getDuesOwed());

            // Next cash ride from Perungudi: Murugan is skipped due to dues > ₹500
            world.divya().updateLocation(ChennaiPlaces.PERUNGUDI);
            Ride r10 = rideService.bookRide(world.divya(), ChennaiPlaces.PERUNGUDI, ChennaiPlaces.ADYAR,
                    VehicleType.AUTO, 1, PaymentMethod.CASH);
            List<String> autoLog = new ArrayList<>();
            rideService.dispatch(r10, autoLog);
            autoLog.forEach(System.out::println);
            clock.advanceMinutes(15);
            rideService.captainArrives(r10);
            rideService.startRide(r10, r10.revealOtpTo(world.divya()));
            clock.advanceMinutes(20);
            rideService.completeTripAndPay(r10);
            completedRides.add(r10);
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        // 10. Night ride at 11:30 PM with FIRSTRIDE coupon
        System.out.println("\n10) Night ride at 11:30 PM with FIRSTRIDE coupon:");
        clock.advanceTo(LocalDateTime.of(2026, 12, 11, 23, 30));
        try {
            world.asha().updateLocation(ChennaiPlaces.GUINDY);
            Ride r11 = rideService.bookRide(world.asha(), ChennaiPlaces.GUINDY, ChennaiPlaces.CHENNAI_AIRPORT,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET, "FIRSTRIDE");
            rideService.dispatch(r11, new ArrayList<>());
            clock.advanceMinutes(15);
            rideService.captainArrives(r11);
            rideService.startRide(r11, r11.revealOtpTo(world.asha()));
            clock.advanceMinutes(20);
            rideService.completeTripAndPay(r11);
            completedRides.add(r11);
            System.out.println("Night Receipt:\n" + r11.getReceipt().format());
        } catch (RideHailingException e) {
            System.out.println("  Business failure: " + e.getMessage());
        }

        // 11. Ratings for every completed ride, leaderboard, flagged captains
        System.out.println("\n11) Ratings & Leaderboard:");
        for (Ride r : completedRides) {
            try {
                ratingService.rateCaptain(r, r.getRequest().getCustomer(), 5);
                ratingService.rateCustomer(r, r.getCaptain(), 5);
            } catch (RideHailingException e) {
                System.out.println("  Rating error: " + e.getMessage());
            }
        }
        System.out.println("  Captain Leaderboard:");
        for (Captain c : ratingService.leaderboard(captainService.allCaptains())) {
            System.out.printf("    %-18s | avg=%.2f (%d ratings)%n", c.getName(), c.getAverageRating(), c.getRatingCount());
        }
        System.out.println("  Flagged captains (<4.0 with 5+ ratings):");
        for (Captain c : ratingService.flaggedCaptains(captainService.allCaptains())) {
            System.out.println("    " + c.getName() + " (avg=" + String.format("%.2f", c.getAverageRating()) + ")");
        }

        // 12. End-of-day report
        earningsService.printEndOfDayReport(captainService.allCaptains());
    }
}
