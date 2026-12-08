package com.mytaxi.repo;

import com.mytaxi.domain.Location;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LocationRepository extends JpaRepository<Location, Long> {
    List<Location> findAllByOrderByRoadKmAsc();

    List<Location> findByPassengerIdOrderByCreatedAtDesc(Long passengerId);
}
