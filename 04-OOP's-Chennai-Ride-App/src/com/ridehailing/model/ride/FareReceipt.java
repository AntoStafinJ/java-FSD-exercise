package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable itemized fare receipt. Computes tripFare, subtotal, GST, and total from its line items.
 */
public final class FareReceipt {

    public static final int GST_PERCENT = 5;

    private final Money fareBeforeSurge;
    private final Money waitingCharge;
    private final Money surgeCharge;
    private final Money nightCharge;
    private final Money tripFare;
    private final Money couponDiscount;
    private final Money previousFees;
    private final Money subtotal;
    private final Money gst;
    private final Money total;
    private final List<OutstandingFee> settledFees;

    public FareReceipt(Money fareBeforeSurge, Money waitingCharge, Money surgeCharge,
                       Money nightCharge, Money couponDiscount, Money previousFees,
                       List<OutstandingFee> settledFees) {
        this.fareBeforeSurge = Objects.requireNonNull(fareBeforeSurge, "fareBeforeSurge cannot be null");
        this.waitingCharge = Objects.requireNonNull(waitingCharge, "waitingCharge cannot be null");
        this.surgeCharge = Objects.requireNonNull(surgeCharge, "surgeCharge cannot be null");
        this.nightCharge = Objects.requireNonNull(nightCharge, "nightCharge cannot be null");
        this.couponDiscount = Objects.requireNonNull(couponDiscount, "couponDiscount cannot be null");
        this.previousFees = Objects.requireNonNull(previousFees, "previousFees cannot be null");
        this.settledFees = settledFees == null ? List.of() : List.copyOf(settledFees);

        this.tripFare = fareBeforeSurge.plus(waitingCharge).plus(surgeCharge).plus(nightCharge);
        this.subtotal = tripFare.minus(couponDiscount).plus(previousFees);
        this.gst = subtotal.percent(GST_PERCENT);
        this.total = subtotal.plus(gst);
    }

    public Money getFareBeforeSurge() {
        return fareBeforeSurge;
    }

    public Money getWaitingCharge() {
        return waitingCharge;
    }

    public Money getSurgeCharge() {
        return surgeCharge;
    }

    public Money getNightCharge() {
        return nightCharge;
    }

    public Money getTripFare() {
        return tripFare;
    }

    public Money getCouponDiscount() {
        return couponDiscount;
    }

    public Money getPreviousFees() {
        return previousFees;
    }

    public Money getSubtotal() {
        return subtotal;
    }

    public Money getGst() {
        return gst;
    }

    public Money getTotal() {
        return total;
    }

    public List<OutstandingFee> getSettledFees() {
        return Collections.unmodifiableList(settledFees);
    }

    /**
     * Ride amount excluding GST and previous fees (used for ride captain's 80/20 split).
     */
    public Money getNetRideAmount() {
        return tripFare.minus(couponDiscount);
    }

    public String format() {
        StringBuilder sb = new StringBuilder();
        sb.append("  Fare before surge : ").append(fareBeforeSurge).append("\n");
        if (!waitingCharge.isZero()) {
            sb.append("  Waiting charge    : ").append(waitingCharge).append("\n");
        }
        if (!surgeCharge.isZero()) {
            sb.append("  Surge charge      : ").append(surgeCharge).append("\n");
        }
        if (!nightCharge.isZero()) {
            sb.append("  Night charge      : ").append(nightCharge).append("\n");
        }
        sb.append("  Trip fare         : ").append(tripFare).append("\n");
        if (!couponDiscount.isZero()) {
            sb.append("  Coupon discount   : -").append(couponDiscount).append("\n");
        }
        if (!previousFees.isZero()) {
            sb.append("  Previous fees     : ").append(previousFees).append("\n");
        }
        sb.append("  Subtotal          : ").append(subtotal).append("\n");
        sb.append("  GST (5%)          : ").append(gst).append("\n");
        sb.append("  TOTAL             : ").append(total);
        return sb.toString();
    }
}
