package com.mytaxi.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class OwnerDtos {
    private OwnerDtos() {
    }

    public record DailyEarningsDto(LocalDate date, BigDecimal cash, BigDecimal inApp, BigDecimal total,
                                   int trips) {
    }

    public record DriverEarningsDto(Long driverId, String driverName, String taxiRegistration,
                                    int trips, BigDecimal cash, BigDecimal inApp, BigDecimal total) {
    }

    public record TaxiEarningsDto(Long taxiId, String registration, String model, String driverName,
                                  int trips, BigDecimal total) {
    }

    public record OwnerDashboardDto(BigDecimal totalEarnings, BigDecimal todayCash, BigDecimal todayInApp,
                                    BigDecimal todayTotal, int todayTrips, long activeTaxiCount,
                                    List<DailyEarningsDto> byDay,
                                    List<DriverEarningsDto> byDriver,
                                    List<TaxiEarningsDto> byTaxi) {
    }

    public record TaxiOccupancyDto(Long taxiId, String registration, String model, String status,
                                   String driverName, boolean driverOnline,
                                   List<MapDtos.PassengerOnTaxiDto> passengers) {
    }
}
