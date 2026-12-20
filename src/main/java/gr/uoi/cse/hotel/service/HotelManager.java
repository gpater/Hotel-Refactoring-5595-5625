package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/** Intentionally oversized application service for a refactoring exercise. */
@Service
@Transactional
public class HotelManager {

	private final RoomRepository rooms;
	private final GuestRepository guests;
	private final ReservationRepository reservations;
	private final PaymentRepository payments;

    private final PricingService pricing;
    private final EventService eventService;
    private final NotificationService notificationService;

    public HotelManager(RoomRepository r, GuestRepository g, ReservationRepository b, PaymentRepository p,
                        PricingService pricing, EventService eventService, NotificationService notificationService) {
        rooms = r;
        guests = g;
        reservations = b;
        payments = p;
        this.eventService = eventService;
        this.pricing = pricing;
        this.notificationService = notificationService;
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

    public BigDecimal quoteReservation(Long roomId, QuoteRequest request) {
        if (roomId == null)
            throw new IllegalArgumentException("Room is required");

        if (request.checkIn() == null || request.checkOut() == null || !request.checkOut().isAfter(request.checkIn()))
            throw new IllegalArgumentException("Check-out must be after check-in");

        Room room = rooms.findById(roomId).orElseThrow(() -> new IllegalArgumentException("Room not found"));
        return pricing.quote(room, request);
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

        PriceBreakdown price = pricing.calculate(room, new QuoteRequest(request.checkIn(), request.checkOut(),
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
            recordPaymentInternal(r, deposit, paymentMethod, "DEPOSIT-" + r.getCode(), actor);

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

        PriceBreakdown price = pricing.calculate(room, new QuoteRequest(request.checkIn(), request.checkOut(),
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
            payments.save(new Payment(r, refundAmount.negate(), "REFUND", "CANCEL-" + r.getCode(), LocalDateTime.now(),
                    true));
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

    public Reservation checkOut(Long id, CheckOutRequest request, String actor) {

		Reservation r = getReservation(id);
		if (r.getStatus() != ReservationStatus.CHECKED_IN)
			throw new IllegalStateException("Only checked-in reservations can check out");
		if (request.minibar() == null || request.minibar().signum() < 0 || request.damages() == null || request.damages().signum() < 0 || request.lateFee() == null
				|| request.lateFee().signum() < 0)
			throw new IllegalArgumentException("Charges cannot be negative");
		BigDecimal charges = request.minibar().add(request.damages()).add(request.lateFee());
		r.setTotalAmount(r.getTotalAmount().add(charges));
		BigDecimal balance = r.getTotalAmount().subtract(r.getPaidAmount());
		if (balance.signum() > 0)
			recordPaymentInternal(r, balance, request.paymentMethod(), request.paymentReference(), actor);
		r.setStatus(ReservationStatus.CHECKED_OUT);
		r.setActualCheckOut(LocalDateTime.now());
		r.setUpdatedAt(LocalDateTime.now());
		r.getRoom().setClean(false);
		r.getGuest().setStays(r.getGuest().getStays() + 1);
		r.getGuest().setLoyaltyPoints(r.getGuest().getLoyaltyPoints() + r.getTotalAmount().intValue() / 10);
		reservations.save(r);
		rooms.save(r.getRoom());
		guests.save(r.getGuest());
		eventService.log("RESERVATION", id, "CHECKED_OUT", actor,
				"extra charges=" + charges + ", total=" + r.getTotalAmount(), LocalDateTime.now());
		if (request.emailInvoice())
			notificationService.addToOutbox("TO=" + r.getGuest().getEmail() + "|SUBJECT=Invoice " + r.getCode() + "|BODY=Total EUR "
					+ r.getTotalAmount() + ", paid EUR " + r.getPaidAmount());
		return r;
	}

	public Payment recordPayment(Long id, BigDecimal amount, String method, String reference, String actor,
			boolean sendReceipt) {
		Reservation r = getReservation(id);
		Payment p = recordPaymentInternal(r, amount, method, reference, actor);
		if (sendReceipt)
			notificationService.addToOutbox("TO=" + r.getGuest().getEmail() + "|SUBJECT=Payment receipt|BODY=Received EUR " + amount
					+ " for " + r.getCode());
		return p;

	}

	private Payment recordPaymentInternal(Reservation r, BigDecimal amount, String method, String reference,
			String actor) {
		if (amount == null || amount.signum() <= 0)
			throw new IllegalArgumentException("Payment amount must be positive");
		if (method == null || !List.of("CASH", "CARD", "BANK_TRANSFER").contains(method))
			throw new IllegalArgumentException("Invalid payment method");
		if (reference == null || reference.isBlank())
			throw new IllegalArgumentException("Payment reference is required");
		Payment p = payments.save(new Payment(r, amount, method, reference.trim(), LocalDateTime.now(), false));
		r.setPaidAmount(r.getPaidAmount().add(amount));
		r.setPaymentStatus(r.getPaidAmount().compareTo(r.getTotalAmount()) >= 0 ? PaymentStatus.PAID
				: PaymentStatus.PARTIALLY_PAID);
		if (r.getStatus() == ReservationStatus.PENDING)
			r.setStatus(ReservationStatus.CONFIRMED);
		reservations.save(r);
        eventService.log("PAYMENT", p.getId(), "RECEIVED", actor,
                "reservation=" + r.getCode() + ", amount=" + amount, LocalDateTime.now());
		return p;

	}

	public Guest createGuest(String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendWelcome) {
		List<String> e = new ArrayList<>();
		if (firstName == null || firstName.trim().length() < 2)
			e.add("First name must contain at least 2 characters");
		if (lastName == null || lastName.trim().length() < 2)
			e.add("Last name must contain at least 2 characters");
		if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
			e.add("Valid email is required");
		if (email != null && guests.findByEmailIgnoreCase(email.trim()).isPresent())
			e.add("Email already registered");
		if (phone != null && !phone.isBlank() && !phone.matches("[+0-9 ()-]{7,25}"))
			e.add("Invalid phone");
		if (country == null || country.isBlank())
			e.add("Country is required");
		if (!e.isEmpty())
			throw new IllegalArgumentException(String.join("; ", e));
		Guest g = new Guest(firstName.trim(), lastName.trim(), email.trim().toLowerCase(), clean(phone), country.trim(),
				clean(documentNumber));
		g.setVip(vip);
		g = guests.save(g);
		eventService.log("GUEST", g.getId(), "CREATED", actor, "email=" + g.getEmail() + ", vip=" + vip,
				LocalDateTime.now());
		if (sendWelcome)
			notificationService.addToOutbox("TO=" + g.getEmail() + "|SUBJECT=Welcome|BODY=Welcome " + g.getFirstName());
		return g;

	}

	public Guest updateGuest(Long id, String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendNotice) {
		Guest g = getGuest(id);
		List<String> e = new ArrayList<>();
		if (firstName == null || firstName.trim().length() < 2)
			e.add("First name must contain at least 2 characters");
		if (lastName == null || lastName.trim().length() < 2)
			e.add("Last name must contain at least 2 characters");
		if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
			e.add("Valid email is required");
		Optional<Guest> old = email == null ? Optional.empty() : guests.findByEmailIgnoreCase(email.trim());
		if (old.isPresent() && !old.get().getId().equals(id))
			e.add("Email already registered");
		if (phone != null && !phone.isBlank() && !phone.matches("[+0-9 ()-]{7,25}"))
			e.add("Invalid phone");
		if (country == null || country.isBlank())
			e.add("Country is required");
		if (!e.isEmpty())
			throw new IllegalArgumentException(String.join("; ", e));
		String changes = g.getEmail() + "->" + email;
		g.setFirstName(firstName.trim());
		g.setLastName(lastName.trim());
		g.setEmail(email.trim().toLowerCase());
		g.setPhone(clean(phone));
		g.setCountry(country.trim());
		g.setDocumentNumber(clean(documentNumber));
		g.setVip(vip);
		guests.save(g);
		eventService.log("GUEST", id, "UPDATED", actor, changes, LocalDateTime.now());
		if (sendNotice)
			notificationService.addToOutbox("TO=" + g.getEmail() + "|SUBJECT=Profile updated|BODY=Your guest profile was updated");
		return g;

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

	public void markRoomClean(Long id, boolean inspected, String employee) {
		Room r = rooms.findById(id).orElseThrow(() -> new IllegalArgumentException("Room not found"));
		if (!inspected)
			throw new IllegalArgumentException("Room inspection is required");
		r.setClean(true);
		rooms.save(r);
        eventService.log("ROOM", id, "CLEANED", employee, "room=" + r.getNumber(), LocalDateTime.now());
	}

	public Reservation getReservation(Long id) {
		return reservations.findById(id).orElseThrow(() -> new IllegalArgumentException("Reservation not found"));

	}

	public Guest getGuest(Long id) {
		return guests.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));

	}

	public List<Room> allRooms() {
		return rooms.findAll();

	}

	public List<Room> activeRooms() {
		return rooms.findByActiveTrueOrderByNumber();

	}

	public List<Guest> allGuests() {
		return guests.findAllByOrderByLastNameAscFirstNameAsc();

	}

	public List<Reservation> allReservations() {
		return reservations.findAllByOrderByCheckInDateDesc();

	}

	public List<Payment> payments(Long id) {
		return payments.findByReservationIdOrderByPaidAt(id);

	}

    public List<HotelEvent> events() {
        return eventService.latestEvents();
    }

	public List<String> outbox() {
		return notificationService.getOutbox();

	}

	public void clearOutbox() {
        notificationService.clearOutbox();

	}

	private String clean(String s) {
		return s == null || s.isBlank() ? null : s.trim();

	}

}
