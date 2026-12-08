package com.mytaxi.repo;

import com.mytaxi.domain.Driver;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.Taxi;
import com.mytaxi.domain.Trip;
import com.mytaxi.domain.TripStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {

    List<Trip> findByPassengerIdOrderByCreatedAtDesc(Long passengerId);

    List<Trip> findByDriverIdOrderByCreatedAtDesc(Long driverId);

    List<Trip> findByStatusInOrderByCreatedAtAsc(Collection<TripStatus> statuses);

    Optional<Trip> findFirstByPassengerIdAndStatusIn(Long passengerId, Collection<TripStatus> statuses);

    Optional<Trip> findFirstByDriverIdAndStatusIn(Long driverId, Collection<TripStatus> statuses);

    List<Trip> findByTaxiIdAndStatusIn(Long taxiId, Collection<TripStatus> statuses);

    long countByPassengerIdAndStatus(Long passengerId, TripStatus status);

    long countByDriverIdAndStatusAndCompletedAtBetween(Long driverId, TripStatus status, Instant from, Instant to);

    long countByDriverIdAndPaymentMethodAndStatusAndCompletedAtBetween(
            Long driverId, com.mytaxi.domain.PaymentMethod method, TripStatus status, Instant from, Instant to);

    @Query("select coalesce(sum(t.amountDue),0) from Trip t where t.driver.id = :driverId and t.status = :status "
            + "and t.completedAt between :from and :to and t.paymentMethod = :method")
    java.math.BigDecimal sumAmountByDriverAndMethod(@Param("driverId") Long driverId,
                                                    @Param("status") TripStatus status,
                                                    @Param("method") com.mytaxi.domain.PaymentMethod method,
                                                    @Param("from") Instant from,
                                                    @Param("to") Instant to);

    List<Trip> findByStatusAndCompletedAtBetween(TripStatus status, Instant from, Instant to);

    List<Trip> findByStatusInAndTaxiOwnerId(Collection<TripStatus> statuses, Long ownerId);
}
