package gr.uoi.cse.hotel.service;
import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.GuestRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReservationService {

    private final ReservationRepository reservations;
    private final EventService eventService;
    private final GuestRepository guests;
    private final RoomRepository rooms;
    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final PricingService pricingService;

    public ReservationService(ReservationRepository reservations,
                              EventService eventService,
                              GuestRepository guests,
                              RoomRepository rooms,
                              PaymentService paymentService,
                              NotificationService notificationService,
                              PricingService pricingService) {
        this.reservations = reservations;
        this.eventService = eventService;
        this.guests = guests;
        this.rooms = rooms;
        this.paymentService = paymentService;
        this.notificationService = notificationService;
        this.pricingService = pricingService;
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

        String report = "CSV".equalsIgnoreCase(format)
                ? buildCsv(list)
                : buildText(from, to, list, details);

        eventService.log("REPORT", null, "GENERATED", "manager",
                "period=" + from + "/" + to + ", rows=" + list.size(), LocalDateTime.now());
        return report;
    }

    private String buildCsv(List<Reservation> list) {
        StringBuilder b = new StringBuilder("code,guest,room,arrival,status,total\n");
        for (Reservation r : list)
            b.append(r.getCode()).append(',').append(r.getGuest().getFullName()).append(',')
                    .append(r.getRoom().getNumber()).append(',').append(r.getCheckInDate()).append(',')
                    .append(r.getStatus()).append(',').append(r.getTotalAmount()).append('\n');
        return b.toString();
    }

    private String buildText(LocalDate from, LocalDate to, List<Reservation> list, boolean details) {
        BigDecimal revenue = list.stream().filter(r -> r.getStatus() != ReservationStatus.CANCELLED)
                .map(Reservation::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        long nights = list.stream().mapToLong(
                        r -> Duration.between(r.getCheckInDate().atStartOfDay(), r.getCheckOutDate().atStartOfDay()).toDays())
                .sum();
        StringBuilder b = new StringBuilder("HOTEL MANAGEMENT REPORT\nPeriod: ").append(from).append(" - ").append(to)
                .append("\nReservations: ").append(list.size()).append("\nRoom nights: ").append(nights)
                .append("\nRevenue: EUR ").append(revenue).append('\n');
        if (details)
            for (Reservation r : list)
                b.append(r.getCode()).append(" | ").append(r.getGuest().getFullName()).append(" | room ")
                        .append(r.getRoom().getNumber()).append(" | ").append(r.getStatus()).append(" | EUR ")
                        .append(r.getTotalAmount()).append('\n');
        return b.toString();
    }

    public Reservation checkIn(Long id, CheckInRequest request, String actor) {

        Reservation r = getReservation(id);
        if (r.getStatus() != ReservationStatus.CONFIRMED)
            throw new IllegalStateException("Only confirmed reservations can check in");
        if (!LocalDate.now().equals(r.getCheckInDate()))
            throw new IllegalStateException("Check-in is allowed only on arrival date");
        if (request.actualAdults() < 1 || request.actualAdults() + request.actualChildren() > r.getRoom().getCapacity())
            throw new IllegalArgumentException("Invalid guest count");
        if (request.documentNumber() == null || request.documentNumber().trim().length() < 5)
            throw new IllegalArgumentException("Identity document is required");
        if (!request.roomInspected() || !r.getRoom().isClean())
            throw new IllegalStateException("Room must be inspected and clean");

        r.setAdults(request.actualAdults());
        r.setChildren(request.actualChildren());
        r.getGuest().setDocumentNumber(request.documentNumber().trim());
        r.setStatus(ReservationStatus.CHECKED_IN);
        r.setActualCheckIn(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        r.getRoom().setClean(false);
        reservations.save(r);
        guests.save(r.getGuest());
        rooms.save(r.getRoom());
        eventService.log("RESERVATION", id, "CHECKED_IN", actor,
                "guests=" + (request.actualAdults() + request.actualChildren()) + ", notes=" + clean(request.notes()), LocalDateTime.now());
        if (request.sendWelcome())
            notificationService.addToOutbox("TO=" + r.getGuest().getEmail() + "|SUBJECT=Welcome|BODY=Welcome to our hotel. Room "
                    + r.getRoom().getNumber());
        return r;
    }

    private String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public Reservation checkOut(Long id, CheckOutRequest request, String actor) {
        Reservation r = getReservation(id);
        if (r.getStatus() != ReservationStatus.CHECKED_IN)
            throw new IllegalStateException("Only checked-in reservations can check out");

        BigDecimal charges = validateCharges(request);
        r.setTotalAmount(r.getTotalAmount().add(charges));
        settleBalance(r, request, actor);

        r.setStatus(ReservationStatus.CHECKED_OUT);
        r.setActualCheckOut(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        r.getRoom().setClean(false);
        applyLoyalty(r.getGuest(), r.getTotalAmount());
        reservations.save(r);
        rooms.save(r.getRoom());
        guests.save(r.getGuest());
        eventService.log("RESERVATION", id, "CHECKED_OUT", actor,
                "extra charges=" + charges + ", total=" + r.getTotalAmount(), LocalDateTime.now());
        if (request.emailInvoice())
            notificationService.addToOutbox("TO=" + r.getGuest().getEmail() + "|SUBJECT=Invoice " + r.getCode()
                    + "|BODY=Total EUR " + r.getTotalAmount() + ", paid EUR " + r.getPaidAmount());
        return r;
    }

    private BigDecimal validateCharges(CheckOutRequest request) {
        if (request.minibar() == null || request.minibar().signum() < 0
                || request.damages() == null || request.damages().signum() < 0
                || request.lateFee() == null || request.lateFee().signum() < 0)
            throw new IllegalArgumentException("Charges cannot be negative");
        return request.minibar().add(request.damages()).add(request.lateFee());
    }

    private void settleBalance(Reservation r, CheckOutRequest request, String actor) {
        BigDecimal balance = r.getTotalAmount().subtract(r.getPaidAmount());
        if (balance.signum() > 0)
            paymentService.recordPaymentInternal(r, balance, request.paymentMethod(), request.paymentReference(), actor);
    }

    private void applyLoyalty(Guest guest, BigDecimal total) {
        guest.setStays(guest.getStays() + 1);
        guest.setLoyaltyPoints(guest.getLoyaltyPoints() + total.intValue() / 10);
    }

    public Reservation cancelReservation(Long id, CancellationRequest request, String actor) {

        Reservation r = getReservation(id);
        if (r.getStatus() == ReservationStatus.CHECKED_IN || r.getStatus() == ReservationStatus.CHECKED_OUT)
            throw new IllegalStateException("Checked-in or completed stay cannot be cancelled");
        if (r.getStatus() == ReservationStatus.CANCELLED)
            throw new IllegalStateException("Reservation is already cancelled");
        if (request.reason() == null || request.reason().trim().length() < 5)
            throw new IllegalArgumentException("Cancellation reason must have at least 5 characters");

        BigDecimal fee = BigDecimal.ZERO;
        long days = Duration.between(LocalDate.now().atStartOfDay(), r.getCheckInDate().atStartOfDay()).toDays();
        if (!request.waiveFee()) {
            if (days < 1)
                fee = r.getTotalAmount();
            else if (days < 3)
                fee = r.getTotalAmount().multiply(new BigDecimal("0.50"));
            else if (days < 7)
                fee = r.getRoomAmount().divide(
                        new BigDecimal(
                                Math.max(1,
                                        Duration.between(r.getCheckInDate().atStartOfDay(),
                                                r.getCheckOutDate().atStartOfDay()).toDays())),
                        2, RoundingMode.HALF_UP);
        }

        BigDecimal refundAmount = r.getPaidAmount().subtract(fee).max(BigDecimal.ZERO);
        if (request.refund() && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            paymentService.recordRefund(r, refundAmount);
            r.setPaidAmount(r.getPaidAmount().subtract(refundAmount));
            r.setPaymentStatus(PaymentStatus.REFUNDED);
        }

        r.setStatus(ReservationStatus.CANCELLED);
        r.setUpdatedAt(LocalDateTime.now());
        reservations.save(r);
        eventService.log("RESERVATION", id, "CANCELLED", actor,
                "reason=" + request.reason().trim() + ", fee=" + fee + ", refund=" + refundAmount, LocalDateTime.now());
        if (request.notifyGuest())
            notificationService.addToOutbox("TO=" + r.getGuest().getEmail() + "|SUBJECT=Reservation cancelled|BODY=Cancellation fee EUR "
                    + fee + ", refund EUR " + refundAmount);
        return r;
    }

    public Reservation createReservation(Long guestId, ReservationRequest request, BigDecimal deposit,
                                         String paymentMethod, String actor, boolean sendConfirmation) {

        List<String> errors = new ArrayList<>();

        if (guestId == null)
            errors.add("Guest is required");
        if (request.roomId() == null)
            errors.add("Room is required");

        if (request.checkIn() == null)
            errors.add("Check-in date is required");
        if (request.checkOut() == null)
            errors.add("Check-out date is required");

        if (request.checkIn() != null && request.checkOut() != null && !request.checkOut().isAfter(request.checkIn()))
            errors.add("Check-out must be after check-in");

        if (request.checkIn() != null && request.checkIn().isBefore(LocalDate.now()))
            errors.add("Check-in cannot be in the past");

        if (request.adults() < 1)
            errors.add("At least one adult is required");
        if (request.children() < 0)
            errors.add("Children cannot be negative");

        if (request.specialRequests() != null && request.specialRequests().length() > 1000)
            errors.add("Special requests must not exceed 1000 characters");

        if (request.source() == null || !List.of("DIRECT", "PHONE", "BOOKING_SITE", "AGENCY").contains(request.source()))
            errors.add("A valid source is required");

        if (!errors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", errors));

        Guest guest = guests.findById(guestId).orElseThrow(() -> new IllegalArgumentException("Guest not found"));
        Room room = rooms.findById(request.roomId()).orElseThrow(() -> new IllegalArgumentException("Room not found"));

        if (!room.isActive())
            throw new IllegalStateException("Inactive room cannot be reserved");
        if (request.adults() + request.children() > room.getCapacity())
            throw new IllegalArgumentException("Guest count exceeds room capacity");

        if (!reservations.overlapping(request.roomId(), request.checkIn(), request.checkOut()).isEmpty())
            throw new IllegalStateException("Room is not available for these dates");

        PriceBreakdown price = pricingService.calculate(room, new QuoteRequest(request.checkIn(), request.checkOut(),
                request.adults(), request.children(), request.breakfast(), request.parking(),
                request.airportTransfer(), request.promoCode(), guest.isVip()));
        BigDecimal total = price.total();

        LocalDateTime now = LocalDateTime.now();
        Reservation r = new Reservation();
        r.setCode("RSV-" + now.format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + "-" + (reservations.count() + 1));
        r.setGuest(guest);
        r.setRoom(room);
        r.setCheckInDate(request.checkIn());
        r.setCheckOutDate(request.checkOut());
        r.setAdults(request.adults());
        r.setChildren(request.children());
        r.setBreakfast(request.breakfast());
        r.setParking(request.parking());
        r.setAirportTransfer(request.airportTransfer());
        r.setSpecialRequests(clean(request.specialRequests()));
        r.setSource(request.source());
        r.setRoomAmount(price.roomAmount());
        r.setExtrasAmount(price.extrasAmount());
        r.setDiscountAmount(price.discountAmount());
        r.setTotalAmount(total);
        r.setPaidAmount(BigDecimal.ZERO);
        r.setPaymentStatus(PaymentStatus.UNPAID);
        r.setStatus(deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0 ? ReservationStatus.CONFIRMED
                : ReservationStatus.PENDING);
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        r = reservations.save(r);

        if (deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0)
            paymentService.recordPaymentInternal(r, deposit, paymentMethod, "DEPOSIT-" + r.getCode(), actor);

        eventService.log("RESERVATION", r.getId(), "CREATED", actor,
                "room=" + room.getNumber() + ", total=" + total, now);

        if (sendConfirmation)
            notificationService.addToOutbox("TO=" + guest.getEmail() + "|SUBJECT=Reservation " + r.getCode() + "|BODY=Stay "
                    + request.checkIn() + " to " + request.checkOut() + ", total EUR " + total);

        return r;
    }

    public Reservation updateReservation(Long id, ReservationRequest request, String actor, boolean notifyGuest) {

        Reservation r = getReservation(id);
        List<String> errors = new ArrayList<>();

        if (request.roomId() == null)
            errors.add("Room is required");
        if (request.checkIn() == null)
            errors.add("Check-in date is required");
        if (request.checkOut() == null)
            errors.add("Check-out date is required");

        if (request.checkIn() != null && request.checkOut() != null && !request.checkOut().isAfter(request.checkIn()))
            errors.add("Check-out must be after check-in");
        if (request.checkIn() != null && request.checkIn().isBefore(LocalDate.now()))
            errors.add("Check-in cannot be in the past");

        if (request.adults() < 1)
            errors.add("At least one adult is required");
        if (request.children() < 0)
            errors.add("Children cannot be negative");
        if (request.specialRequests() != null && request.specialRequests().length() > 1000)
            errors.add("Special requests must not exceed 1000 characters");
        if (request.source() == null || !List.of("DIRECT", "PHONE", "BOOKING_SITE", "AGENCY").contains(request.source()))
            errors.add("A valid source is required");

        if (!errors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", errors));
        if (r.getStatus() == ReservationStatus.CHECKED_OUT || r.getStatus() == ReservationStatus.CANCELLED)
            throw new IllegalStateException("Completed or cancelled reservation cannot be edited");

        Room room = rooms.findById(request.roomId()).orElseThrow(() -> new IllegalArgumentException("Room not found"));
        if (!room.isActive())
            throw new IllegalStateException("Inactive room cannot be reserved");
        if (request.adults() + request.children() > room.getCapacity())
            throw new IllegalArgumentException("Guest count exceeds room capacity");

        if (reservations.overlapping(request.roomId(), request.checkIn(), request.checkOut()).stream()
                .anyMatch(x -> !x.getId().equals(id)))
            throw new IllegalStateException("Room is not available for these dates");

        PriceBreakdown price = pricingService.calculate(room, new QuoteRequest(request.checkIn(), request.checkOut(),
                request.adults(), request.children(), request.breakfast(), request.parking(),
                request.airportTransfer(), request.promoCode(), r.getGuest().isVip()));
        BigDecimal total = price.total();

        String changes = "room=" + r.getRoom().getNumber() + "->" + room.getNumber() + ", dates=" + r.getCheckInDate()
                + "/" + r.getCheckOutDate() + "->" + request.checkIn() + "/" + request.checkOut() + ", total="
                + r.getTotalAmount() + "->" + total;

        r.setRoom(room);
        r.setCheckInDate(request.checkIn());
        r.setCheckOutDate(request.checkOut());
        r.setAdults(request.adults());
        r.setChildren(request.children());
        r.setBreakfast(request.breakfast());
        r.setParking(request.parking());
        r.setAirportTransfer(request.airportTransfer());
        r.setSpecialRequests(clean(request.specialRequests()));
        r.setSource(request.source());
        r.setRoomAmount(price.roomAmount());
        r.setExtrasAmount(price.extrasAmount());
        r.setDiscountAmount(price.discountAmount());
        r.setTotalAmount(total);
        r.setUpdatedAt(LocalDateTime.now());
        reservations.save(r);
        eventService.log("RESERVATION", id, "UPDATED", actor, changes, LocalDateTime.now());
        if (notifyGuest)
            notificationService.addToOutbox("TO=" + r.getGuest().getEmail() + "|SUBJECT=Reservation updated|BODY=" + changes);
        return r;
    }
}
