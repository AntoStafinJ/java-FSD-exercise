package com.ridehailing.app;

import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;
import java.time.LocalDateTime;

/**
 * Seeds customers and captains for the simulated Chennai day.
 */
public final class ChennaiWorld {

    private ChennaiWorld() {
    }

    public record SeedData(
            Customer asha,
            Customer karthik,
            Customer divya,
            Customer vikram,
            Captain kycPendingCaptain,
            Captain shortTripCabCaptain,
            Captain highDuesAutoCaptain
    ) {
    }

    public static SeedData seed(CustomerService customerService, CaptainService captainService, LocalDateTime now) {
        Customer asha = customerService.register(
                new Customer("Asha Nair", "+91 98401 11111", ChennaiPlaces.EGMORE, "asha@okhdfcbank"));
        asha.topUpWallet(Money.of(1500));

        Customer karthik = customerService.register(
                new Customer("Karthik Raj", "+91 98401 22222", ChennaiPlaces.T_NAGAR, "karthik@okicici"));
        karthik.topUpWallet(Money.of(1000));

        Customer divya = customerService.register(
                new Customer("Divya Menon", "+91 98401 33333", ChennaiPlaces.GUINDY, "divya@okaxis"));
        divya.topUpWallet(Money.of(200));

        Customer vikram = customerService.register(
                new Customer("Vikram Iyer", "+91 98401 44444", ChennaiPlaces.ADYAR, "vikram@oksbi"));
        vikram.topUpWallet(Money.of(50));

        // 2 Bike captains (one KYC pending)
        Captain bike1 = captainService.register(
                new Captain("Bala Murugan", "+91 98402 11111", ChennaiPlaces.EGMORE,
                        new Bike("TN-09-AB-1001", "Honda Shine", "Black")));
        bike1.verifyKyc();

        Captain bike2 = captainService.register(
                new Captain("Senthil Kumar", "+91 98402 11112", ChennaiPlaces.T_NAGAR,
                        new Bike("TN-09-AB-1002", "TVS Apache", "Red")));
        // bike2 stays KYC_PENDING

        // 2 Auto captains (one near ₹500 dues, plus flagged rating history)
        Captain auto1 = captainService.register(
                new Captain("Murugan S", "+91 98402 22221", ChennaiPlaces.GUINDY,
                        new Auto("TN-09-AC-2001", "Bajaj RE", "Yellow"),
                        60.0, 5, 17, Money.of(460))); // avg 3.4 -> flagged, ₹460 dues
        auto1.verifyKyc();

        Captain auto2 = captainService.register(
                new Captain("Ramesh Babu", "+91 98402 22222", ChennaiPlaces.ADYAR,
                        new Auto("TN-09-AC-2002", "Piaggio Ape", "Yellow")));
        auto2.verifyKyc();

        // 2 CabEconomy captains (one only takes short trips <= 10 km near Egmore)
        Captain cabEco1 = captainService.register(
                new Captain("Suresh Pillai", "+91 98402 33331", ChennaiPlaces.EGMORE,
                        new CabEconomy("TN-09-AD-3001", "Swift Dzire", "White"), 10.0));
        cabEco1.verifyKyc();

        Captain cabEco2 = captainService.register(
                new Captain("Ravi Kumar", "+91 98402 33332", ChennaiPlaces.CHENNAI_CENTRAL,
                        new CabEconomy("TN-09-AD-3002", "Hyundai Aura", "Silver")));
        cabEco2.verifyKyc();

        // 2 CabPremium captains
        Captain cabPrem1 = captainService.register(
                new Captain("Arvind Swamy", "+91 98402 44441", ChennaiPlaces.T_NAGAR,
                        new CabPremium("TN-09-AE-4001", "Toyota Innova", "White")));
        cabPrem1.verifyKyc();

        Captain cabPrem2 = captainService.register(
                new Captain("Prakash Rao", "+91 98402 44442", ChennaiPlaces.VELACHERY,
                        new CabPremium("TN-09-AE-4002", "Kia Carens", "Grey")));
        cabPrem2.verifyKyc();

        for (Captain c : ListOfOnline(bike1, auto1, auto2, cabEco1, cabEco2, cabPrem1, cabPrem2)) {
            try {
                c.goOnline(c.getLocation(), now);
            } catch (CaptainNotEligibleException ignored) {
            }
        }

        return new SeedData(asha, karthik, divya, vikram, bike2, cabEco1, auto1);
    }

    private static Captain[] ListOfOnline(Captain... captains) {
        return captains;
    }
}
