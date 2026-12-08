package com.mytaxi.dto;

import com.mytaxi.domain.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;
import java.time.Instant;

public final class TripDtos {
    private TripDtos() {
    }

    public record RequestTripRequest(
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
            @NotBlank String pickupName,
            @NotNull PaymentMethod paymentMethod,
            String dropoffName) {
    }

    public record TripDto(Long id, String status, String passengerName, Long passengerId,
                          String driverName, Long driverId, String taxiRegistration,
                          String pickupName, double pickupLat, double pickupLng,
                          String dropoffName, Double dropoffLat, Double dropoffLng,
                          BigDecimal distanceKm, BigDecimal fare, BigDecimal discountAmount,
                          BigDecimal amountDue, String paymentMethod, String discountLabel,
                          Instant createdAt, Instant acceptedAt, Instant startedAt,
                          Instant completedAt, String cancelReason) {
    }

    public record CompleteTripRequest(String dropoffName, Double dropoffLat, Double dropoffLng) {
    }

    public record CancelTripRequest(String reason) {
    }
}
