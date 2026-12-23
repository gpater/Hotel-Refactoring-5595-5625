package gr.uoi.cse.hotel.service;
import gr.uoi.cse.hotel.dto.SearchRequest;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ReservationService {

    private final ReservationRepository reservations;

    public ReservationService(ReservationRepository reservations){
        this.reservations = reservations;
    }

    public Reservation getReservation(Long id){
        return reservations.findById(id).orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
    }

    public List<Reservation> allReservations() {
        return reservations.findAllByOrderByCheckInDateDesc();
    }

    public List<Reservation> searchReservations(SearchRequest request) {

        List<Reservation> result = new ArrayList<>(reservations.findAllByOrderByCheckInDateDesc());

        if (request.query() != null && !request.query().isBlank()) {
            String q = request.query().trim().toLowerCase();
            result = result.stream()
                    .filter(x -> x.getCode().toLowerCase().contains(q)
                            || x.getGuest().getFullName().toLowerCase().contains(q)
                            || x.getGuest().getEmail().toLowerCase().contains(q)
                            || x.getRoom().getNumber().toLowerCase().contains(q))
                    .toList();
        }

        if (request.status() != null && !request.status().isBlank() && !request.status().equals("ALL")) {
            ReservationStatus s = ReservationStatus.valueOf(request.status());
            result = result.stream().filter(x -> x.getStatus() == s).toList();
        }

        if (request.from() != null)
            result = result.stream().filter(x -> !x.getCheckOutDate().isBefore(request.from())).toList();

        if (request.to() != null)
            result = result.stream().filter(x -> !x.getCheckInDate().isAfter(request.to())).toList();

        if (request.source() != null && !request.source().isBlank() && !request.source().equals("ALL"))
            result = result.stream().filter(x -> request.source().equalsIgnoreCase(x.getSource())).toList();

        if (request.unpaidOnly())
            result = result.stream().filter(
                            x -> x.getPaymentStatus() != PaymentStatus.PAID && x.getStatus() != ReservationStatus.CANCELLED)
                    .toList();

        return result;
    }
}
