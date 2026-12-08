package com.mytaxi.web;

import com.mytaxi.domain.Location;
import com.mytaxi.domain.Passenger;
import com.mytaxi.dto.MapDtos.LocationDto;
import com.mytaxi.dto.TripDtos.RequestTripRequest;
import com.mytaxi.dto.TripDtos.TripDto;
import com.mytaxi.dto.WalletDtos.DiscountDto;
import com.mytaxi.dto.WalletDtos.TopUpRequest;
import com.mytaxi.dto.WalletDtos.WalletDto;
import com.mytaxi.repo.LocationRepository;
import com.mytaxi.repo.PassengerRepository;
import com.mytaxi.repo.TripRepository;
import com.mytaxi.domain.TripStatus;
import com.mytaxi.service.CurrentUser;
import com.mytaxi.service.NotFoundException;
import com.mytaxi.service.TripService;
import com.mytaxi.service.WalletService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/passenger")
@PreAuthorize("hasRole('PASSENGER')")
public class PassengerController {

    private final CurrentUser currentUser;
    private final PassengerRepository passengers;
    private final TripRepository trips;
    private final TripService tripService;
    private final WalletService walletService;
    private final LocationRepository locations;

    public PassengerController(CurrentUser currentUser, PassengerRepository passengers, TripRepository trips,
                               TripService tripService, WalletService walletService, LocationRepository locations) {
        this.currentUser = currentUser;
        this.passengers = passengers;
        this.trips = trips;
        this.tripService = tripService;
        this.walletService = walletService;
        this.locations = locations;
    }

    private Passenger me() {
        return passengers.findByUserId(currentUser.userId())
                .orElseThrow(() -> new NotFoundException("No passenger profile for this account"));
    }

    /** Profile, balance, trip count, active trip and applicable discounts in one call. */
    @GetMapping("/me")
    public Map<String, Object> profile() {
        Passenger p = me();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", p.getId());
        out.put("name", p.displayName());
        out.put("walletBalance", p.getWalletBalance());
        out.put("tripCount", trips.countByPassengerIdAndStatus(p.getId(), TripStatus.COMPLETED));
        out.put("activeTrip", tripService.activeTripForPassenger(p.getId()));
        out.put("discounts", walletService.discounts(p));
        out.put("onRoad", p.isOnRoad());
        return out;
    }

    @GetMapping("/wallet")
    public WalletDto wallet() {
        return walletService.wallet(me());
    }

    @PostMapping("/wallet/top-up")
    public WalletDto topUp(@Valid @RequestBody TopUpRequest req) {
        return walletService.topUp(me(), req.amount());
    }

    @GetMapping("/discounts")
    public List<DiscountDto> discounts() {
        return walletService.discounts(me());
    }

    @GetMapping("/trips")
    public List<TripDto> trips() {
        return tripService.historyForPassenger(me().getId());
    }

    @PostMapping("/trips")
    public TripDto request(@Valid @RequestBody RequestTripRequest req) {
        return tripService.requestTrip(me(), req);
    }

    @GetMapping("/active")
    public TripDto active() {
        return tripService.activeTripForPassenger(me().getId());
    }

    @PostMapping("/trips/{tripId}/cancel")
    public TripDto cancel(@PathVariable Long tripId,
                          @RequestBody(required = false) com.mytaxi.dto.TripDtos.CancelTripRequest req) {
        return tripService.cancel(tripId, currentUser.userId(), false, req == null ? "Cancelled by passenger" : req.reason());
    }

    /** Stops on the main road: the passenger taps one to plan the next trip. */
    @GetMapping("/locations")
    public List<LocationDto> locations() {
        return locations.findAllByOrderByRoadKmAsc().stream()
                .map(this::toDto).toList();
    }

    /** Planned next trip: distance and fare estimate between two stops, with the passenger's discount. */
    @GetMapping("/plan")
    public Map<String, Object> plan(@org.springframework.web.bind.annotation.RequestParam Long from,
                                    @org.springframework.web.bind.annotation.RequestParam Long to) {
        Passenger p = me();
        List<Location> all = locations.findAllByOrderByRoadKmAsc();
        Location a = all.stream().filter(l -> l.getId().equals(from)).findFirst()
                .orElseThrow(() -> new NotFoundException("Stop " + from + " not found"));
        Location b = all.stream().filter(l -> l.getId().equals(to)).findFirst()
                .orElseThrow(() -> new NotFoundException("Stop " + to + " not found"));
        double km = Math.abs(a.getRoadKm() - b.getRoadKm());
        var fares = tripService.estimate(km, p);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", toDto(a));
        out.put("to", toDto(b));
        out.put("distanceKm", fares.distanceKm());
        out.put("fare", fares.fare());
        out.put("discountAmount", fares.discountAmount());
        out.put("amountDue", fares.amountDue());
        out.put("discountLabel", fares.discountLabel());
        out.put("walletBalance", p.getWalletBalance());
        out.put("canPayWithWallet", p.getWalletBalance().compareTo(fares.amountDue()) >= 0);
        return out;
    }

    private LocationDto toDto(Location l) {
        return new LocationDto(l.getId(), l.getName(), l.getLat(), l.getLng(), l.getRoadKm());
    }
}
