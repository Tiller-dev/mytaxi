package com.mytaxi.service;

import com.mytaxi.domain.Driver;
import com.mytaxi.domain.Location;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.Payment;
import com.mytaxi.domain.PaymentMethod;
import com.mytaxi.domain.PaymentStatus;
import com.mytaxi.domain.Taxi;
import com.mytaxi.domain.TaxiStatus;
import com.mytaxi.domain.Trip;
import com.mytaxi.domain.TripStatus;
import com.mytaxi.dto.MapDtos.WaitingPassengerDto;
import com.mytaxi.dto.TripDtos.RequestTripRequest;
import com.mytaxi.dto.TripDtos.TripDto;
import com.mytaxi.repo.DriverRepository;
import com.mytaxi.repo.LocationRepository;
import com.mytaxi.repo.PassengerRepository;
import com.mytaxi.repo.PaymentRepository;
import com.mytaxi.repo.TaxiRepository;
import com.mytaxi.repo.TripRepository;
import com.mytaxi.ws.MapEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

@Service
public class TripService {

    private static final List<TripStatus> OPEN = List.of(TripStatus.REQUESTED, TripStatus.ACCEPTED,
            TripStatus.IN_PROGRESS);

    private final TripRepository trips;
    private final PassengerRepository passengers;
    private final DriverRepository drivers;
    private final TaxiRepository taxis;
    private final PaymentRepository payments;
    private final LocationRepository locations;
    private final WalletService wallet;
    private final FareService fares;
    private final TripMapper mapper;
    private final MapEventPublisher events;

    public TripService(TripRepository trips, PassengerRepository passengers, DriverRepository drivers,
                       TaxiRepository taxis, PaymentRepository payments, LocationRepository locations,
                       WalletService wallet, FareService fares, TripMapper mapper, MapEventPublisher events) {
        this.trips = trips;
        this.passengers = passengers;
        this.drivers = drivers;
        this.taxis = taxis;
        this.payments = payments;
        this.locations = locations;
        this.wallet = wallet;
        this.fares = fares;
        this.mapper = mapper;
        this.events = events;
    }

    /** Passenger taps the map to request a pickup on the main road. */
    @Transactional
    public TripDto requestTrip(Passenger passenger, RequestTripRequest req) {
        Passenger managed = passengers.findById(passenger.getId()).orElseThrow();
        trips.findFirstByPassengerIdAndStatusIn(managed.getId(), OPEN).ifPresent(t -> {
            throw new BusinessException("You already have a " + t.getStatus().name().toLowerCase()
                    + " trip (#" + t.getId() + "). Finish or cancel it first.");
        });
        Location pickup = nearestRoadPoint(req.lat(), req.lng());
        if (pickup == null) {
            throw new BusinessException("Pick a point on the main road (within "
                    + fares.pricing().pickupRadiusKm() + " km of a stop)", HttpStatus.BAD_REQUEST);
        }

        managed.setOnRoad(true);
        managed.setLat(pickup.getLat());
        managed.setLng(pickup.getLng());
        passengers.save(managed);

        Trip trip = new Trip();
        trip.setPassenger(managed);
        trip.setPickupName(req.pickupName() == null || req.pickupName().isBlank() ? pickup.getName() : req.pickupName());
        trip.setPickupLat(pickup.getLat());
        trip.setPickupLng(pickup.getLng());
        trip.setPaymentMethod(req.paymentMethod());
        trip.setStatus(TripStatus.REQUESTED);

        Location dropoff = req.dropoffName() == null || req.dropoffName().isBlank()
                ? null : nearestRoadPointByName(req.dropoffName());
        BigDecimal distance = dropoff != null
                ? fares.distanceKm(pickup.getRoadKm(), dropoff.getRoadKm())
                : fares.estimatedDistanceKm();
        if (dropoff != null) {
            trip.setDropoffName(dropoff.getName());
            trip.setDropoffLat(dropoff.getLat());
            trip.setDropoffLng(dropoff.getLng());
        }
        fares.price(trip, distance, TimeWindow.today());

        if (req.paymentMethod() == PaymentMethod.WALLET
                && managed.getWalletBalance().compareTo(trip.getAmountDue()) < 0) {
            throw new BusinessException("Wallet balance " + managed.getWalletBalance()
                    + " is below the estimated fare " + trip.getAmountDue() + ". Top up or pay cash.",
                    HttpStatus.PAYMENT_REQUIRED);
        }

        trips.save(trip);
        Payment payment = new Payment();
        payment.setTrip(trip);
        payment.setMethod(req.paymentMethod());
        payment.setStatus(PaymentStatus.PENDING);
        payment.setAmount(trip.getAmountDue());
        payment.setDiscountAmount(trip.getDiscountAmount());
        payments.save(payment);

        TripDto dto = mapper.toDto(trip);
        events.passengerEvent("PASSENGER_WAITING", waiting(trip));
        return dto;
    }

    /** Driver accepts the waiting passenger. */
    @Transactional
    public TripDto accept(Long tripId, Driver driver) {
        Driver managed = drivers.findById(driver.getId()).orElseThrow();
        if (!managed.isOnline()) {
            throw new BusinessException("Go online before accepting a passenger");
        }
        if (managed.getTaxi() == null) {
            throw new BusinessException("You have no taxi assigned yet - ask the owner to assign one");
        }
        trips.findFirstByDriverIdAndStatusIn(managed.getId(), OPEN).ifPresent(t -> {
            throw new BusinessException("You are already on trip #" + t.getId() + " (" + t.getStatus() + ")");
        });
        Trip trip = trips.findById(tripId)
                .orElseThrow(() -> new NotFoundException("Trip " + tripId + " not found"));
        if (trip.getStatus() != TripStatus.REQUESTED) {
            throw new BusinessException("That passenger has already been taken (" + trip.getStatus() + ")");
        }
        Location pickupPoint = nearestRoadPoint(trip.getPickupLat(), trip.getPickupLng());
        double driverRoadKm = nearestRoadPoint(managed.getLastLat(), managed.getLastLng()) != null
                ? nearestRoadPoint(managed.getLastLat(), managed.getLastLng()).getRoadKm()
                : 0;
        if (pickupPoint != null && Math.abs(pickupPoint.getRoadKm() - driverRoadKm) > fares.pricing().pickupRadiusKm()) {
            throw new BusinessException("That passenger is too far from you on the main road ("
                    + String.format("%.1f", Math.abs(pickupPoint.getRoadKm() - driverRoadKm)) + " km)");
        }

        trip.setDriver(managed);
        trip.setTaxi(managed.getTaxi());
        trip.setStatus(TripStatus.ACCEPTED);
        trip.setAcceptedAt(Instant.now());
        trips.save(trip);

        managed.getTaxi().setStatus(TaxiStatus.ON_TRIP);
        taxis.save(managed.getTaxi());
        managed.getUser();
        passengers.findById(trip.getPassenger().getId()).ifPresent(p -> {
            p.setOnRoad(false);
            passengers.save(p);
        });

        TripDto dto = mapper.toDto(trip);
        events.passengerEvent("PASSENGER_TAKEN", waiting(trip));
        events.tripEvent("TRIP_ACCEPTED", dto);
        return dto;
    }

    @Transactional
    public TripDto start(Long tripId, Driver driver) {
        Trip trip = driverTrip(tripId, driver);
        if (trip.getStatus() != TripStatus.ACCEPTED) {
            throw new BusinessException("Trip must be accepted before it can start");
        }
        trip.setStatus(TripStatus.IN_PROGRESS);
        trip.setStartedAt(Instant.now());
        trips.save(trip);
        TripDto dto = mapper.toDto(trip);
        events.tripEvent("TRIP_STARTED", dto);
        return dto;
    }

    /** Driver ends the trip: fare is finalised, paid (wallet or cash) and the driver is free again. */
    @Transactional
    public TripDto complete(Long tripId, Driver driver, String dropoffName, Double dropoffLat, Double dropoffLng) {
        Trip trip = driverTrip(tripId, driver);
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException("Trip must be in progress before it can end");
        }
        Location pickup = nearestRoadPoint(trip.getPickupLat(), trip.getPickupLng());
        Location dropoff = dropoffName != null && !dropoffName.isBlank()
                ? nearestRoadPointByName(dropoffName)
                : nearestRoadPoint(dropoffLat, dropoffLng);
        BigDecimal distance = (dropoff != null && pickup != null)
                ? fares.distanceKm(pickup.getRoadKm(), dropoff.getRoadKm())
                : trip.getDistanceKm();
        if (dropoff != null) {
            trip.setDropoffName(dropoff.getName());
            trip.setDropoffLat(dropoff.getLat());
            trip.setDropoffLng(dropoff.getLng());
        }
        fares.price(trip, distance, TimeWindow.today());

        Payment payment = payments.findByTripId(trip.getId()).orElseGet(() -> {
            Payment p = new Payment();
            p.setTrip(trip);
            p.setMethod(trip.getPaymentMethod());
            return p;
        });
        payment.setMethod(trip.getPaymentMethod());
        payment.setAmount(trip.getAmountDue());
        payment.setDiscountAmount(trip.getDiscountAmount());

        if (trip.getPaymentMethod() == PaymentMethod.WALLET) {
            wallet.charge(trip.getPassenger(), trip);
            payment.setStatus(PaymentStatus.PAID);
            payment.setReference("WALLET-" + trip.getId());
            payment.setPaidAt(Instant.now());
        } else {
            payment.setStatus(PaymentStatus.PAID);
            payment.setReference("CASH-" + trip.getId());
            payment.setPaidAt(Instant.now());
        }
        payments.save(payment);

        trip.setStatus(TripStatus.COMPLETED);
        trip.setCompletedAt(Instant.now());
        trips.save(trip);

        Driver managed = drivers.findById(driver.getId()).orElseThrow();
        managed.setLastLat(trip.getPickupLat());
        managed.setLastLng(trip.getPickupLng());
        drivers.save(managed);
        if (managed.getTaxi() != null) {
            managed.getTaxi().setStatus(TaxiStatus.AVAILABLE);
            taxis.save(managed.getTaxi());
        }
        TripDto dto = mapper.toDto(trip);
        events.tripEvent("TRIP_COMPLETED", dto);
        return dto;
    }

    @Transactional
    public TripDto cancel(Long tripId, Long userId, boolean byDriver, String reason) {
        Trip trip = trips.findById(tripId).orElseThrow(() -> new NotFoundException("Trip " + tripId + " not found"));
        if (!trip.isOpen()) {
            throw new BusinessException("Trip #" + tripId + " is already " + trip.getStatus());
        }
        boolean isOwner = (trip.getPassenger() != null && trip.getPassenger().getUser().getId().equals(userId))
                || (trip.getDriver() != null && trip.getDriver().getUser().getId().equals(userId));
        if (!isOwner) {
            throw new BusinessException("You cannot cancel this trip", HttpStatus.FORBIDDEN);
        }
        if (byDriver && trip.getStatus() == TripStatus.IN_PROGRESS) {
            throw new BusinessException("A trip in progress cannot be cancelled - end it instead");
        }
        trip.setStatus(TripStatus.CANCELLED);
        trip.setCancelReason(reason == null || reason.isBlank() ? "Cancelled" : reason);
        trips.save(trip);

        Passenger p = passengers.findById(trip.getPassenger().getId()).orElseThrow();
        p.setOnRoad(false);
        passengers.save(p);
        payments.findByTripId(trip.getId()).ifPresent(pay -> {
            pay.setStatus(PaymentStatus.FAILED);
            payments.save(pay);
        });
        if (trip.getDriver() != null) {
            Driver d = drivers.findById(trip.getDriver().getId()).orElseThrow();
            if (d.getTaxi() != null) {
                d.getTaxi().setStatus(d.isOnline() ? TaxiStatus.AVAILABLE : TaxiStatus.OFFLINE);
                taxis.save(d.getTaxi());
            }
        }
        TripDto dto = mapper.toDto(trip);
        events.passengerEvent("PASSENGER_LEFT", new Object[] {trip.getId()});
        events.tripEvent("TRIP_CANCELLED", dto);
        return dto;
    }

    @Transactional(readOnly = true)
    public List<TripDto> historyForPassenger(Long passengerId) {
        return trips.findByPassengerIdOrderByCreatedAtDesc(passengerId).stream().map(mapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<TripDto> historyForDriver(Long driverId) {
        return trips.findByDriverIdOrderByCreatedAtDesc(driverId).stream().map(mapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<WaitingPassengerDto> waitingPassengers() {
        return trips.findByStatusInOrderByCreatedAtAsc(List.of(TripStatus.REQUESTED)).stream()
                .map(this::waiting)
                .sorted(Comparator.comparing(WaitingPassengerDto::requestedAt))
                .toList();
    }

    /** Price a route without creating a trip: used by the passenger's "plan next trip" screen. */
    @Transactional(readOnly = true)
    public com.mytaxi.dto.FareQuote estimate(double distanceKm, Passenger passenger) {
        Trip probe = new Trip();
        probe.setPassenger(passengers.findById(passenger.getId()).orElseThrow());
        fares.price(probe, BigDecimal.valueOf(distanceKm).setScale(2, java.math.RoundingMode.HALF_UP),
                TimeWindow.today());
        return new com.mytaxi.dto.FareQuote(probe.getDistanceKm(), probe.getFare(), probe.getDiscountAmount(),
                probe.getAmountDue(), probe.getDiscount() != null ? probe.getDiscount().getLabel() : null);
    }

    public WaitingPassengerDto waiting(Trip t) {
        return new WaitingPassengerDto(t.getId(), t.getPassenger().getId(), t.getPassenger().displayName(),
                t.getPickupName(), t.getPickupLat(), t.getPickupLng(), t.getPaymentMethod().name(),
                t.getAmountDue(), t.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public TripDto activeTripForPassenger(Long passengerId) {
        return trips.findFirstByPassengerIdAndStatusIn(passengerId, OPEN).map(mapper::toDto).orElse(null);
    }

    @Transactional(readOnly = true)
    public TripDto activeTripForDriver(Long driverId) {
        return trips.findFirstByDriverIdAndStatusIn(driverId, OPEN).map(mapper::toDto).orElse(null);
    }

    private Trip driverTrip(Long tripId, Driver driver) {
        Trip trip = trips.findById(tripId).orElseThrow(() -> new NotFoundException("Trip " + tripId + " not found"));
        if (trip.getDriver() == null || !trip.getDriver().getId().equals(driver.getId())) {
            throw new BusinessException("Trip #" + tripId + " is not yours", HttpStatus.FORBIDDEN);
        }
        return trip;
    }

    /** Closest stop on the main road to a tapped point, or null when the tap is too far off it. */
    public Location nearestRoadPoint(Double lat, Double lng) {
        if (lat == null || lng == null) {
            return null;
        }
        Location best = null;
        double bestKm = Double.MAX_VALUE;
        for (Location l : locations.findAllByOrderByRoadKmAsc()) {
            double km = haversineKm(lat, lng, l.getLat(), l.getLng());
            if (km < bestKm) {
                bestKm = km;
                best = l;
            }
        }
        if (best == null || bestKm > fares.pricing().pickupRadiusKm()) {
            return null;
        }
        return best;
    }

    public Location nearestRoadPointByName(String name) {
        return locations.findAll().stream()
                .filter(l -> l.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElseThrow(() -> new BusinessException("Unknown drop-off '" + name + "'", HttpStatus.BAD_REQUEST));
    }

    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }
}
