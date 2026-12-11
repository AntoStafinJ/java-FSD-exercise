package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;
import java.util.Objects;
import java.util.Random;

public class UpiPayment implements Payable {

    private final String upiId;
    private final boolean bankOutage;
    private final Random random;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Not attempted";

    public UpiPayment(String upiId, boolean bankOutage, Random random) {
        this.upiId = Objects.requireNonNull(upiId, "upiId cannot be null");
        this.bankOutage = bankOutage;
        this.random = Objects.requireNonNull(random, "random cannot be null");
    }

    @Override
    public PaymentStatus pay(Money amount) {
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("Payment object can only be used once");
        }
        if (amount == null || amount.isZero()) {
            throw new IllegalArgumentException("Payment amount must be positive");
        }
        if (bankOutage) {
            this.status = PaymentStatus.FAILED;
            this.resultMessage = "UPI payment failed: bank server outage for " + upiId;
            return this.status;
        }
        long ref = 100000000000L + (long) (random.nextDouble() * 900000000000L);
        this.status = PaymentStatus.SUCCESS;
        this.resultMessage = "UPI paid " + amount + " via " + upiId + " (Ref: " + ref + ")";
        return this.status;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.UPI;
    }

    @Override
    public PaymentStatus status() {
        return status;
    }

    @Override
    public String resultMessage() {
        return resultMessage;
    }
}
