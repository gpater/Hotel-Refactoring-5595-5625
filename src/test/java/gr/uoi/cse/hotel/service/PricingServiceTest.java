package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.model.RoomType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class PricingServiceTest {

    private final PricingService pricing = new PricingService();
    private final Room room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));

    @Test
    void calculatesTwoOrdinaryWeekNights() {
        QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
                1, 0, false, false, false, null, false);

        assertEquals(new BigDecimal("200.00"), pricing.quote(room, request));
    }

    @Test
    void addsBreakfastPerPersonPerNight() {
        QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
                2, 0, true, false, false, null, false);

        assertEquals(new BigDecimal("248.00"), pricing.quote(room, request));
    }

    @Test
    void appliesVipDiscountToRoomAndExtras() {
        QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
                1, 0, true, false, false, null, true);

        assertEquals(new BigDecimal("201.60"), pricing.quote(room, request));
    }

    @Test
    void includesFridayWeekendSurcharge() {
        QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 6),
                1, 0, false, false, false, null, false);

        assertEquals(new BigDecimal("115.00"), pricing.quote(room, request));
    }

    @Test
    void rejectsDepartureBeforeArrival() {
        QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 3),
                1, 0, false, false, false, null, false);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> pricing.quote(room, request));
        assertTrue(e.getMessage().contains("Check-out"));
    }

    @Test
    void rejectsCapacityOverflow() {
        QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 6),
                2, 1, false, false, false, null, false);

        assertThrows(IllegalArgumentException.class, () -> pricing.quote(room, request));
    }
}