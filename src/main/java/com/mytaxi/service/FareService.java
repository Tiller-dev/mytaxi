package com.mytaxi.service;

import com.mytaxi.config.Pricing;
import com.mytaxi.domain.Discount;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.Trip;
import com.mytaxi.repo.DiscountRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Fares are distance on the main road x per-km, plus a base fare, never below the minimum.
 * The passenger's best active discount is then applied to that fare.
 */
@Service
public class FareService {

    private final Pricing pricing;
    private final DiscountRepository discounts;

    public FareService(Pricing pricing, DiscountRepository discounts) {
        this.pricing = pricing;
        this.discounts = discounts;
    }

    public BigDecimal distanceKm(double pickupRoadKm, double dropoffRoadKm) {
        double km = Math.abs(dropoffRoadKm - pickupRoadKm);
        return BigDecimal.valueOf(km).setScale(2, RoundingMode.HALF_UP);
    }

    /** Distance when the drop-off is unknown yet: a nominal 3 km in-town ride estimate. */
    public BigDecimal estimatedDistanceKm() {
        return new BigDecimal("3.00");
    }

    public BigDecimal grossFare(BigDecimal distanceKm) {
        BigDecimal fare = pricing.baseFare().add(pricing.perKm().multiply(distanceKm));
        if (fare.compareTo(pricing.minimumFare()) < 0) {
            fare = pricing.minimumFare();
        }
        return Money.r2(fare);
    }

    public Optional<Discount> bestActiveDiscount(Passenger passenger, LocalDate date) {
        List<Discount> all = discounts.findByPassengerIdOrderByValidToDesc(passenger.getId());
        return all.stream()
                .filter(d -> d.isActiveOn(date))
                .max(Comparator.comparing(Discount::getPercentage));
    }

    public BigDecimal discountAmount(BigDecimal gross, Discount discount) {
        if (discount == null) {
            return Money.zero();
        }
        return Money.r2(gross.multiply(discount.getPercentage()).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
    }

    /** Applies pricing and the passenger's discount to a trip; returns the trip for chaining. */
    public Trip price(Trip trip, BigDecimal distanceKm, LocalDate date) {
        BigDecimal gross = grossFare(distanceKm);
        Optional<Discount> discount = bestActiveDiscount(trip.getPassenger(), date);
        BigDecimal off = discountAmount(gross, discount.orElse(null));
        trip.setDistanceKm(distanceKm);
        trip.setFare(gross);
        trip.setDiscountAmount(off);
        trip.setAmountDue(Money.r2(gross.subtract(off)));
        trip.setDiscount(discount.orElse(null));
        return trip;
    }

    public Pricing pricing() {
        return pricing;
    }
}
