package com.mytaxi.service;

import com.mytaxi.config.Pricing;
import com.mytaxi.domain.CheckInStatus;
import com.mytaxi.domain.DailyCheckIn;
import com.mytaxi.domain.Driver;
import com.mytaxi.domain.Owner;
import com.mytaxi.domain.PaymentMethod;
import com.mytaxi.domain.Taxi;
import com.mytaxi.domain.Trip;
import com.mytaxi.domain.TripStatus;
import com.mytaxi.dto.DriverDtos.CheckInDto;
import com.mytaxi.dto.MapDtos.PassengerOnTaxiDto;
import com.mytaxi.dto.OwnerDtos.DailyEarningsDto;
import com.mytaxi.dto.OwnerDtos.DriverEarningsDto;
import com.mytaxi.dto.OwnerDtos.OwnerDashboardDto;
import com.mytaxi.dto.OwnerDtos.TaxiEarningsDto;
import com.mytaxi.dto.OwnerDtos.TaxiOccupancyDto;
import com.mytaxi.repo.DailyCheckInRepository;
import com.mytaxi.repo.DriverRepository;
import com.mytaxi.repo.TaxiRepository;
import com.mytaxi.repo.TripRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class OwnerService {

    private final TaxiRepository taxis;
    private final DriverRepository drivers;
    private final TripRepository trips;
    private final DailyCheckInRepository checkIns;
    private final DriverService driverService;
    private final Pricing pricing;

    public OwnerService(TaxiRepository taxis, DriverRepository drivers, TripRepository trips,
                        DailyCheckInRepository checkIns, DriverService driverService, Pricing pricing) {
        this.taxis = taxis;
        this.drivers = drivers;
        this.trips = trips;
        this.checkIns = checkIns;
        this.driverService = driverService;
        this.pricing = pricing;
    }

    @Transactional(readOnly = true)
    public OwnerDashboardDto dashboard(Owner owner) {
        LocalDate today = TimeWindow.today();
        LocalDate from = today.minusDays(pricing.earningsWindowDays() - 1L);
        List<Taxi> ownerTaxis = taxis.findByOwnerId(owner.getId());
        List<Long> taxiIds = ownerTaxis.stream().map(Taxi::getId).toList();
        List<Driver> ownerDrivers = drivers.findByOwnerId(owner.getId());

        List<Trip> completed = trips.findByStatusAndCompletedAtBetween(
                TripStatus.COMPLETED, TimeWindow.startOf(from), TimeWindow.endOf(today)).stream()
                .filter(t -> t.getTaxi() != null && taxiIds.contains(t.getTaxi().getId()))
                .toList();

        BigDecimal total = Money.zero();
        List<DailyEarningsDto> byDay = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            LocalDate day = d;
            List<Trip> dayTrips = completed.stream()
                    .filter(t -> TimeWindow.startOf(day).equals(startOfDay(t)))
                    .toList();
            BigDecimal cash = sum(dayTrips, PaymentMethod.CASH);
            BigDecimal inApp = sum(dayTrips, PaymentMethod.WALLET);
            byDay.add(new DailyEarningsDto(day, cash, inApp, Money.r2(cash.add(inApp)), dayTrips.size()));
        }
        for (Trip t : completed) {
            total = total.add(t.getAmountDue());
        }

        List<DriverEarningsDto> byDriver = new ArrayList<>();
        for (Driver d : ownerDrivers) {
            List<Trip> mine = completed.stream()
                    .filter(t -> t.getDriver() != null && t.getDriver().getId().equals(d.getId()))
                    .toList();
            BigDecimal cash = sum(mine, PaymentMethod.CASH);
            BigDecimal inApp = sum(mine, PaymentMethod.WALLET);
            byDriver.add(new DriverEarningsDto(d.getId(), d.displayName(),
                    d.getTaxi() != null ? d.getTaxi().getRegistration() : "-",
                    mine.size(), cash, inApp, Money.r2(cash.add(inApp))));
        }
        byDriver.sort(Comparator.comparing(DriverEarningsDto::total).reversed());

        List<TaxiEarningsDto> byTaxi = new ArrayList<>();
        for (Taxi t : ownerTaxis) {
            List<Trip> mine = completed.stream()
                    .filter(tr -> tr.getTaxi() != null && tr.getTaxi().getId().equals(t.getId()))
                    .toList();
            BigDecimal sum = sum(mine, null);
            String driverName = ownerDrivers.stream()
                    .filter(d -> d.getTaxi() != null && d.getTaxi().getId().equals(t.getId()))
                    .map(Driver::displayName)
                    .findFirst().orElse("-");
            byTaxi.add(new TaxiEarningsDto(t.getId(), t.getRegistration(), t.getModel(), driverName,
                    mine.size(), sum));
        }

        DailyEarningsDto todayRow = byDay.get(byDay.size() - 1);
        long activeTaxis = ownerTaxis.stream()
                .filter(t -> t.getStatus() != com.mytaxi.domain.TaxiStatus.OFFLINE)
                .count();
        return new OwnerDashboardDto(Money.r2(total), todayRow.cash(), todayRow.inApp(), todayRow.total(),
                todayRow.trips(), activeTaxis, byDay, byDriver, byTaxi);
    }

    private static java.time.Instant startOfDay(Trip t) {
        return t.getCompletedAt().atZone(TimeWindow.ZONE).toLocalDate().atStartOfDay(TimeWindow.ZONE).toInstant();
    }

    private static BigDecimal sum(List<Trip> trips, PaymentMethod method) {
        BigDecimal total = Money.zero();
        for (Trip t : trips) {
            if (method == null || t.getPaymentMethod() == method) {
                total = total.add(t.getAmountDue());
            }
        }
        return Money.r2(total);
    }

    /** Every taxi with the passengers currently sitting in it. */
    @Transactional(readOnly = true)
    public List<TaxiOccupancyDto> occupancy(Owner owner) {
        List<Driver> ownerDrivers = drivers.findByOwnerId(owner.getId());
        List<TaxiOccupancyDto> result = new ArrayList<>();
        for (Taxi t : taxis.findByOwnerId(owner.getId())) {
            List<Trip> onBoard = trips.findByTaxiIdAndStatusIn(t.getId(),
                    List.of(TripStatus.ACCEPTED, TripStatus.IN_PROGRESS));
            Driver d = ownerDrivers.stream()
                    .filter(dr -> dr.getTaxi() != null && dr.getTaxi().getId().equals(t.getId()))
                    .findFirst().orElse(null);
            result.add(new TaxiOccupancyDto(t.getId(), t.getRegistration(), t.getModel(), t.getStatus().name(),
                    d != null ? d.displayName() : "-",
                    d != null && d.isOnline(),
                    onBoard.stream()
                            .map(tr -> new PassengerOnTaxiDto(tr.getId(), tr.getPassenger().getId(),
                                    tr.getPassenger().displayName(), tr.getPickupName(), tr.getDropoffName(),
                                    tr.getStatus().name(), tr.getAcceptedAt()))
                            .toList()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<CheckInDto> checkIns(Owner owner, LocalDate date) {
        List<DailyCheckIn> list = date == null
                ? checkIns.findByOwnerIdOrderByDateDescCreatedAtDesc(owner.getId())
                : checkIns.findByOwnerIdAndDate(owner.getId(), date);
        return list.stream().map(driverService::toDto).toList();
    }

    @Transactional
    public CheckInDto markReceived(Owner owner, Long checkInId) {
        DailyCheckIn c = checkIns.findById(checkInId)
                .orElseThrow(() -> new NotFoundException("Check-in " + checkInId + " not found"));
        if (!c.getOwner().getId().equals(owner.getId())) {
            throw new BusinessException("That check-in is not yours", HttpStatus.FORBIDDEN);
        }
        c.setStatus(CheckInStatus.RECEIVED);
        checkIns.save(c);
        return driverService.toDto(c);
    }
}
