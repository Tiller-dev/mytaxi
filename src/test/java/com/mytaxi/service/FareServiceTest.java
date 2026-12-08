package com.mytaxi.service;

import com.mytaxi.config.Pricing;
import com.mytaxi.domain.Discount;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.Trip;
import com.mytaxi.repo.DiscountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FareServiceTest {

    private final DiscountRepository discounts = mock(DiscountRepository.class);
    private final Pricing pricing = new Pricing(new BigDecimal("10.00"), new BigDecimal("12.50"),
            new BigDecimal("15.00"), 2.0, 14);
    private FareService fares;
    private Passenger passenger;

    @BeforeEach
    void setUp() {
        fares = new FareService(pricing, discounts);
        passenger = new Passenger();
        passenger.setId(7L);
    }

    @Test
    void distanceIsAbsoluteDifferenceAlongTheRoad() {
        assertThat(fares.distanceKm(1.2, 5.9)).isEqualByComparingTo("4.70");
        assertThat(fares.distanceKm(5.9, 1.2)).isEqualByComparingTo("4.70");
    }

    @Test
    void fareIsBasePlusPerKmRoundedToCents() {
        // 10 + 12.50 * 4.70 = 68.75
        assertThat(fares.grossFare(new BigDecimal("4.70"))).isEqualByComparingTo("68.75");
    }

    @Test
    void shortTripsNeverGoBelowTheMinimumFare() {
        // 10 + 12.50 * 0.1 = 11.25, below the R15 minimum
        assertThat(fares.grossFare(new BigDecimal("0.10"))).isEqualByComparingTo("15.00");
    }

    @Test
    void bestActiveDiscountIsAppliedAndExpiredOnesIgnored() {
        LocalDate today = LocalDate.now();
        Discount expired = discount("Old 30%", "30", today.minusDays(30), today.minusDays(2));
        Discount small = discount("Small 10%", "10", today.minusDays(1), today.plusDays(10));
        Discount big = discount("Big 20%", "20", today.minusDays(1), today.plusDays(10));
        when(discounts.findByPassengerIdOrderByValidToDesc(anyLong()))
                .thenReturn(List.of(expired, small, big));

        assertThat(fares.bestActiveDiscount(passenger, today)).contains(big);

        Trip trip = new Trip();
        trip.setPassenger(passenger);
        fares.price(trip, new BigDecimal("4.70"), today);
        assertThat(trip.getFare()).isEqualByComparingTo("68.75");
        assertThat(trip.getDiscountAmount()).isEqualByComparingTo("13.75");
        assertThat(trip.getAmountDue()).isEqualByComparingTo("55.00");
        assertThat(trip.getDiscount()).isSameAs(big);
    }

    @Test
    void noActiveDiscountMeansFullFareDue() {
        when(discounts.findByPassengerIdOrderByValidToDesc(anyLong())).thenReturn(List.of());
        Trip trip = new Trip();
        trip.setPassenger(passenger);
        fares.price(trip, new BigDecimal("2.00"), LocalDate.now());
        assertThat(trip.getFare()).isEqualByComparingTo("35.00");
        assertThat(trip.getDiscountAmount()).isEqualByComparingTo("0.00");
        assertThat(trip.getAmountDue()).isEqualByComparingTo("35.00");
        assertThat(fares.bestActiveDiscount(passenger, LocalDate.now())).isEmpty();
    }

    private Discount discount(String label, String pct, LocalDate from, LocalDate to) {
        Discount d = new Discount();
        d.setLabel(label);
        d.setPercentage(new BigDecimal(pct));
        d.setValidFrom(from);
        d.setValidTo(to);
        d.setPassenger(passenger);
        return d;
    }
}
