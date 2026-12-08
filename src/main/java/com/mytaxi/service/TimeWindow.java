package com.mytaxi.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Day boundaries in the app's business timezone (Africa/Johannesburg). */
public final class TimeWindow {

    public static final ZoneId ZONE = ZoneId.of("Africa/Johannesburg");

    private TimeWindow() {
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static Instant startOf(LocalDate date) {
        return date.atStartOfDay(ZONE).toInstant();
    }

    public static Instant endOf(LocalDate date) {
        return date.plusDays(1).atStartOfDay(ZONE).toInstant().minusNanos(1);
    }
}
