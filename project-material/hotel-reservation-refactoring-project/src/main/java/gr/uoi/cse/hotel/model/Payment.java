package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payments")
public class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@ManyToOne(optional = false)
	private Reservation reservation;

	private BigDecimal amount;
	private String method;
	private String reference;
	private LocalDateTime paidAt;
	private boolean refund;

	public Payment() {

	}

	public Payment(Reservation r, BigDecimal a, String m, String ref, LocalDateTime at, boolean back) {
		reservation = r;
		amount = a;
		method = m;
		reference = ref;
		paidAt = at;
		refund = back;

	}

	public Long getId() {
		return id;

	}

	public Reservation getReservation() {
		return reservation;

	}

	public BigDecimal getAmount() {
		return amount;

	}

	public String getMethod() {
		return method;

	}

	public String getReference() {
		return reference;

	}

	public LocalDateTime getPaidAt() {
		return paidAt;

	}

	public boolean isRefund() {
		return refund;

	}

}
