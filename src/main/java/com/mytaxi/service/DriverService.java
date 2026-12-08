package com.mytaxi.service;

import com.mytaxi.domain.CheckInStatus;
import com.mytaxi.domain.DailyCheckIn;
import com.mytaxi.domain.Driver;
import com.mytaxi.domain.Owner;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.PaymentMethod;
import com.mytaxi.domain.Taxi;
import com.mytaxi.domain.TaxiStatus;
import com.mytaxi.domain.Trip;
import com.mytaxi.domain.TripStatus;
import com.mytaxi.dto.DriverDtos.CheckInDto;
import com.mytaxi.dto.DriverDtos.CheckInRequest;
import com.mytaxi.dto.DriverDtos.DriverStateDto;
import com.mytaxi.dto.MapDtos.OnlineDriverDto;
import com.mytaxi.repo.DailyCheckInRepository;
import com.mytaxi.repo.DriverRepository;
import com.mytaxi.repo.PassengerRepository;
import com.mytaxi.repo.TaxiRepository;
import com.mytaxi.repo.TripRepository;
import com.mytaxi.ws.MapEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class DriverService {

    private final DriverRepository drivers;
    private final PassengerRepository passengers;
    private final TaxiRepository taxis;
    private final TripRepository trips;
    private final DailyCheckInRepository checkIns;
    private final MapEventPublisher events;

    public DriverService(DriverRepository drivers, PassengerRepository passengers, TaxiRepository taxis,
                         TripRepository trips, DailyCheckInRepository checkIns, MapEventPublisher events) {
        this.drivers = drivers;
        this.passengers = passengers;
        this.taxis = taxis;
        this.trips = trips;
        this.checkIns = checkIns;
        this.events = events;
    }

    @Transactional
    public DriverStateDto goOnline(Driver driver, Double lat, Double lng) {
        Driver d = drivers.findById(driver.getId()).orElseThrow();
        if (d.getTaxi() == null) {
            throw new BusinessException("You have no taxi assigned. The owner must assign one before you can go online.",
                    HttpStatus.PRECONDITION_FAILED);
        }
        d.setOnline(true);
        d.setOnlineSince(Instant.now());
        if (lat != null && lng != null) {
            d.setLastLat(lat);
            d.setLastLng(lng);
        }
        d.getTaxi().setStatus(TaxiStatus.AVAILABLE);
        taxis.save(d.getTaxi());
        drivers.save(d);
        events.driverEvent("DRIVER_ONLINE", online(d));
        return state(d);
    }

    @Transactional
    public DriverStateDto goOffline(Driver driver) {
        Driver d = drivers.findById(driver.getId()).orElseThrow();
        Optional<Trip> active = trips.findFirstByDriverIdAndStatusIn(d.getId(),
                List.of(TripStatus.ACCEPTED, TripStatus.IN_PROGRESS));
        if (active.isPresent()) {
            throw new BusinessException("Finish trip #" + active.get().getId() + " before going offline");
        }
        d.setOnline(false);
        d.setOnlineSince(null);
        if (d.getTaxi() != null) {
            d.getTaxi().setStatus(TaxiStatus.OFFLINE);
            taxis.save(d.getTaxi());
        }
        drivers.save(d);
        events.driverEvent("DRIVER_OFFLINE", d.getId());
        return state(d);
    }

    /** Updates where the driver is on the main road while online. */
    @Transactional
    public DriverStateDto move(Driver driver, double lat, double lng) {
        Driver d = drivers.findById(driver.getId()).orElseThrow();
        if (!d.isOnline()) {
            throw new BusinessException("Go online before moving on the map");
        }
        d.setLastLat(lat);
        d.setLastLng(lng);
        drivers.save(d);
        events.driverEvent("DRIVER_MOVED", online(d));
        return state(d);
    }

    @Transactional(readOnly = true)
    public DriverStateDto state(Driver driver) {
        Driver d = drivers.findById(driver.getId()).orElseThrow();
        Optional<Trip> active = trips.findFirstByDriverIdAndStatusIn(d.getId(),
                List.of(TripStatus.ACCEPTED, TripStatus.IN_PROGRESS));
        Taxi t = d.getTaxi();
        Owner owner = d.getOwner() != null ? d.getOwner() : (t != null ? t.getOwner() : null);
        boolean checkedIn = checkIns.findByDriverIdAndDate(d.getId(), TimeWindow.today()).isPresent();
        return new DriverStateDto(d.getId(), d.displayName(), d.isOnline(), checkedIn,
                t != null ? t.getRegistration() : null,
                t != null ? t.getModel() : null,
                t != null ? t.getColour() : null,
                owner != null ? owner.displayName() : null,
                active.map(Trip::getId).orElse(null),
                active.map(trip -> trip.getStatus().name()).orElse(null),
                d.getLastLat(), d.getLastLng(), d.getOnlineSince());
    }

    @Transactional(readOnly = true)
    public List<OnlineDriverDto> onlineDrivers() {
        return drivers.findByOnlineTrue().stream().map(this::online).toList();
    }

    public OnlineDriverDto online(Driver d) {
        Taxi t = d.getTaxi();
        return new OnlineDriverDto(d.getId(), d.displayName(),
                t != null ? t.getRegistration() : "-", t != null ? t.getModel() : "-",
                d.getLastLat() == null ? -26.2041 : d.getLastLat(),
                d.getLastLng() == null ? 28.0473 : d.getLastLng());
    }

    /**
     * Daily check-in to the owner. The server works out trips done and cash/in-app taken from the
     * driver's completed trips today; the driver confirms the cash they hold and what they hand over.
     */
    @Transactional
    public CheckInDto checkIn(Driver driver, CheckInRequest req) {
        Driver d = drivers.findById(driver.getId()).orElseThrow();
        Owner owner = d.getOwner() != null ? d.getOwner() : (d.getTaxi() != null ? d.getTaxi().getOwner() : null);
        if (owner == null) {
            throw new BusinessException("You have no owner on record to check in with", HttpStatus.PRECONDITION_FAILED);
        }
        LocalDate today = TimeWindow.today();
        if (checkIns.findByDriverIdAndDate(d.getId(), today).isPresent()) {
            throw new BusinessException("You have already checked in for " + today);
        }
        Instant from = TimeWindow.startOf(today);
        Instant to = TimeWindow.endOf(today);
        long tripsDone = trips.countByDriverIdAndStatusAndCompletedAtBetween(
                d.getId(), TripStatus.COMPLETED, from, to);
        BigDecimal cash = trips.sumAmountByDriverAndMethod(
                d.getId(), TripStatus.COMPLETED, PaymentMethod.CASH, from, to);
        BigDecimal inApp = trips.sumAmountByDriverAndMethod(
                d.getId(), TripStatus.COMPLETED, PaymentMethod.WALLET, from, to);
        cash = Money.r2(cash);
        inApp = Money.r2(inApp);

        BigDecimal claimedCash = Money.r2(req.cashTaken());
        if (claimedCash.compareTo(cash) > 0) {
            throw new BusinessException("You cannot report more cash (" + claimedCash
                    + ") than your trips today earned (" + cash + ")", HttpStatus.BAD_REQUEST);
        }
        if (req.amountHandedOver() == null || req.amountHandedOver().signum() < 0
                || req.amountHandedOver().compareTo(claimedCash) > 0) {
            throw new BusinessException("Amount handed over must be between 0 and the cash taken", HttpStatus.BAD_REQUEST);
        }

        DailyCheckIn c = new DailyCheckIn();
        c.setDriver(d);
        c.setOwner(owner);
        c.setDate(today);
        c.setTripsDone((int) tripsDone);
        c.setCashTaken(claimedCash);
        c.setInAppTaken(inApp);
        c.setAmountToHandOver(cash);
        c.setAmountHandedOver(Money.r2(req.amountHandedOver()));
        c.setNotes(req.notes());
        c.setStatus(CheckInStatus.SUBMITTED);
        checkIns.save(c);
        d.setCheckedInToday(true);
        drivers.save(d);
        events.tripEvent("CHECK_IN_SUBMITTED", c.getDriver().displayName());
        return toDto(c);
    }

    @Transactional(readOnly = true)
    public List<CheckInDto> checkInsForDriver(Long driverId) {
        return checkIns.findByDriverIdOrderByDateDesc(driverId).stream().map(this::toDto).toList();
    }

    public CheckInDto toDto(DailyCheckIn c) {
        return new CheckInDto(c.getId(), c.getDriver().getId(), c.getDriver().displayName(),
                c.getOwner().displayName(), c.getDate().toString(), c.getCashTaken(), c.getInAppTaken(),
                c.getTripsDone(), c.getAmountToHandOver(), c.getAmountHandedOver(), c.getStatus().name(),
                c.getNotes(), c.getCreatedAt());
    }

    /** The passenger the driver is carrying right now, if any (used by the driver screen). */
    @Transactional(readOnly = true)
    public Passenger currentPassenger(Long driverId) {
        return trips.findFirstByDriverIdAndStatusIn(driverId, List.of(TripStatus.ACCEPTED, TripStatus.IN_PROGRESS))
                .map(Trip::getPassenger)
                .orElse(null);
    }
}
