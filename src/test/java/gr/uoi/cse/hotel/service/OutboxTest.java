package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.junit.jupiter.api.*;
import org.mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OutboxTest {

    RoomRepository rooms = mock(RoomRepository.class);
    GuestRepository guests = mock(GuestRepository.class);
    ReservationRepository reservations = mock(ReservationRepository.class);
    PaymentRepository payments = mock(PaymentRepository.class);
    EventRepository events = mock(EventRepository.class);
    HotelManager manager;

    Room room;
    Guest guest;

    @BeforeEach
    void setup() {
        EventService eventService = new EventService(events);
        NotificationService notificationService = new NotificationService();
        PricingService pricingService = new PricingService();
        RoomService roomService = new RoomService(eventService, rooms);
        GuestService guestService = new GuestService(guests, eventService, notificationService);
        PaymentService paymentService = new PaymentService(payments, reservations, eventService, notificationService);
        ReservationService reservationService = new ReservationService(reservations, eventService, guests,
                rooms, paymentService, notificationService, pricingService);

        manager = new HotelManager(rooms, guests, reservations, payments, pricingService, eventService,
                notificationService, roomService, guestService, paymentService, reservationService);

        room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
        guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");
        when(rooms.findById(1L)).thenReturn(Optional.of(room));
        when(guests.findById(1L)).thenReturn(Optional.of(guest));
        when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of());
        when(reservations.save(any())).thenAnswer(x -> x.getArgument(0));
        when(guests.save(any())).thenAnswer(x -> x.getArgument(0));
        when(payments.save(any())).thenAnswer(x -> x.getArgument(0));
    }

    @Test
    void reservationConfirmationIsQueuedWhenRequested() {
        manager.createReservation(1L, new ReservationRequest(1L, LocalDate.now().plusDays(30),
                        LocalDate.now().plusDays(32), 1, 0, false, false, false, null, "DIRECT", null),
                BigDecimal.ZERO, "CARD", "test", true);

        List<String> messages = manager.outbox();
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).startsWith("TO=maria@example.com|SUBJECT=Reservation RSV-"));
        assertTrue(messages.get(0).contains("|BODY=Stay "));
        assertTrue(messages.get(0).contains(" total EUR "));
    }

    @Test
    void reservationConfirmationIsNotQueuedWhenNotRequested() {
        manager.createReservation(1L, new ReservationRequest(1L, LocalDate.now().plusDays(30),
                        LocalDate.now().plusDays(32), 1, 0, false, false, false, null, "DIRECT", null),
                BigDecimal.ZERO, "CARD", "test", false);

        assertTrue(manager.outbox().isEmpty());
    }

    @Test
    void welcomeMessageIsQueuedOnCheckIn() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        r.setCheckInDate(LocalDate.now());
        r.setCheckOutDate(LocalDate.now().plusDays(2));
        r.getRoom().setClean(true);
        when(reservations.findById(7L)).thenReturn(Optional.of(r));

        manager.checkIn(7L, new CheckInRequest(1, 0, "AB123456", true, null, true), "reception");

        assertEquals(List.of("TO=maria@example.com|SUBJECT=Welcome|BODY=Welcome to our hotel. Room 102"),
                manager.outbox());
    }

    @Test
    void invoiceIsQueuedOnCheckOutWhenRequested() {
        Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
        r.setPaidAmount(new BigDecimal("215"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.checkOut(5L, new CheckOutRequest(new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"),
                "CARD", "OUT-1", true), "test");

        List<String> messages = manager.outbox();
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).startsWith("TO=maria@example.com|SUBJECT=Invoice RSV-X|BODY=Total EUR 215"));
        assertTrue(messages.get(0).contains(", paid EUR 215"));
    }

    @Test
    void paymentReceiptIsQueuedWhenRequested() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.recordPayment(5L, new PaymentRequest(new BigDecimal("50"), "CARD", "TX-3", true), "test");

        assertEquals(List.of("TO=maria@example.com|SUBJECT=Payment receipt|BODY=Received EUR 50 for RSV-X"),
                manager.outbox());
    }

    @Test
    void cancellationNoticeIsQueuedWhenRequested() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        r.setCheckInDate(LocalDate.now().plusDays(7));
        r.setCheckOutDate(LocalDate.now().plusDays(9));
        r.setPaidAmount(new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.cancelReservation(5L, new CancellationRequest("changed plans", false, true, true), "test");

        List<String> messages = manager.outbox();
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).startsWith("TO=maria@example.com|SUBJECT=Reservation cancelled|BODY=Cancellation fee EUR 0, refund EUR 200"));
    }

    @Test
    void guestWelcomeIsQueuedOnCreation() {
        manager.createGuest(new GuestRequest("Anna", "Papa", "anna@example.com", "6900000001", "Greece",
                "AB999999", false), "reception", true);

        assertEquals(List.of("TO=anna@example.com|SUBJECT=Welcome|BODY=Welcome Anna"), manager.outbox());
    }

    @Test
    void profileUpdateIsQueuedWhenRequested() {
        manager.updateGuest(1L, new GuestRequest("Maria", "Doe", "maria@example.com", "6900000000", "Greece",
                "AA123", false), "reception", true);

        assertEquals(List.of("TO=maria@example.com|SUBJECT=Profile updated|BODY=Your guest profile was updated"),
                manager.outbox());
    }

    @Test
    void reservationUpdateNoticeIsQueuedWhenRequested() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        when(reservations.findById(7L)).thenReturn(Optional.of(r));

        manager.updateReservation(7L, new ReservationRequest(1L, LocalDate.of(2027, 2, 1),
                LocalDate.of(2027, 2, 3), 1, 0, false, false, false, null, "DIRECT", null), "test", true);

        List<String> messages = manager.outbox();
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).startsWith("TO=maria@example.com|SUBJECT=Reservation updated|BODY=room=102->102"));
    }

    @Test
    void clearOutboxRemovesQueuedMessages() {
        manager.createGuest(new GuestRequest("Anna", "Papa", "anna@example.com", "6900000001", "Greece",
                "AB999999", false), "reception", true);
        assertEquals(1, manager.outbox().size());

        manager.clearOutbox();

        assertTrue(manager.outbox().isEmpty());
    }

    private Reservation reservation(ReservationStatus status, BigDecimal total) {
        Reservation r = new Reservation();
        r.setGuest(guest);
        r.setRoom(room);
        r.setCode("RSV-X");
        r.setStatus(status);
        r.setPaymentStatus(PaymentStatus.UNPAID);
        r.setPaidAmount(BigDecimal.ZERO);
        r.setTotalAmount(total);
        r.setRoomAmount(total);
        r.setCheckInDate(LocalDate.now().plusDays(10));
        r.setCheckOutDate(LocalDate.now().plusDays(12));
        return r;
    }
}