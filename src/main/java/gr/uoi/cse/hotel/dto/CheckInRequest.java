package gr.uoi.cse.hotel.dto;

public record CheckInRequest(
        int actualAdults,
        int actualChildren,
        String documentNumber,
        boolean roomInspected,
        String notes,
        boolean sendWelcome
) {
}
