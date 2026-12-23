package gr.uoi.cse.hotel.service;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;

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

}
