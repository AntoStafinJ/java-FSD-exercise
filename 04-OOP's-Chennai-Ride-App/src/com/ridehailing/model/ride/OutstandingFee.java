package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;
import java.util.Objects;

/**
 * Unpaid cancellation or no-show fee owed by a customer to a specific captain.
 */
public final class OutstandingFee {

    private final String rideId;
    private final Money amount;
    private final Captain owedToCaptain;
    private final CancellationReason reason;

    public OutstandingFee(String rideId, Money amount, Captain owedToCaptain, CancellationReason reason) {
        this.rideId = Objects.requireNonNull(rideId, "rideId cannot be null");
        this.amount = Objects.requireNonNull(amount, "amount cannot be null");
        this.owedToCaptain = Objects.requireNonNull(owedToCaptain, "owedToCaptain cannot be null");
        this.reason = Objects.requireNonNull(reason, "reason cannot be null");
    }

    public String getRideId() {
        return rideId;
    }

    public Money getAmount() {
        return amount;
    }

    public Captain getOwedToCaptain() {
        return owedToCaptain;
    }

    public CancellationReason getReason() {
        return reason;
    }
}
