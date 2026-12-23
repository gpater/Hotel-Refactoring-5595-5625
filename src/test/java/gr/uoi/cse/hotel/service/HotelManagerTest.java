package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.junit.jupiter.api.*;
import org.mockito.*;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.RoundingMode;


class HotelManagerTest {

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
    void rejectsDepartureBeforeArrival() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> manager.quoteReservation(1L, new QuoteRequest(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 3),
                        1, 0, false, false, false, null, false)));
        assertTrue(e.getMessage().contains("Check-out"));

    }

    @Test
    void rejectsCapacityOverflow() {
        assertThrows(IllegalArgumentException.class,
                () -> manager.quoteReservation(1L, new QuoteRequest(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 6),
                        2, 1, false, false, false, null, false)));

    }

    @Test
    void calculatesTwoOrdinaryWeekNights() {
        BigDecimal result = manager.quoteReservation(1L, new QuoteRequest(LocalDate.of(2027, 2, 1),
                LocalDate.of(2027, 2, 3), 1, 0, false, false, false, null, false));
        assertEquals(new BigDecimal("200.00"), result);

    }

    @Test
    void addsBreakfastPerPersonPerNight() {
        BigDecimal result = manager.quoteReservation(1L, new QuoteRequest(LocalDate.of(2027, 2, 1),
                LocalDate.of(2027, 2, 3), 2, 0, true, false, false, null, false));
        assertEquals(new BigDecimal("248.00"), result);

    }

    @Test
    void appliesVipDiscountToRoomAndExtras() {
        BigDecimal result = manager.quoteReservation(1L, new QuoteRequest(LocalDate.of(2027, 2, 1),
                LocalDate.of(2027, 2, 3), 1, 0, true, false, false, null, true));
        assertEquals(new BigDecimal("201.60"), result);

    }

    @Test
    void includesFridayWeekendSurcharge() {
        BigDecimal result = manager.quoteReservation(1L, new QuoteRequest(LocalDate.of(2027, 2, 5),
                LocalDate.of(2027, 2, 6), 1, 0, false, false, false, null, false));
        assertEquals(new BigDecimal("115.00"), result);

    }

    @Test
    void detectsOverlappingReservation() {
        when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of(new Reservation()));
        assertThrows(IllegalStateException.class,
                () -> manager.createReservation(1L, new ReservationRequest(1L, LocalDate.now().plusDays(5),
                                LocalDate.now().plusDays(7), 1, 0, false, false, false, null, "DIRECT", null),
                        BigDecimal.ZERO, "CARD", "test", false));
    }

    @Test
    void rejectsInvalidDatesBeforeLookingUpRoom() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> manager.quoteReservation(999L, new QuoteRequest(LocalDate.of(2027, 1, 4),
                        LocalDate.of(2027, 1, 3), 1, 0, false, false, false, null, false)));
        assertTrue(e.getMessage().contains("Check-out"));
    }

    @Test
    void createsPendingReservationWithoutDeposit() {
        Reservation result = manager.createReservation(1L, new ReservationRequest(1L,
                LocalDate.now().plusDays(30), LocalDate.now().plusDays(32), 1, 0, false, false, false, "quiet",
                "DIRECT", null), BigDecimal.ZERO, "CARD", "test", true);
        assertEquals(ReservationStatus.PENDING, result.getStatus());
        assertEquals(PaymentStatus.UNPAID, result.getPaymentStatus());
        assertEquals(BigDecimal.ZERO, result.getPaidAmount());
        assertEquals(1, manager.outbox().size());
        verify(events).save(any(HotelEvent.class));
    }

    @Test
    void paymentConfirmsPendingReservation() {
        Reservation r = reservation(ReservationStatus.PENDING, new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));
        manager.recordPayment(5L, new PaymentRequest(new BigDecimal("50"), "CARD", "TX-1", false), "test");
        assertEquals(ReservationStatus.CONFIRMED, r.getStatus());
        assertEquals(PaymentStatus.PARTIALLY_PAID, r.getPaymentStatus());
        assertEquals(new BigDecimal("50"), r.getPaidAmount());

    }

    @Test
    void fullPaymentMarksReservationPaid() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        r.setPaidAmount(new BigDecimal("50"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));
        manager.recordPayment(5L, new PaymentRequest(new BigDecimal("150"), "CASH", "RCPT-1", false), "test");
        assertEquals(PaymentStatus.PAID, r.getPaymentStatus());

    }

    @Test
    void cannotCancelCheckedInStay() {
        Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));
        assertThrows(IllegalStateException.class,
                () ->manager.cancelReservation(5L, new CancellationRequest("changed plans", false, true, false), "test"));

    }

    @Test
    void cancellationRequiresMeaningfulReason() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));
        assertThrows(IllegalArgumentException.class,
                () -> manager.cancelReservation(5L, new CancellationRequest("no", false, true, false), "test"));

    }

    @Test
    void checkoutAddsChargesAndLoyaltyPoints() {
        Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
        r.setPaidAmount(new BigDecimal("200"));
        r.setPaymentStatus(PaymentStatus.PAID);
        when(reservations.findById(5L)).thenReturn(Optional.of(r));
        manager.checkOut(5L, new CheckOutRequest(new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"), "CARD", "OUT-1", false), "test");
        assertEquals(new BigDecimal("215"), r.getTotalAmount());
        assertEquals(ReservationStatus.CHECKED_OUT, r.getStatus());
        assertEquals(1, guest.getStays());
        assertEquals(21, guest.getLoyaltyPoints());

    }

    @Test
    void reportRejectsReversedPeriod() {
        assertThrows(IllegalArgumentException.class, () -> manager.managementReport(LocalDate.of(2027, 2, 2),
                LocalDate.of(2027, 2, 1), false, true, "TEXT"));

    }

    @Test
    void vipGuestGetsSameDiscountOnCreatedReservation() {
        LocalDate checkIn = LocalDate.now().plusDays(30);
        LocalDate checkOut = checkIn.plusDays(2);

        Reservation standard = manager.createReservation(1L,
                new ReservationRequest(1L, checkIn, checkOut, 1, 0, false, false, false, null, "DIRECT", null),
                BigDecimal.ZERO, "CARD", "test", false);

        guest.setVip(true);
        Reservation vip = manager.createReservation(1L,
                new ReservationRequest(1L, checkIn, checkOut, 1, 0, false, false, false, null, "DIRECT", null),
                BigDecimal.ZERO, "CARD", "test", false);

        assertEquals(standard.getRoomAmount(), vip.getRoomAmount());
        assertEquals(standard.getRoomAmount().multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP),
                vip.getDiscountAmount());
        assertEquals(standard.getTotalAmount().subtract(vip.getDiscountAmount()), vip.getTotalAmount());
    }

    @Test
    void updateReservationKeepsRoomExtrasAndTotal() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        when(reservations.findById(7L)).thenReturn(Optional.of(r));

        manager.updateReservation(7L, new ReservationRequest(1L, LocalDate.of(2027, 2, 1),
                LocalDate.of(2027, 2, 3), 1, 0, true, false, false, null, "DIRECT", null), "test", false);

        assertEquals(0, new BigDecimal("200").compareTo(r.getRoomAmount()));
        assertEquals(0, new BigDecimal("24").compareTo(r.getExtrasAmount()));
        assertEquals(new BigDecimal("224.00"), r.getTotalAmount());
    }

    @Test
    void updateReservationAppliesVipDiscountFromGuest() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        guest.setVip(true);
        when(reservations.findById(7L)).thenReturn(Optional.of(r));

        manager.updateReservation(7L, new ReservationRequest(1L, LocalDate.of(2027, 2, 1),
                LocalDate.of(2027, 2, 3), 1, 0, true, false, false, null, "DIRECT", null), "test", false);

        assertEquals(new BigDecimal("201.60"), r.getTotalAmount());
    }


    @Test
    void checkInRecordsGuestsAndAuditEvent() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        r.setCheckInDate(LocalDate.now());
        r.setCheckOutDate(LocalDate.now().plusDays(2));
        r.getRoom().setClean(true);
        when(reservations.findById(7L)).thenReturn(Optional.of(r));

        manager.checkIn(7L, new CheckInRequest(1, 0, "AB123456", true, "late arrival", false), "reception");

        assertEquals(ReservationStatus.CHECKED_IN, r.getStatus());
        assertEquals("AB123456", guest.getDocumentNumber());
        assertFalse(r.getRoom().isClean());
        verify(events).save(any(HotelEvent.class));
    }

    @Test
    void checkOutRecordsBalancePaymentAndAuditEvent() {
        Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
        r.setPaidAmount(new BigDecimal("150"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.checkOut(5L, new CheckOutRequest(new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"), "CARD", "OUT-1", false), "test");

        assertEquals(new BigDecimal("215"), r.getTotalAmount());
        assertEquals(ReservationStatus.CHECKED_OUT, r.getStatus());
        verify(payments).save(any(Payment.class));
        verify(events, times(2)).save(any(HotelEvent.class));
    }

    @Test
    void checkOutWithoutBalanceSkipsPaymentAndRecordsOneEvent() {
        Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
        r.setPaidAmount(new BigDecimal("215"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.checkOut(5L, new CheckOutRequest(new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"), "CARD", "OUT-1", false), "test");
        verify(payments, never()).save(any(Payment.class));
        verify(events, times(1)).save(any(HotelEvent.class));
    }

    @Test
    void paymentRecordsReceivedEventWithAmountAndReservationCode() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.recordPayment(5L, new PaymentRequest(new BigDecimal("50"), "CARD", "TX-1", false), "test");

        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        HotelEvent event = captor.getValue();
        assertEquals("PAYMENT", event.getEntityType());
        assertEquals("RECEIVED", event.getAction());
        assertEquals("test", event.getActor());
        assertTrue(event.getDetails().contains("reservation=RSV-X"));
        assertTrue(event.getDetails().contains("amount=50"));
    }

    @Test
    void createGuestRecordsCreatedEventWithNormalizedEmail() {
        manager.createGuest(new GuestRequest("Anna", "Papa", "Anna@Example.com", "6900000001", "Greece",
                "AB999999", true), "reception", false);

        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        HotelEvent event = captor.getValue();
        assertEquals("GUEST", event.getEntityType());
        assertEquals("CREATED", event.getAction());
        assertEquals("reception", event.getActor());
        assertEquals("email=anna@example.com, vip=true", event.getDetails());
    }

    @Test
    void updateGuestRecordsUpdatedEventWithOldAndNewEmail() {
        manager.updateGuest(1L, new GuestRequest("Maria", "Doe", "maria.doe@example.com", "6900000000", "Greece",
                "AA123", false), "reception", false);

        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        HotelEvent event = captor.getValue();
        assertEquals("GUEST", event.getEntityType());
        assertEquals("UPDATED", event.getAction());
        assertEquals("reception", event.getActor());
        assertEquals("maria@example.com->maria.doe@example.com", event.getDetails());
    }

    @Test
    void updateGuestKeepsOwnEmailWithoutDuplicateError() {
        manager.updateGuest(1L, new GuestRequest("Maria", "Doe", "maria@example.com", "6900000000", "Greece",
                "AA123", false), "reception", false);

        assertEquals("maria@example.com", guest.getEmail());
    }

    @Test
    void updateGuestRejectsEmailOfAnotherGuest() {
        Guest other = new Guest("Anna", "Papa", "anna@example.com", "6900000001", "Greece", "AB999999");
        ReflectionTestUtils.setField(other, "id", 2L);
        when(guests.findByEmailIgnoreCase("anna@example.com")).thenReturn(Optional.of(other));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> manager.updateGuest(1L, new GuestRequest("Maria", "Doe", "anna@example.com", "6900000000",
                        "Greece", "AA123", false), "reception", false));
        assertTrue(e.getMessage().contains("Email already registered"));
    }

    @Test
    void updateGuestRejectsShortFirstName() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> manager.updateGuest(1L, new GuestRequest("M", "Doe", "maria@example.com", "6900000000",
                        "Greece", "AA123", false), "reception", false));
        assertTrue(e.getMessage().contains("First name must contain at least 2 characters"));
    }

    @Test
    void updateGuestRejectsInvalidEmail() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> manager.updateGuest(1L, new GuestRequest("Maria", "Doe", "maria.example.com", "6900000000",
                        "Greece", "AA123", false), "reception", false));
        assertTrue(e.getMessage().contains("Valid email is required"));
    }

    @Test
    void updateGuestRecordsEventWithOldAndNewEmailAndSendsNotice() {
        manager.updateGuest(1L, new GuestRequest("Maria", "Doe", "maria.doe@example.com", "6900000000", "Greece",
                "AA123", false), "reception", true);

        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        assertEquals("GUEST", captor.getValue().getEntityType());
        assertEquals("UPDATED", captor.getValue().getAction());
        assertEquals("maria@example.com->maria.doe@example.com", captor.getValue().getDetails());
        assertEquals(List.of("TO=maria.doe@example.com|SUBJECT=Profile updated|BODY=Your guest profile was updated"),
                manager.outbox());
    }

    @Test
    void cancellationWithinOneDayChargesFullTotal() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        r.setCheckInDate(LocalDate.now());
        r.setCheckOutDate(LocalDate.now().plusDays(2));
        r.setPaidAmount(new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.cancelReservation(5L, new CancellationRequest("changed plans", false, true, false), "test");

        assertEquals(ReservationStatus.CANCELLED, r.getStatus());
        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        assertTrue(captor.getValue().getDetails().contains("fee=200"));
    }

    @Test
    void cancellationWithinTwoDaysChargesHalfTotal() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        r.setCheckInDate(LocalDate.now().plusDays(2));
        r.setCheckOutDate(LocalDate.now().plusDays(4));
        r.setPaidAmount(new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.cancelReservation(5L, new CancellationRequest("changed plans", false, true, false), "test");

        assertEquals(ReservationStatus.CANCELLED, r.getStatus());
        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        assertTrue(captor.getValue().getDetails().contains("fee=100"));
    }

    @Test
    void cancellationWithinSixDaysChargesOneNight() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        r.setCheckInDate(LocalDate.now().plusDays(5));
        r.setCheckOutDate(LocalDate.now().plusDays(9));
        r.setPaidAmount(new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.cancelReservation(5L, new CancellationRequest("changed plans", false, true, false), "test");

        assertEquals(ReservationStatus.CANCELLED, r.getStatus());
        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        assertTrue(captor.getValue().getDetails().contains("fee=50.00"));
    }

    @Test
    void cancellationAfterSevenDaysIsFreeAndRefundsPaidAmount() {
        Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        r.setCheckInDate(LocalDate.now().plusDays(7));
        r.setCheckOutDate(LocalDate.now().plusDays(9));
        r.setPaidAmount(new BigDecimal("200"));
        when(reservations.findById(5L)).thenReturn(Optional.of(r));

        manager.cancelReservation(5L, new CancellationRequest("changed plans", false, true, false), "test");

        assertEquals(ReservationStatus.CANCELLED, r.getStatus());
        verify(payments).save(any(Payment.class));
        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        assertTrue(captor.getValue().getDetails().contains("fee=0"));
    }


    @Test
    void searchUnpaidOnlyExcludesPaidAndCancelledReservations() {
        Reservation unpaid = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        Reservation paid = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        paid.setPaymentStatus(PaymentStatus.PAID);
        Reservation cancelled = reservation(ReservationStatus.CANCELLED, new BigDecimal("200"));
        when(reservations.findAllByOrderByCheckInDateDesc()).thenReturn(List.of(unpaid, paid, cancelled));

        List<Reservation> result = manager.searchReservations(
                new SearchRequest(null, "ALL", null, null, "ALL", true));

        assertEquals(List.of(unpaid), result);
    }

    @Test
    void searchByStatusReturnsOnlyRequestedStatus() {
        Reservation confirmed = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
        Reservation pending = reservation(ReservationStatus.PENDING, new BigDecimal("200"));
        when(reservations.findAllByOrderByCheckInDateDesc()).thenReturn(List.of(confirmed, pending));

        List<Reservation> result = manager.searchReservations(
                new SearchRequest(null, "PENDING", null, null, "ALL", false));

        assertEquals(List.of(pending), result);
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