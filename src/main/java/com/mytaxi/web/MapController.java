package com.mytaxi.web;

import com.mytaxi.dto.MapDtos.LocationDto;
import com.mytaxi.dto.MapDtos.MapStateDto;
import com.mytaxi.dto.MapDtos.WaitingPassengerDto;
import com.mytaxi.repo.LocationRepository;
import com.mytaxi.service.DriverService;
import com.mytaxi.service.TripService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Read-only map state for any signed-in user. Live updates arrive over STOMP on /topic/map. */
@RestController
@RequestMapping("/api/map")
public class MapController {

    private final TripService tripService;
    private final DriverService driverService;
    private final LocationRepository locations;

    public MapController(TripService tripService, DriverService driverService, LocationRepository locations) {
        this.tripService = tripService;
        this.driverService = driverService;
        this.locations = locations;
    }

    @GetMapping("/state")
    public MapStateDto state() {
        List<LocationDto> stops = locations.findAllByOrderByRoadKmAsc().stream()
                .map(l -> new LocationDto(l.getId(), l.getName(), l.getLat(), l.getLng(), l.getRoadKm()))
                .toList();
        return new MapStateDto(tripService.waitingPassengers(), driverService.onlineDrivers(), stops);
    }

    @GetMapping("/waiting")
    public List<WaitingPassengerDto> waiting() {
        return tripService.waitingPassengers();
    }
}
