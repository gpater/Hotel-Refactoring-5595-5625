package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;

public record ReservationRequest(
        Long roomId,
        LocalDate checkIn,
        LocalDate checkOut,
        int adults,
        int children,
        boolean breakfast,
        boolean parking,
        boolean airportTransfer,
        String specialRequests,
        String source,
        String promoCode) {
}