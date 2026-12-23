package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.model.Payment;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.repository.PaymentRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ReservationRepository reservationRepository;
    private final EventService eventService;
    private final NotificationService notificationService;

    public PaymentService(PaymentRepository paymentRepository,
                          ReservationRepository reservationRepository,
                          EventService eventService,
                          NotificationService notificationService) {
        this.paymentRepository = paymentRepository;
        this.reservationRepository = reservationRepository;
        this.eventService = eventService;
        this.notificationService = notificationService;
    }

    public Payment recordPayment(Long id, PaymentRequest request, String actor) {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));

        Payment p = recordPaymentInternal(reservation, request.amount(), request.method(), request.reference(), actor);
        if (request.sendReceipt())
            notificationService.addToOutbox("TO=" + reservation.getGuest().getEmail()
                    + "|SUBJECT=Payment receipt|BODY=Received EUR " + request.amount() + " for " + reservation.getCode());
        return p;
    }

    public Payment recordPaymentInternal(Reservation r, BigDecimal amount, String method, String reference,
                                         String actor) {
        if (amount == null || amount.signum() <= 0)
            throw new IllegalArgumentException("Payment amount must be positive");
        if (method == null || !List.of("CASH", "CARD", "BANK_TRANSFER").contains(method))
            throw new IllegalArgumentException("Invalid payment method");
        if (reference == null || reference.isBlank())
            throw new IllegalArgumentException("Payment reference is required");

        Payment p = paymentRepository.save(new Payment(r, amount, method, reference.trim(), LocalDateTime.now(), false));
        r.setPaidAmount(r.getPaidAmount().add(amount));
        r.setPaymentStatus(r.getPaidAmount().compareTo(r.getTotalAmount()) >= 0 ? PaymentStatus.PAID
                : PaymentStatus.PARTIALLY_PAID);
        if (r.getStatus() == ReservationStatus.PENDING)
            r.setStatus(ReservationStatus.CONFIRMED);
        reservationRepository.save(r);
        eventService.log("PAYMENT", p.getId(), "RECEIVED", actor,
                "reservation=" + r.getCode() + ", amount=" + amount, LocalDateTime.now());
        return p;
    }

    public List<Payment> payments(Long id) {
        return paymentRepository.findByReservationIdOrderByPaidAt(id);
    }

    public void recordRefund(Reservation r, BigDecimal refundAmount) {
        paymentRepository.save(new Payment(r, refundAmount.negate(), "REFUND", "CANCEL-" + r.getCode(),
                LocalDateTime.now(), true));
    }
}