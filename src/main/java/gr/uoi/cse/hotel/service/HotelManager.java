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
    private final RoomService roomService;
    private final GuestService guestService;
    private final PaymentService paymentService;
    private final ReservationService reservationService;

    public HotelManager(RoomRepository r, GuestRepository g, ReservationRepository b, PaymentRepository p,
                        PricingService pricing, EventService eventService, NotificationService notificationService,
                        RoomService roomService, GuestService guestService, PaymentService paymentService, ReservationService reservationService) {
        rooms = r;
        guests = g;
        reservations = b;
        payments = p;
        this.eventService = eventService;
        this.pricing = pricing;
        this.notificationService = notificationService;
        this.roomService = roomService;
        this.guestService = guestService;
        this.paymentService = paymentService;
        this.reservationService = reservationService;
    }

    public List<Reservation> searchReservations(SearchRequest request) {
        return reservationService.searchReservations(request);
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
        return reservationService.createReservation(guestId, request, deposit, paymentMethod, actor, sendConfirmation);
    }

    public Reservation updateReservation(Long id, ReservationRequest request, String actor, boolean notifyGuest) {
        return reservationService.updateReservation(id, request, actor, notifyGuest);
    }

    public Reservation cancelReservation(Long id, CancellationRequest request, String actor) {
        return reservationService.cancelReservation(id, request, actor);
    }

	public Reservation checkIn(Long id, CheckInRequest request, String actor) {
        return reservationService.checkIn(id, request, actor);
	}

    public Reservation checkOut(Long id, CheckOutRequest request, String actor) {
        return reservationService.checkOut(id, request, actor);
	}

	public Payment recordPayment(Long id, PaymentRequest request, String actor) {
		return paymentService.recordPayment(id, request, actor);
	}

	public Guest createGuest(GuestRequest request, String actor, boolean sendWelcome) {

        return guestService.createGuest(request, actor, sendWelcome);
	}

	public Guest updateGuest(Long id, GuestRequest request, String actor, boolean sendNotice) {

        return guestService.updateGuest(id, request, actor, sendNotice);
	}

	public String managementReport(LocalDate from, LocalDate to, boolean includeCancelled, boolean details,
			String format) {
		return reservationService.managementReport(from, to, includeCancelled, details, format);
	}

	public void markRoomClean(Long id, boolean inspected, String employee) {
		roomService.markRoomClean(id, inspected, employee);
	}

	public Reservation getReservation(Long id) {
		return reservationService.getReservation(id);

	}

	public Guest getGuest(Long id) {
		return guestService.getGuest(id);
	}

	public List<Room> allRooms() {
		return roomService.getAllRooms();

	}

	public List<Room> activeRooms() {
		return roomService.getActiveRooms();
	}

	public List<Guest> allGuests() {
		return guestService.allGuests();

	}

	public List<Reservation> allReservations() {
		return reservationService.allReservations();
	}

	public List<Payment> payments(Long id) {
		return paymentService.payments(id);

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
