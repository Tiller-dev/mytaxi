package com.mytaxi.repo;

import com.mytaxi.domain.Taxi;
import com.mytaxi.domain.TaxiStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TaxiRepository extends JpaRepository<Taxi, Long> {
    List<Taxi> findByOwnerId(Long ownerId);

    Optional<Taxi> findByRegistration(String registration);

    long countByOwnerIdAndStatus(Long ownerId, TaxiStatus status);
}
