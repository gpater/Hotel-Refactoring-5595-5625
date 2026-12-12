package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;

public record QuoteRequest(
        Long roomId,
        LocalDate checkIn,
        LocalDate checkOut,
        int adults,
        int children,
        boolean breakfast,
        boolean parking,
        boolean transfer,
        String promoCode,
        boolean vip) {
}
