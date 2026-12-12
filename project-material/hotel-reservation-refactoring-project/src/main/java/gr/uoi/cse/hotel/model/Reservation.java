package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;

@Entity
@Table(name = "reservations")
public class Reservation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@Column(unique = true)
	private String code;

	@ManyToOne(optional = false)
	private Guest guest;
	@ManyToOne(optional = false)
	private Room room;

	private LocalDate checkInDate;
	private LocalDate checkOutDate;
	private int adults;
	private int children;

	@Enumerated(EnumType.STRING)
	private ReservationStatus status;
	@Enumerated(EnumType.STRING)
	private PaymentStatus paymentStatus;

	private boolean breakfast;
	private boolean parking;
	private boolean airportTransfer;
	private String specialRequests;
	private String source;

	private BigDecimal roomAmount;
	private BigDecimal extrasAmount;
	private BigDecimal discountAmount;
	private BigDecimal totalAmount;
	private BigDecimal paidAmount;

	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	private LocalDateTime actualCheckIn;
	private LocalDateTime actualCheckOut;

	public Reservation() {

	}

	public Long getId() {
		return id;

	}

	public String getCode() {
		return code;

	}

	public void setCode(String v) {
		code = v;

	}

	public Guest getGuest() {
		return guest;

	}

	public void setGuest(Guest v) {
		guest = v;

	}

	public Room getRoom() {
		return room;

	}

	public void setRoom(Room v) {
		room = v;

	}

	public LocalDate getCheckInDate() {
		return checkInDate;

	}

	public void setCheckInDate(LocalDate v) {
		checkInDate = v;

	}

	public LocalDate getCheckOutDate() {
		return checkOutDate;

	}

	public void setCheckOutDate(LocalDate v) {
		checkOutDate = v;

	}

	public int getAdults() {
		return adults;

	}

	public void setAdults(int v) {
		adults = v;

	}

	public int getChildren() {
		return children;

	}

	public void setChildren(int v) {
		children = v;

	}

	public ReservationStatus getStatus() {
		return status;

	}

	public void setStatus(ReservationStatus v) {
		status = v;

	}

	public PaymentStatus getPaymentStatus() {
		return paymentStatus;

	}

	public void setPaymentStatus(PaymentStatus v) {
		paymentStatus = v;

	}

	public boolean isBreakfast() {
		return breakfast;

	}

	public void setBreakfast(boolean v) {
		breakfast = v;

	}

	public boolean isParking() {
		return parking;

	}

	public void setParking(boolean v) {
		parking = v;

	}

	public boolean isAirportTransfer() {
		return airportTransfer;

	}

	public void setAirportTransfer(boolean v) {
		airportTransfer = v;

	}

	public String getSpecialRequests() {
		return specialRequests;

	}

	public void setSpecialRequests(String v) {
		specialRequests = v;

	}

	public String getSource() {
		return source;

	}

	public void setSource(String v) {
		source = v;

	}

	public BigDecimal getRoomAmount() {
		return roomAmount;

	}

	public void setRoomAmount(BigDecimal v) {
		roomAmount = v;

	}

	public BigDecimal getExtrasAmount() {
		return extrasAmount;

	}

	public void setExtrasAmount(BigDecimal v) {
		extrasAmount = v;

	}

	public BigDecimal getDiscountAmount() {
		return discountAmount;

	}

	public void setDiscountAmount(BigDecimal v) {
		discountAmount = v;

	}

	public BigDecimal getTotalAmount() {
		return totalAmount;

	}

	public void setTotalAmount(BigDecimal v) {
		totalAmount = v;

	}

	public BigDecimal getPaidAmount() {
		return paidAmount;

	}

	public void setPaidAmount(BigDecimal v) {
		paidAmount = v;

	}

	public LocalDateTime getCreatedAt() {
		return createdAt;

	}

	public void setCreatedAt(LocalDateTime v) {
		createdAt = v;

	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;

	}

	public void setUpdatedAt(LocalDateTime v) {
		updatedAt = v;

	}

	public LocalDateTime getActualCheckIn() {
		return actualCheckIn;

	}

	public void setActualCheckIn(LocalDateTime v) {
		actualCheckIn = v;

	}

	public LocalDateTime getActualCheckOut() {
		return actualCheckOut;

	}

	public void setActualCheckOut(LocalDateTime v) {
		actualCheckOut = v;

	}

}
