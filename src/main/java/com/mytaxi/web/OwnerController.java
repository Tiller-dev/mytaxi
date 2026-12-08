package com.mytaxi.web;

import com.mytaxi.domain.Owner;
import com.mytaxi.dto.DriverDtos.CheckInDto;
import com.mytaxi.dto.OwnerDtos.OwnerDashboardDto;
import com.mytaxi.dto.OwnerDtos.TaxiOccupancyDto;
import com.mytaxi.repo.OwnerRepository;
import com.mytaxi.service.CurrentUser;
import com.mytaxi.service.NotFoundException;
import com.mytaxi.service.OwnerService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/owner")
@PreAuthorize("hasRole('OWNER')")
public class OwnerController {

    private final CurrentUser currentUser;
    private final OwnerRepository owners;
    private final OwnerService ownerService;

    public OwnerController(CurrentUser currentUser, OwnerRepository owners, OwnerService ownerService) {
        this.currentUser = currentUser;
        this.owners = owners;
        this.ownerService = ownerService;
    }

    private Owner me() {
        return owners.findByUserId(currentUser.userId())
                .orElseThrow(() -> new NotFoundException("No owner profile for this account"));
    }

    @GetMapping("/dashboard")
    public OwnerDashboardDto dashboard() {
        return ownerService.dashboard(me());
    }

    @GetMapping("/taxi-occupancy")
    public List<TaxiOccupancyDto> occupancy() {
        return ownerService.occupancy(me());
    }

    @GetMapping("/check-ins")
    public List<CheckInDto> checkIns(@RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ownerService.checkIns(me(), date);
    }

    @PostMapping("/check-ins/{id}/received")
    public CheckInDto received(@PathVariable Long id) {
        return ownerService.markReceived(me(), id);
    }
}
