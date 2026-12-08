package com.mytaxi.domain;

public enum TripStatus {
    /** Passenger requested a ride, waiting for a driver. */
    REQUESTED,
    /** A driver accepted; the passenger is in/next to the taxi. */
    ACCEPTED,
    /** Driver started the trip. */
    IN_PROGRESS,
    /** Trip finished; payment settled. */
    COMPLETED,
    /** Passenger or driver cancelled before the trip started. */
    CANCELLED
}
