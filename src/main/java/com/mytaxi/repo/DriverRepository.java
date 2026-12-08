package com.mytaxi.repo;

import com.mytaxi.domain.Driver;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DriverRepository extends JpaRepository<Driver, Long> {
    Optional<Driver> findByUserId(Long userId);

    List<Driver> findByOnlineTrue();

    List<Driver> findByOwnerId(Long ownerId);
}
