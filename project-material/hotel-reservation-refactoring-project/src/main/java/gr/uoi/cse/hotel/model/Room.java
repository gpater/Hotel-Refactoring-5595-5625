package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "rooms")
public class Room {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(unique = true, nullable = false)
	private String number;

	@Enumerated(EnumType.STRING)
	private RoomType type;

	private int capacity;
	private BigDecimal basePrice;
	private boolean active = true;
	private boolean clean = true;

	public Room() {

	}

	public Room(String n, RoomType t, int c, BigDecimal p) {
		number = n;
		type = t;
		capacity = c;
		basePrice = p;

	}

	public Long getId() {
		return id;

	}

	public String getNumber() {
		return number;

	}

	public void setNumber(String v) {
		number = v;

	}

	public RoomType getType() {
		return type;

	}

	public void setType(RoomType v) {
		type = v;

	}

	public int getCapacity() {
		return capacity;

	}

	public void setCapacity(int v) {
		capacity = v;

	}

	public BigDecimal getBasePrice() {
		return basePrice;

	}

	public void setBasePrice(BigDecimal v) {
		basePrice = v;

	}

	public boolean isActive() {
		return active;

	}

	public void setActive(boolean v) {
		active = v;

	}

	public boolean isClean() {
		return clean;

	}

	public void setClean(boolean v) {
		clean = v;

	}

}
