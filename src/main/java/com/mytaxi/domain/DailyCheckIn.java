package com.mytaxi.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * End-of-day report a driver files with the owner: cash taken, trips done and the amount
 * to hand over.
 */
@Entity
@Table(name = "daily_check_in", uniqueConstraints = @UniqueConstraint(columnNames = {"driver_id", "check_in_date"}))
@Getter
@Setter
@NoArgsConstructor
public class DailyCheckIn extends BaseEntity {

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private Owner owner;

    @Column(name = "check_in_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal cashTaken = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal inAppTaken = BigDecimal.ZERO;

    @Column(nullable = false)
    private int tripsDone;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amountToHandOver = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amountHandedOver = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CheckInStatus status = CheckInStatus.SUBMITTED;

    private String notes;
}
