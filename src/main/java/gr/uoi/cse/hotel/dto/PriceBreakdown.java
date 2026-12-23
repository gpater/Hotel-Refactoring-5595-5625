package gr.uoi.cse.hotel.dto;

import java.math.BigDecimal;

public record PriceBreakdown(BigDecimal roomAmount, BigDecimal extrasAmount,
                             BigDecimal discountAmount, BigDecimal total) {
}