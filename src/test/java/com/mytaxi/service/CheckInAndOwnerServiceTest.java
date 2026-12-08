package com.mytaxi.service;

import com.mytaxi.domain.Driver;
import com.mytaxi.domain.Owner;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.PaymentMethod;
import com.mytaxi.domain.Taxi;
import com.mytaxi.domain.Trip;
import com.mytaxi.domain.TripStatus;
import com.mytaxi.dto.DriverDtos.CheckInDto;
import com.mytaxi.dto.DriverDtos.CheckInRequest;
import com.mytaxi.dto.OwnerDtos.OwnerDashboardDto;
import com.mytaxi.dto.TripDtos.RequestTripRequest;
import com.mytaxi.dto.TripDtos.TripDto;
import com.mytaxi.repo.DailyCheckInRepository;
import com.mytaxi.repo.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CheckInAndOwnerServiceTest extends ServiceTestSupport {

    @Autowired TripService tripService;
    @Autowired DriverService driverService;
    @Autowired OwnerService ownerService;
    @Autowired DailyCheckInRepository checkIns;
    @Autowired TripRepository trips;

    Owner owner;
    Driver driver;
    Passenger passenger;

    @BeforeEach
    void setUp() {
        wipe();
        owner = owner("owner");
        driver = driver("driver", owner, taxi(owner, "MT 300 TEST"));
        passenger = passenger("rider", "500.00");
        var a = new com.mytaxi.domain.Location();
        a.setName("Stop A");
        a.setLat(-26.2030);
        a.setLng(28.0380);
        a.setRoadKm(0);
        locations.save(a);
        var b = new com.mytaxi.domain.Location();
        b.setName("Stop B");
        b.setLat(-26.2055);
        b.setLng(28.0550);
        b.setRoadKm(5.9);
        locations.save(b);
    }

    private TripDto runCashTrip() {
        driverService.goOnline(driver, -26.2035, 28.0400);
        TripDto t = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, "Stop B"));
        tripService.accept(t.id(), driver);
        tripService.start(t.id(), driver);
        return tripService.complete(t.id(), driver, "Stop B", null, null);
    }

    @Test
    void checkInRecordsTripsAndCashAndCannotBeFiledTwice() {
        runCashTrip();

        CheckInDto c = driverService.checkIn(driver,
                new CheckInRequest(new BigDecimal("83.75"), new BigDecimal("60.00"), "R20 short"));
        assertThat(c.tripsDone()).isEqualTo(1);
        assertThat(c.cashTaken()).isEqualByComparingTo("83.75");
        assertThat(c.inAppTaken()).isEqualByComparingTo("0.00");
        assertThat(c.amountToHandOver()).isEqualByComparingTo("83.75");
        assertThat(c.amountHandedOver()).isEqualByComparingTo("60.00");
        assertThat(c.ownerName()).isEqualTo("Test owner");

        assertThatThrownBy(() -> driverService.checkIn(driver,
                new CheckInRequest(new BigDecimal("0"), new BigDecimal("0"), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already checked in");
    }

    @Test
    void cannotClaimMoreCashThanTheTripsEarned() {
        assertThatThrownBy(() -> driverService.checkIn(driver,
                new CheckInRequest(new BigDecimal("500.00"), new BigDecimal("500.00"), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("more cash");
    }

    @Test
    void cannotHandOverMoreThanCashTaken() {
        runCashTrip();
        assertThatThrownBy(() -> driverService.checkIn(driver,
                new CheckInRequest(new BigDecimal("83.75"), new BigDecimal("100.00"), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("handed over");
    }

    @Test
    void ownerDashboardSplitsCashAndInAppPerDriverAndTaxi() {
        runCashTrip();
        TripDto walletTrip = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.WALLET, "Stop B"));
        tripService.accept(walletTrip.id(), driver);
        tripService.start(walletTrip.id(), driver);
        tripService.complete(walletTrip.id(), driver, "Stop B", null, null);

        OwnerDashboardDto d = ownerService.dashboard(owner);
        assertThat(d.todayTrips()).isEqualTo(2);
        assertThat(d.todayCash()).isEqualByComparingTo("83.75");
        assertThat(d.todayInApp()).isEqualByComparingTo("83.75");
        assertThat(d.todayTotal()).isEqualByComparingTo("167.50");
        assertThat(d.byDay()).hasSize(14);
        assertThat(d.byDriver()).hasSize(1);
        assertThat(d.byDriver().get(0).trips()).isEqualTo(2);
        assertThat(d.byTaxi().get(0).registration()).isEqualTo("MT 300 TEST");
        assertThat(d.byTaxi().get(0).total()).isEqualByComparingTo("167.50");
    }

    @Test
    void ownerSeesWhoIsOnEachTaxiWhileTheTripRuns() {
        driverService.goOnline(driver, -26.2035, 28.0400);
        TripDto t = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, "Stop B"));
        tripService.accept(t.id(), driver);

        var occupancy = ownerService.occupancy(owner);
        assertThat(occupancy).hasSize(1);
        assertThat(occupancy.get(0).passengers()).hasSize(1);
        assertThat(occupancy.get(0).passengers().get(0).passengerName()).isEqualTo("Test rider");

        tripService.start(t.id(), driver);
        tripService.complete(t.id(), driver, "Stop B", null, null);
        assertThat(ownerService.occupancy(owner).get(0).passengers()).isEmpty();
    }

    @Test
    void ownerSeesCheckInsAndCanMarkThemReceived() {
        runCashTrip();
        CheckInDto c = driverService.checkIn(driver, new CheckInRequest(new BigDecimal("83.75"), new BigDecimal("83.75"), null));

        var mine = ownerService.checkIns(owner, null);
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).status()).isEqualTo("SUBMITTED");

        var received = ownerService.markReceived(owner, c.id());
        assertThat(received.status()).isEqualTo("RECEIVED");
    }

    @Test
    void driverCannotGoOfflineInTheMiddleOfATrip() {
        driverService.goOnline(driver, -26.2035, 28.0400);
        TripDto t = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, null));
        tripService.accept(t.id(), driver);
        assertThatThrownBy(() -> driverService.goOffline(driver))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Finish trip");
    }

    @Test
    void onlyCompletedTripsCountTowardsEarnings() {
        driverService.goOnline(driver, -26.2035, 28.0400);
        TripDto t = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, null));
        tripService.accept(t.id(), driver);
        Trip trip = trips.findById(t.id()).orElseThrow();
        trip.setStatus(TripStatus.COMPLETED);
        trip.setCompletedAt(Instant.now());
        trips.save(trip);

        assertThat(ownerService.dashboard(owner).todayTrips()).isEqualTo(1);
    }
}
