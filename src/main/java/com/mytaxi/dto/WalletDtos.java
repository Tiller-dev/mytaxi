package com.mytaxi.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;

public final class WalletDtos {
    private WalletDtos() {
    }

    public record TopUpRequest(@NotNull @DecimalMin(value = "1.00") BigDecimal amount) {
    }

    public record WalletDto(BigDecimal balance, java.util.List<WalletTransactionDto> transactions) {
    }

    public record WalletTransactionDto(Long id, String type, BigDecimal amount,
                                       BigDecimal balanceAfter, String description, Instant at) {
    }

    public record DiscountDto(Long id, String label, BigDecimal percentage,
                              java.time.LocalDate validFrom, java.time.LocalDate validTo, boolean active) {
    }
}
