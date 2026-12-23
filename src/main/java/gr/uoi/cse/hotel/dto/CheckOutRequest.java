package gr.uoi.cse.hotel.dto;

import java.math.BigDecimal;

public record CheckOutRequest(
        BigDecimal minibar,
        BigDecimal damages,
        BigDecimal lateFee,
        String paymentMethod,
        String paymentReference,
        boolean emailInvoice) {
}