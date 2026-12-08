package com.mytaxi.dto;

import java.math.BigDecimal;

public record FareQuote(BigDecimal distanceKm, BigDecimal fare, BigDecimal discountAmount,
                        BigDecimal amountDue, String discountLabel) {
}
