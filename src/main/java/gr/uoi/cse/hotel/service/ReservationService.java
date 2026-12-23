package gr.uoi.cse.hotel.service;
import gr.uoi.cse.hotel.dto.SearchRequest;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReservationService {

    private final ReservationRepository reservations;
    private final EventService eventService;

    public ReservationService(ReservationRepository reservations,
                              EventService eventService){
        this.reservations = reservations;
        this.eventService = eventService;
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

    public String managementReport(LocalDate from, LocalDate to, boolean includeCancelled, boolean details,
                                   String format) {
        if (from == null || to == null || to.isBefore(from))
            throw new IllegalArgumentException("Invalid report dates");
        List<Reservation> list = reservations.findAllByOrderByCheckInDateDesc().stream()
                .filter(r -> !r.getCheckInDate().isBefore(from) && !r.getCheckInDate().isAfter(to))
                .filter(r -> includeCancelled || r.getStatus() != ReservationStatus.CANCELLED).toList();
        BigDecimal revenue = list.stream().filter(r -> r.getStatus() != ReservationStatus.CANCELLED)
                .map(Reservation::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        long nights = list.stream().mapToLong(
                        r -> Duration.between(r.getCheckInDate().atStartOfDay(), r.getCheckOutDate().atStartOfDay()).toDays())
                .sum();
        StringBuilder b = new StringBuilder();
        if ("CSV".equalsIgnoreCase(format)) {
            b.append("code,guest,room,arrival,status,total\n");
            for (Reservation r : list)
                b.append(r.getCode()).append(',').append(r.getGuest().getFullName()).append(',')
                        .append(r.getRoom().getNumber()).append(',').append(r.getCheckInDate()).append(',')
                        .append(r.getStatus()).append(',').append(r.getTotalAmount()).append('\n');

        } else {
            b.append("HOTEL MANAGEMENT REPORT\nPeriod: ").append(from).append(" - ").append(to)
                    .append("\nReservations: ").append(list.size()).append("\nRoom nights: ").append(nights)
                    .append("\nRevenue: EUR ").append(revenue).append('\n');
            if (details)
                for (Reservation r : list)
                    b.append(r.getCode()).append(" | ").append(r.getGuest().getFullName()).append(" | room ")
                            .append(r.getRoom().getNumber()).append(" | ").append(r.getStatus()).append(" | EUR ")
                            .append(r.getTotalAmount()).append('\n');

        }
        eventService.log("REPORT", null, "GENERATED", "manager",
                "period=" + from + "/" + to + ", rows=" + list.size(), LocalDateTime.now());
        return b.toString();

    }
}
