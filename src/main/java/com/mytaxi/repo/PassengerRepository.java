package com.mytaxi.repo;

import com.mytaxi.domain.Passenger;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PassengerRepository extends JpaRepository<Passenger, Long> {
    Optional<Passenger> findByUserId(Long userId);

    List<Passenger> findByOnRoadTrue();
}
