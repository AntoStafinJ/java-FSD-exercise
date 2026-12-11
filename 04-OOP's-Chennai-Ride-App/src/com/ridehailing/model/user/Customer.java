package com.ridehailing.model.user;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class Customer extends User {

    private static int idCounter = 1001;
    private static final Money MAX_TOP_UP = Money.of(10000);

    private final String upiId;
    private Money walletBalance;
    private final List<Ride> rideHistory = new ArrayList<>();
    private final List<OutstandingFee> outstandingFees = new ArrayList<>();
    private final Set<String> usedCoupons = new HashSet<>();

    public Customer(String name, String phone, Location location, String upiId) {
        super("CUS-" + (idCounter++), name, phone, location);
        if (upiId == null || !upiId.contains("@")) {
            throw new IllegalArgumentException("Invalid UPI ID (must contain @): " + upiId);
        }
        this.upiId = upiId.trim();
        this.walletBalance = Money.ZERO;
    }

    @Override
    public String getRole() {
        return "CUSTOMER";
    }

    public String getUpiId() {
        return upiId;
    }

    public Money getWalletBalance() {
        return walletBalance;
    }

    public void topUpWallet(Money amount) {
        if (amount == null || amount.isZero() || amount.isGreaterThan(MAX_TOP_UP)) {
            throw new IllegalArgumentException("Top-up must be positive and at most " + MAX_TOP_UP);
        }
        this.walletBalance = this.walletBalance.plus(amount);
    }

    public void debitWallet(Money amount) throws InsufficientWalletBalanceException {
        if (amount == null || amount.isZero()) {
            throw new IllegalArgumentException("Debit amount must be positive");
        }
        if (walletBalance.isLessThan(amount)) {
            throw new InsufficientWalletBalanceException(walletBalance, amount);
        }
        this.walletBalance = this.walletBalance.minus(amount);
    }

    public void addRideToHistory(Ride ride) {
        if (ride != null && !rideHistory.contains(ride)) {
            rideHistory.add(ride);
        }
    }

    public List<Ride> getRideHistory() {
        return Collections.unmodifiableList(rideHistory);
    }

    public void addOutstandingFee(OutstandingFee fee) {
        if (fee != null) {
            outstandingFees.add(fee);
        }
    }

    public List<OutstandingFee> getOutstandingFees() {
        return Collections.unmodifiableList(outstandingFees);
    }

    public Money getTotalOutstandingFees() {
        Money total = Money.ZERO;
        for (OutstandingFee fee : outstandingFees) {
            total = total.plus(fee.getAmount());
        }
        return total;
    }

    public List<OutstandingFee> clearOutstandingFees() {
        List<OutstandingFee> cleared = new ArrayList<>(outstandingFees);
        outstandingFees.clear();
        return cleared;
    }

    public boolean hasUsedCoupon(String code) {
        return code != null && usedCoupons.contains(code.trim().toUpperCase(Locale.ROOT));
    }

    public void markCouponUsed(String code) {
        if (code != null && !code.isBlank()) {
            usedCoupons.add(code.trim().toUpperCase(Locale.ROOT));
        }
    }

    public void updateLocation(Location location) {
        moveTo(location);
    }
}
