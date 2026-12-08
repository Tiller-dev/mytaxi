package com.mytaxi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * Fare rules for mytaxi. Override with mytaxi.pricing.* in application.yml or env vars.
 */
@ConfigurationProperties(prefix = "mytaxi.pricing")
public record Pricing(
        BigDecimal baseFare,
        BigDecimal perKm,
        BigDecimal minimumFare,
        /** km of main road at either end of the pick-up point within which a driver may accept. */
        double pickupRadiusKm,
        /** Whole days back the owner dashboard looks. */
        int earningsWindowDays) {

    public Pricing {
        if (baseFare == null) baseFare = new BigDecimal("10.00");
        if (perKm == null) perKm = new BigDecimal("12.50");
        if (minimumFare == null) minimumFare = new BigDecimal("15.00");
        if (pickupRadiusKm <= 0) pickupRadiusKm = 2.0;
        if (earningsWindowDays <= 0) earningsWindowDays = 14;
    }
}
