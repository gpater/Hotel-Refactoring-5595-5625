package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.Room;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.math.RoundingMode;

@Service
public class PricingService {

    private static final BigDecimal BREAKFAST_PER_PERSON_PER_NIGHT = new BigDecimal("12");
    private static final BigDecimal PARKING_PER_NIGHT = new BigDecimal("8");
    private static final BigDecimal TRANSFER_FEE = new BigDecimal("45");
    private static final BigDecimal VIP_DISCOUNT_RATE = new BigDecimal("0.10");
    private static final BigDecimal PROMO_DISCOUNT_RATE = new BigDecimal("0.10");
    private static final BigDecimal LONG_STAY_DISCOUNT_RATE = new BigDecimal("0.07");

    public BigDecimal quote(Room room, QuoteRequest request) {
        return calculate(room, request).total();
    }

    public PriceBreakdown calculate(Room room, QuoteRequest request) {
        validate(room, request);

        long nights = ChronoUnit.DAYS.between(request.checkIn(), request.checkOut());
        BigDecimal roomAmount = calculateRoomAmount(room, request.checkIn(), nights);
        BigDecimal extras = calculateExtras(request, nights);

        BigDecimal subtotal = roomAmount.add(extras);
        BigDecimal discount = calculateDiscount(request, roomAmount, subtotal, nights);
        BigDecimal total = subtotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);

        return new PriceBreakdown(roomAmount.setScale(2, RoundingMode.HALF_UP),
                extras.setScale(2, RoundingMode.HALF_UP),
                discount.setScale(2, RoundingMode.HALF_UP),
                total);
    }

    private void validate(Room room, QuoteRequest request) {
        if (request.checkIn() == null || request.checkOut() == null || !request.checkOut().isAfter(request.checkIn()))
            throw new IllegalArgumentException("Check-out must be after check-in");

        if (request.adults() < 1 || request.adults() + request.children() > room.getCapacity())
            throw new IllegalArgumentException("Guest count exceeds room capacity");
    }

    private BigDecimal calculateRoomAmount(Room room, LocalDate checkIn, long nights) {
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < nights; i++) {
            LocalDate day = checkIn.plusDays(i);
            total = total.add(calculateNightRate(room.getBasePrice(), day));
        }
        return total;
    }

    private BigDecimal calculateNightRate(BigDecimal basePrice, LocalDate day) {
        return basePrice
                .multiply(getSeasonMultiplier(day.getMonthValue()))
                .multiply(getWeekendMultiplier(day.getDayOfWeek()));
    }

    private BigDecimal getSeasonMultiplier(int month) {
        if (month == 7 || month == 8)
            return new BigDecimal("1.40");
        if (month == 6 || month == 9)
            return new BigDecimal("1.20");
        return BigDecimal.ONE;
    }

    private BigDecimal getWeekendMultiplier(DayOfWeek dayOfWeek) {
        if (dayOfWeek == DayOfWeek.FRIDAY || dayOfWeek == DayOfWeek.SATURDAY) {
            return new BigDecimal("1.15");
        }
        return BigDecimal.ONE;
    }

    private BigDecimal calculateExtras(QuoteRequest request, long nights) {
        BigDecimal extras = BigDecimal.ZERO;
        if (request.breakfast())
            extras = extras.add(calculateBreakfast(request, nights));
        if (request.parking())
            extras = extras.add(PARKING_PER_NIGHT.multiply(BigDecimal.valueOf(nights)));
        if (request.transfer())
            extras = extras.add(TRANSFER_FEE);
        return extras;
    }

    private BigDecimal calculateDiscount(QuoteRequest request, BigDecimal roomAmount, BigDecimal subtotal, long nights) {
        BigDecimal discount = BigDecimal.ZERO;
        if (request.vip())
            discount = discount.add(subtotal.multiply(VIP_DISCOUNT_RATE));
        if ("SUMMER10".equalsIgnoreCase(request.promoCode()))
            discount = discount.add(roomAmount.multiply(PROMO_DISCOUNT_RATE));
        if (nights >= 7)
            discount = discount.add(roomAmount.multiply(LONG_STAY_DISCOUNT_RATE));
        return discount;
    }

    private BigDecimal calculateBreakfast(QuoteRequest request, long nights) {
        int guests = request.adults() + request.children();
        return BREAKFAST_PER_PERSON_PER_NIGHT
                .multiply(BigDecimal.valueOf(guests))
                .multiply(BigDecimal.valueOf(nights));
    }
}