package com.mytaxi.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;

public final class DriverDtos {
    private DriverDtos() {
    }

    public record DriverStateDto(Long driverId, String name, boolean online, boolean checkedInToday,
                                 String taxiRegistration, String taxiModel, String taxiColour,
                                 String ownerName, Long activeTripId, String activeTripStatus,
                                 Double lat, Double lng, Instant onlineSince) {
    }

    public record CheckInRequest(@NotNull BigDecimal cashTaken,
                                 @NotNull BigDecimal amountHandedOver,
                                 String notes) {
    }

    public record CheckInDto(Long id, Long driverId, String driverName, String ownerName,
                             String date, BigDecimal cashTaken, BigDecimal inAppTaken,
                             int tripsDone, BigDecimal amountToHandOver, BigDecimal amountHandedOver,
                             String status, String notes, Instant submittedAt) {
    }
}
