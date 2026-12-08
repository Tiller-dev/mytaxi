package com.mytaxi.web;

import com.mytaxi.domain.Driver;
import com.mytaxi.dto.DriverDtos.CheckInDto;
import com.mytaxi.dto.DriverDtos.CheckInRequest;
import com.mytaxi.dto.DriverDtos.DriverStateDto;
import com.mytaxi.dto.MapDtos.WaitingPassengerDto;
import com.mytaxi.dto.TripDtos.TripDto;
import com.mytaxi.repo.DriverRepository;
import com.mytaxi.service.CurrentUser;
import com.mytaxi.service.DriverService;
import com.mytaxi.service.TripService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/driver")
@PreAuthorize("hasRole('DRIVER')")
public class DriverController {

    private final CurrentUser currentUser;
    private final DriverRepository drivers;
    private final DriverService driverService;
    private final TripService tripService;

    public DriverController(CurrentUser currentUser, DriverRepository drivers, DriverService driverService,
                            TripService tripService) {
        this.currentUser = currentUser;
        this.drivers = drivers;
        this.driverService = driverService;
        this.tripService = tripService;
    }

    private Driver me() {
        return drivers.findByUserId(currentUser.userId())
                .orElseThrow(() -> new com.mytaxi.service.NotFoundException("No driver profile for this account"));
    }

    @GetMapping("/me")
    public DriverStateDto state() {
        return driverService.state(me());
    }

    @PostMapping("/online")
    public DriverStateDto online(@RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng) {
        return driverService.goOnline(me(), lat, lng);
    }

    @PostMapping("/offline")
    public DriverStateDto offline() {
        return driverService.goOffline(me());
    }

    @PostMapping("/move")
    public DriverStateDto move(@RequestParam double lat, @RequestParam double lng) {
        return driverService.move(me(), lat, lng);
    }

    @GetMapping("/waiting")
    public List<WaitingPassengerDto> waiting() {
        return tripService.waitingPassengers();
    }

    @PostMapping("/trips/{tripId}/accept")
    public TripDto accept(@PathVariable Long tripId) {
        return tripService.accept(tripId, me());
    }

    @PostMapping("/trips/{tripId}/start")
    public TripDto start(@PathVariable Long tripId) {
        return tripService.start(tripId, me());
    }

    @PostMapping("/trips/{tripId}/complete")
    public TripDto complete(@PathVariable Long tripId,
                            @RequestBody(required = false) com.mytaxi.dto.TripDtos.CompleteTripRequest complete) {
        return tripService.complete(tripId, me(),
                complete == null ? null : complete.dropoffName(),
                complete == null ? null : complete.dropoffLat(),
                complete == null ? null : complete.dropoffLng());
    }

    @PostMapping("/trips/{tripId}/cancel")
    public TripDto cancel(@PathVariable Long tripId, @RequestBody(required = false) com.mytaxi.dto.TripDtos.CancelTripRequest req) {
        return tripService.cancel(tripId, currentUser.userId(), true, req == null ? "Cancelled by driver" : req.reason());
    }

    @GetMapping("/active")
    public TripDto active() {
        return tripService.activeTripForDriver(me().getId());
    }

    @GetMapping("/trips")
    public List<TripDto> trips() {
        return tripService.historyForDriver(me().getId());
    }

    @PostMapping("/check-in")
    public CheckInDto checkIn(@Valid @RequestBody CheckInRequest req) {
        return driverService.checkIn(me(), req);
    }

    @GetMapping("/check-ins")
    public List<CheckInDto> checkIns() {
        return driverService.checkInsForDriver(me().getId());
    }
}
