package com.ridehailing.service;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class EarningsService {

    public static final int COMMISSION_PERCENT = 20;

    public static final class DayEarnings {
        private final Captain captain;
        private int ridesCompleted;
        private Money rideEarnings = Money.ZERO;
        private Money feeEarnings = Money.ZERO;
        private Money commissionGenerated = Money.ZERO;
        private Money cashCollected = Money.ZERO;

        public DayEarnings(Captain captain) {
            this.captain = captain;
        }

        public Captain getCaptain() {
            return captain;
        }

        public int getRidesCompleted() {
            return ridesCompleted;
        }

        public Money getRideEarnings() {
            return rideEarnings;
        }

        public Money getFeeEarnings() {
            return feeEarnings;
        }

        public Money getTotalEarnings() {
            return rideEarnings.plus(feeEarnings);
        }

        public Money getCommissionGenerated() {
            return commissionGenerated;
        }

        public Money getCashCollected() {
            return cashCollected;
        }
    }

    private final Map<String, DayEarnings> perCaptain = new LinkedHashMap<>();
    private Money totalPaidByCustomers = Money.ZERO;
    private Money totalCaptainEarnings = Money.ZERO;
    private Money totalCommission = Money.ZERO;
    private Money totalGst = Money.ZERO;
    private Money totalCashCollected = Money.ZERO;
    private Money totalDigitalCollected = Money.ZERO;

    private DayEarnings entryFor(Captain captain) {
        return perCaptain.computeIfAbsent(captain.getId(), id -> new DayEarnings(captain));
    }

    public void recordPayment(Ride ride, FareReceipt receipt, PaymentMethod method) {
        Captain rideCaptain = ride.getCaptain();
        DayEarnings rideCaptainDay = entryFor(rideCaptain);

        Money netRide = receipt.getNetRideAmount();
        Money rideComm = netRide.percent(COMMISSION_PERCENT);
        Money rideEarn = netRide.minus(rideComm);

        rideCaptainDay.ridesCompleted++;
        rideCaptainDay.rideEarnings = rideCaptainDay.rideEarnings.plus(rideEarn);
        rideCaptainDay.commissionGenerated = rideCaptainDay.commissionGenerated.plus(rideComm);

        totalCaptainEarnings = totalCaptainEarnings.plus(rideEarn);
        totalCommission = totalCommission.plus(rideComm);

        for (OutstandingFee fee : receipt.getSettledFees()) {
            Money feeAmount = fee.getAmount();
            Money feeComm = feeAmount.percent(COMMISSION_PERCENT);
            Money feeEarn = feeAmount.minus(feeComm);

            DayEarnings feeCaptainDay = entryFor(fee.getOwedToCaptain());
            feeCaptainDay.feeEarnings = feeCaptainDay.feeEarnings.plus(feeEarn);
            feeCaptainDay.commissionGenerated = feeCaptainDay.commissionGenerated.plus(feeComm);

            totalCaptainEarnings = totalCaptainEarnings.plus(feeEarn);
            totalCommission = totalCommission.plus(feeComm);
        }

        totalGst = totalGst.plus(receipt.getGst());
        Money paid = receipt.getTotal();
        totalPaidByCustomers = totalPaidByCustomers.plus(paid);

        if (method == PaymentMethod.CASH) {
            totalCashCollected = totalCashCollected.plus(paid);
            rideCaptainDay.cashCollected = rideCaptainDay.cashCollected.plus(paid);
            Money duesAdded = paid.minus(rideEarn);
            rideCaptain.addDues(duesAdded);
        } else {
            totalDigitalCollected = totalDigitalCollected.plus(paid);
        }
    }

    public boolean isBalanced() {
        Money splitSum = totalCaptainEarnings.plus(totalCommission).plus(totalGst);
        Money collectionSum = totalCashCollected.plus(totalDigitalCollected);
        return totalPaidByCustomers.equals(splitSum) && totalPaidByCustomers.equals(collectionSum);
    }

    public Money getTotalPaidByCustomers() {
        return totalPaidByCustomers;
    }

    public Money getTotalCaptainEarnings() {
        return totalCaptainEarnings;
    }

    public Money getTotalCommission() {
        return totalCommission;
    }

    public Money getTotalGst() {
        return totalGst;
    }

    public Money getTotalCashCollected() {
        return totalCashCollected;
    }

    public Money getTotalDigitalCollected() {
        return totalDigitalCollected;
    }

    public void printEndOfDayReport(List<Captain> allCaptains) {
        System.out.println("\n=== END OF DAY EARNINGS REPORT ===");
        for (Captain c : allCaptains) {
            DayEarnings de = perCaptain.get(c.getId());
            if (de != null) {
                System.out.printf("  %-8s %-18s | Rides: %d | RideEarn: %-9s | FeeEarn: %-8s | Total: %-9s | Cash: %-9s | DuesOwed: %s%n",
                        c.getId(), c.getName(), de.getRidesCompleted(), de.getRideEarnings(),
                        de.getFeeEarnings(), de.getTotalEarnings(), de.getCashCollected(), c.getDuesOwed());
            }
        }
        System.out.println("----------------------------------");
        System.out.println("  Total paid by customers : " + totalPaidByCustomers);
        System.out.println("  Total captain earnings  : " + totalCaptainEarnings);
        System.out.println("  Platform commission     : " + totalCommission);
        System.out.println("  Government GST (5%)     : " + totalGst);
        System.out.println("  Cash collected          : " + totalCashCollected);
        System.out.println("  Digital collected       : " + totalDigitalCollected);
        System.out.println("  Books balanced          : " + (isBalanced() ? "YES" : "NO"));
    }
}
