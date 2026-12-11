package com.ridehailing.model.common;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Defines Chennai Metro service boundaries, hotspots, congested zones, and peak/night hours.
 */
public final class ServiceArea {

    private static final double MIN_LAT = 12.80;
    private static final double MAX_LAT = 13.20;
    private static final double MIN_LON = 80.00;
    private static final double MAX_LON = 80.32;

    private static final List<Location> HOTSPOTS = List.of(
            ChennaiPlaces.CHENNAI_CENTRAL,
            ChennaiPlaces.KOYAMBEDU,
            ChennaiPlaces.CHENNAI_AIRPORT
    );

    private static final List<Location> CONGESTED_ZONES = List.of(
            ChennaiPlaces.T_NAGAR,
            ChennaiPlaces.KOYAMBEDU,
            ChennaiPlaces.PERUNGUDI,
            ChennaiPlaces.SHOLINGANALLUR
    );

    private ServiceArea() {
    }

    public static boolean isInside(Location location) {
        if (location == null) {
            throw new IllegalArgumentException("Location cannot be null");
        }
        double lat = location.getLatitude();
        double lon = location.getLongitude();
        return lat >= MIN_LAT && lat <= MAX_LAT && lon >= MIN_LON && lon <= MAX_LON;
    }

    public static boolean isHotspot(Location location) {
        if (location == null) {
            throw new IllegalArgumentException("Location cannot be null");
        }
        return HOTSPOTS.stream().anyMatch(h -> h.isWithinKm(location, 1.5));
    }

    public static boolean isCongestedZone(Location location) {
        if (location == null) {
            throw new IllegalArgumentException("Location cannot be null");
        }
        return CONGESTED_ZONES.stream().anyMatch(z -> z.isWithinKm(location, 3.0));
    }

    public static boolean isPeakHour(LocalDateTime dateTime) {
        if (dateTime == null) {
            throw new IllegalArgumentException("DateTime cannot be null");
        }
        LocalTime t = dateTime.toLocalTime();
        boolean morningPeak = !t.isBefore(LocalTime.of(8, 0)) && t.isBefore(LocalTime.of(11, 0));
        boolean eveningPeak = !t.isBefore(LocalTime.of(17, 0)) && t.isBefore(LocalTime.of(21, 0));
        return morningPeak || eveningPeak;
    }

    public static boolean isNightHour(LocalDateTime dateTime) {
        if (dateTime == null) {
            throw new IllegalArgumentException("DateTime cannot be null");
        }
        int hour = dateTime.getHour();
        return hour >= 23 || hour < 5;
    }
}
