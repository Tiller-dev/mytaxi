package com.mytaxi.repo;

import com.mytaxi.domain.DailyCheckIn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyCheckInRepository extends JpaRepository<DailyCheckIn, Long> {
    Optional<DailyCheckIn> findByDriverIdAndDate(Long driverId, LocalDate date);

    List<DailyCheckIn> findByOwnerIdOrderByDateDescCreatedAtDesc(Long ownerId);

    List<DailyCheckIn> findByDriverIdOrderByDateDesc(Long driverId);

    List<DailyCheckIn> findByOwnerIdAndDate(Long ownerId, LocalDate date);
}
