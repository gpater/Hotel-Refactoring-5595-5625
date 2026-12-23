package gr.uoi.cse.hotel.dto;

import java.math.BigDecimal;

public record PaymentRequest(
        BigDecimal amount,
        String method,
        String reference,
        boolean sendReceipt
) {
}
