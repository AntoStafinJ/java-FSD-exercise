package com.ridehailing.service;

import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.CashPayment;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.payment.UpiPayment;
import com.ridehailing.model.payment.WalletPayment;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import java.util.Random;

public class PaymentService {

    public Payable createPayable(PaymentMethod method, Customer customer, Captain captain,
                                 boolean upiOutage, Random random) {
        return switch (method) {
            case UPI -> new UpiPayment(customer.getUpiId(), upiOutage, random);
            case CASH -> new CashPayment(captain);
            case WALLET -> new WalletPayment(customer);
        };
    }

    /**
     * Dynamic dispatch: calls payable.pay(amount) without checking the concrete class.
     */
    public PaymentStatus collect(Payable payable, Money amount) throws RideHailingException {
        return payable.pay(amount);
    }
}
