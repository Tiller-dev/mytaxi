package com.mytaxi.repo;

import com.mytaxi.domain.WalletTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Long> {
    List<WalletTransaction> findByPassengerIdOrderByCreatedAtDesc(Long passengerId);
}
