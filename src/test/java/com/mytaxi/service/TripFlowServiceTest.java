package com.mytaxi.service;

import com.mytaxi.domain.Driver;
import com.mytaxi.domain.Location;
import com.mytaxi.domain.Owner;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.PaymentMethod;
import com.mytaxi.domain.Taxi;
import com.mytaxi.domain.TaxiStatus;
import com.mytaxi.domain.TripStatus;
import com.mytaxi.dto.TripDtos.RequestTripRequest;
import com.mytaxi.dto.TripDtos.TripDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TripFlowServiceTest extends ServiceTestSupport {

    @Autowired TripService tripService;
    @Autowired WalletService walletService;
    @Autowired DriverService driverService;

    Passenger passenger;
    Passenger poorPassenger;
    Owner owner;
    Driver driver;

    @BeforeEach
    void setUp() {
        wipe();
        owner = owner("owner");
        Taxi taxi = taxi(owner, "MT 100 TEST");
        driver = driver("driver", owner, taxi);
        passenger = passenger("rider", "200.00");
        poorPassenger = passenger("broke", "5.00");

        Location a = new Location();
        a.setName("Stop A");
        a.setLat(-26.2030);
        a.setLng(28.0380);
        a.setRoadKm(0.0);
        locations.save(a);
        Location b = new Location();
        b.setName("Stop B");
        b.setLat(-26.2055);
        b.setLng(28.0550);
        b.setRoadKm(5.9);
        locations.save(b);
    }

    @Test
    void requestAcceptStartCompletePaysTheDriverAndReleasesTheTaxi() {
        TripDto requested = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2031, 28.0382, null, PaymentMethod.WALLET, "Stop B"));
        assertThat(requested.status()).isEqualTo("REQUESTED");
        assertThat(requested.pickupName()).isEqualTo("Stop A");
        assertThat(requested.distanceKm()).isEqualByComparingTo("5.90");
        assertThat(requested.amountDue()).isEqualByComparingTo("83.75");
        assertThat(tripService.waitingPassengers()).hasSize(1);

        driverService.goOnline(driver, -26.2040, 28.0450);
        assertThat(driverService.onlineDrivers()).hasSize(1);

        TripDto accepted = tripService.accept(requested.id(), driver);
        assertThat(accepted.status()).isEqualTo("ACCEPTED");
        assertThat(accepted.driverName()).isEqualTo("Test driver");
        assertThat(tripService.waitingPassengers()).isEmpty();
        assertThat(taxis.findById(driver.getTaxi().getId()).orElseThrow().getStatus()).isEqualTo(TaxiStatus.ON_TRIP);

        TripDto started = tripService.start(requested.id(), driver);
        assertThat(started.status()).isEqualTo("IN_PROGRESS");

        TripDto done = tripService.complete(requested.id(), driver, "Stop B", null, null);
        assertThat(done.status()).isEqualTo("COMPLETED");
        assertThat(done.amountDue()).isEqualByComparingTo("83.75");
        assertThat(passengers.findById(passenger.getId()).orElseThrow().getWalletBalance())
                .isEqualByComparingTo("116.25");
        assertThat(taxis.findById(driver.getTaxi().getId()).orElseThrow().getStatus()).isEqualTo(TaxiStatus.AVAILABLE);
    }

    @Test
    void walletWithTooLittleMoneyCannotRequestATrip() {
        assertThatThrownBy(() -> tripService.requestTrip(poorPassenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.WALLET, "Stop B")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("below the estimated fare");
        assertThat(tripService.waitingPassengers()).isEmpty();
    }

    @Test
    void cashPassengerCanRequestEvenWithAnEmptyWallet() {
        TripDto t = tripService.requestTrip(poorPassenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, "Stop B"));
        assertThat(t.status()).isEqualTo("REQUESTED");
    }

    @Test
    void aTapFarFromTheMainRoadIsRejected() {
        assertThatThrownBy(() -> tripService.requestTrip(passenger,
                new RequestTripRequest(-26.30, 28.20, null, PaymentMethod.CASH, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("main road");
    }

    @Test
    void aPassengerCannotHaveTwoOpenTrips() {
        tripService.requestTrip(passenger, new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, null));
        assertThatThrownBy(() -> tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already have");
    }

    @Test
    void offlineDriverCannotAccept() {
        TripDto t = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, null));
        assertThatThrownBy(() -> tripService.accept(t.id(), driver))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Go online");
    }

    @Test
    void onlyOneDriverCanTakeAPassenger() {
        Taxi otherTaxi = taxi(owner, "MT 200 TEST");
        Driver other = driver("seconddriver", owner, otherTaxi);
        driverService.goOnline(driver, -26.2040, 28.0450);
        driverService.goOnline(other, -26.2040, 28.0450);
        TripDto t = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, null));

        tripService.accept(t.id(), driver);
        assertThatThrownBy(() -> tripService.accept(t.id(), other))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already been taken");
    }

    @Test
    void passengerCancellingFreesTheWaitingList() {
        TripDto t = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, null));
        TripDto cancelled = tripService.cancel(t.id(), passenger.getUser().getId(), false, "Changed plans");
        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        assertThat(tripService.waitingPassengers()).isEmpty();
        assertThat(passengers.findById(passenger.getId()).orElseThrow().isOnRoad()).isFalse();
    }

    @Test
    void topUpIncreasesBalanceAndIsRecorded() {
        var wallet = walletService.topUp(passenger, new BigDecimal("50.00"));
        assertThat(wallet.balance()).isEqualByComparingTo("250.00");
        assertThat(wallet.transactions()).anyMatch(t -> t.type().equals("TOP_UP")
                && t.amount().compareTo(new BigDecimal("50.00")) == 0);
    }

    @Test
    void discountIsAppliedOnTheFinalFare() {
        discount(passenger, "Rider 20%", "20", LocalDate.now().minusDays(1), LocalDate.now().plusDays(5));
        TripDto t = tripService.requestTrip(passenger,
                new RequestTripRequest(-26.2030, 28.0380, null, PaymentMethod.CASH, "Stop B"));
        assertThat(t.discountAmount()).isEqualByComparingTo("16.75");
        assertThat(t.amountDue()).isEqualByComparingTo("67.00");
        assertThat(t.discountLabel()).isEqualTo("Rider 20%");
    }
}
