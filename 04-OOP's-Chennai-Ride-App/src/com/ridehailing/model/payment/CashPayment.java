package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;
import java.util.Objects;

public class CashPayment implements Payable {

    private final Captain collectedBy;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Not attempted";

    public CashPayment(Captain collectedBy) {
        this.collectedBy = Objects.requireNonNull(collectedBy, "collectedBy cannot be null");
    }

    @Override
    public PaymentStatus pay(Money amount) {
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("Payment object can only be used once");
        }
        if (amount == null || amount.isZero()) {
            throw new IllegalArgumentException("Payment amount must be positive");
        }
        this.status = PaymentStatus.SUCCESS;
        this.resultMessage = "Cash collected " + amount + " by " + collectedBy.getName();
        return this.status;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.CASH;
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
