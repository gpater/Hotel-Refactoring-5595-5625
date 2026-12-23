package gr.uoi.cse.hotel.dto;

public record CancellationRequest(
        String reason,
        boolean waiveFee,
        boolean refund,
        boolean notifyGuest
) {
}
