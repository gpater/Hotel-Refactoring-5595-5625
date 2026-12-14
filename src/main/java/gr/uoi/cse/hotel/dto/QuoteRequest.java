package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;

public record QuoteRequest(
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
