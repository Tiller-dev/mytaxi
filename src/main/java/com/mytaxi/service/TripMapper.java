package com.mytaxi.service;

import com.mytaxi.domain.Trip;
import com.mytaxi.dto.TripDtos.TripDto;
import org.springframework.stereotype.Component;

@Component
public class TripMapper {

    public TripDto toDto(Trip t) {
        return new TripDto(
                t.getId(),
                t.getStatus().name(),
                t.getPassenger() != null ? t.getPassenger().displayName() : null,
                t.getPassenger() != null ? t.getPassenger().getId() : null,
                t.getDriver() != null ? t.getDriver().displayName() : null,
                t.getDriver() != null ? t.getDriver().getId() : null,
                t.getTaxi() != null ? t.getTaxi().getRegistration() : null,
                t.getPickupName(), t.getPickupLat(), t.getPickupLng(),
                t.getDropoffName(), t.getDropoffLat(), t.getDropoffLng(),
                t.getDistanceKm(), t.getFare(), t.getDiscountAmount(), t.getAmountDue(),
                t.getPaymentMethod().name(),
                t.getDiscount() != null ? t.getDiscount().getLabel() : null,
                t.getCreatedAt(), t.getAcceptedAt(), t.getStartedAt(), t.getCompletedAt(),
                t.getCancelReason());
    }
}
