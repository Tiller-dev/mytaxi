package com.mytaxi.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class MapDtos {
    private MapDtos() {
    }

    public record LocationDto(Long id, String name, double lat, double lng, double roadKm) {
    }

    public record WaitingPassengerDto(Long tripId, Long passengerId, String passengerName,
                                      String pickupName, double lat, double lng,
                                      String paymentMethod, BigDecimal estimatedFare,
                                      Instant requestedAt) {
    }

    public record OnlineDriverDto(Long driverId, String driverName, String taxiRegistration,
                                  String taxiModel, double lat, double lng) {
    }

    public record PassengerOnTaxiDto(Long tripId, Long passengerId, String passengerName,
                                     String pickupName, String dropoffName, String status,
                                     Instant acceptedAt) {
    }

    public record TaxiPositionDto(Long taxiId, String registration, double lat, double lng) {
    }

    public record MapStateDto(List<WaitingPassengerDto> waitingPassengers,
                              List<OnlineDriverDto> onlineDrivers,
                              List<LocationDto> locations) {
    }

    /** Live event pushed over STOMP. */
    public record MapEvent(String type, Object payload, Instant at) {
        public static MapEvent of(String type, Object payload) {
            return new MapEvent(type, payload, Instant.now());
        }
    }
}
