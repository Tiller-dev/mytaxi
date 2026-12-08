package com.mytaxi.service;

import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.Trip;
import com.mytaxi.domain.WalletTransaction;
import com.mytaxi.domain.WalletTransactionType;
import com.mytaxi.dto.WalletDtos.DiscountDto;
import com.mytaxi.dto.WalletDtos.WalletDto;
import com.mytaxi.dto.WalletDtos.WalletTransactionDto;
import com.mytaxi.repo.DiscountRepository;
import com.mytaxi.repo.PassengerRepository;
import com.mytaxi.repo.WalletTransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class WalletService {

    private final PassengerRepository passengers;
    private final WalletTransactionRepository transactions;
    private final DiscountRepository discounts;

    public WalletService(PassengerRepository passengers, WalletTransactionRepository transactions,
                         DiscountRepository discounts) {
        this.passengers = passengers;
        this.transactions = transactions;
        this.discounts = discounts;
    }

    @Transactional
    public WalletDto topUp(Passenger passenger, BigDecimal amount) {
        BigDecimal amt = Money.r2(amount);
        if (amt.signum() <= 0) {
            throw new BusinessException("Top-up amount must be positive", HttpStatus.BAD_REQUEST);
        }
        Passenger managed = passengers.findById(passenger.getId()).orElseThrow();
        managed.setWalletBalance(Money.r2(managed.getWalletBalance().add(amt)));
        passengers.save(managed);
        record(managed, WalletTransactionType.TOP_UP, amt, null, "Wallet top-up");
        return wallet(managed);
    }

    @Transactional
    public WalletTransaction record(Passenger passenger, WalletTransactionType type, BigDecimal signedAmount,
                                    Trip trip, String description) {
        WalletTransaction tx = new WalletTransaction();
        tx.setPassenger(passenger);
        tx.setType(type);
        tx.setAmount(Money.r2(signedAmount));
        tx.setBalanceAfter(Money.r2(passenger.getWalletBalance()));
        tx.setTrip(trip);
        tx.setDescription(description);
        return transactions.save(tx);
    }

    /** Takes the money for a trip out of the wallet; fails when the balance is too low. */
    @Transactional
    public void charge(Passenger passenger, Trip trip) {
        Passenger managed = passengers.findById(passenger.getId()).orElseThrow();
        if (managed.getWalletBalance().compareTo(trip.getAmountDue()) < 0) {
            throw new BusinessException("Wallet balance too low for this fare (" + managed.getWalletBalance()
                    + " available, " + trip.getAmountDue() + " due)", HttpStatus.PAYMENT_REQUIRED);
        }
        managed.setWalletBalance(Money.r2(managed.getWalletBalance().subtract(trip.getAmountDue())));
        passengers.save(managed);
        record(managed, WalletTransactionType.TRIP_PAYMENT, trip.getAmountDue().negate(), trip,
                "Trip #" + trip.getId() + " to " + (trip.getDropoffName() == null ? "destination" : trip.getDropoffName()));
    }

    @Transactional(readOnly = true)
    public WalletDto wallet(Passenger passenger) {
        List<WalletTransactionDto> txs = transactions.findByPassengerIdOrderByCreatedAtDesc(passenger.getId())
                .stream()
                .map(t -> new WalletTransactionDto(t.getId(), t.getType().name(), t.getAmount(),
                        t.getBalanceAfter(), t.getDescription(), t.getCreatedAt()))
                .toList();
        return new WalletDto(passenger.getWalletBalance(), txs);
    }

    @Transactional(readOnly = true)
    public List<DiscountDto> discounts(Passenger passenger) {
        LocalDate today = TimeWindow.today();
        return discounts.findByPassengerIdOrderByValidToDesc(passenger.getId()).stream()
                .map(d -> new DiscountDto(d.getId(), d.getLabel(), d.getPercentage(),
                        d.getValidFrom(), d.getValidTo(), d.isActiveOn(today)))
                .toList();
    }
}
