package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class RatingService {

    public void rateCaptain(Ride ride, Customer byCustomer, int stars) throws InvalidRideStatusException {
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Only COMPLETED rides can be rated (status=" + ride.getStatus() + ")");
        }
        if (!ride.getRequest().getCustomer().equals(byCustomer)) {
            throw new IllegalArgumentException("Only the ride's customer can rate the captain");
        }
        if (ride.isRatedByCustomer()) {
            throw new InvalidRideStatusException("Customer has already rated ride " + ride.getId());
        }
        ride.getCaptain().receiveRating(stars);
        ride.markRatedByCustomer();
    }

    public void rateCustomer(Ride ride, Captain byCaptain, int stars) throws InvalidRideStatusException {
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Only COMPLETED rides can be rated (status=" + ride.getStatus() + ")");
        }
        if (!byCaptain.equals(ride.getCaptain())) {
            throw new IllegalArgumentException("Only the ride's captain can rate the customer");
        }
        if (ride.isRatedByCaptain()) {
            throw new InvalidRideStatusException("Captain has already rated ride " + ride.getId());
        }
        ride.getRequest().getCustomer().receiveRating(stars);
        ride.markRatedByCaptain();
    }

    public List<Captain> leaderboard(List<Captain> captains) {
        List<Captain> sorted = new ArrayList<>(captains);
        sorted.sort(new Comparator<Captain>() {
            @Override
            public int compare(Captain a, Captain b) {
                int byAvg = Double.compare(b.getAverageRating(), a.getAverageRating());
                if (byAvg != 0) {
                    return byAvg;
                }
                int byCount = Integer.compare(b.getRatingCount(), a.getRatingCount());
                if (byCount != 0) {
                    return byCount;
                }
                return a.getId().compareTo(b.getId());
            }
        });
        return sorted;
    }

    public List<Captain> flaggedCaptains(List<Captain> captains) {
        return captains.stream().filter(Captain::isFlagged).toList();
    }
}
