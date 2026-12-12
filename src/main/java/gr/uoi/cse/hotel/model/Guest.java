package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;

@Entity
@Table(name = "guests")
public class Guest {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String firstName;
	private String lastName;
	@Column(unique = true)
	private String email;
	private String phone;
	private String country;

	private String documentNumber;
	private boolean vip;
	private int stays;
	private int loyaltyPoints;

	public Guest() {

	}

	public Guest(String f, String l, String e, String p, String c, String d) {
		firstName = f;
		lastName = l;
		email = e;
		phone = p;
		country = c;
		documentNumber = d;

	}

	public Long getId() {
		return id;

	}

	public String getFirstName() {
		return firstName;

	}

	public void setFirstName(String v) {
		firstName = v;

	}

	public String getLastName() {
		return lastName;

	}

	public void setLastName(String v) {
		lastName = v;

	}

	public String getEmail() {
		return email;

	}

	public void setEmail(String v) {
		email = v;

	}

	public String getPhone() {
		return phone;

	}

	public void setPhone(String v) {
		phone = v;

	}

	public String getCountry() {
		return country;

	}

	public void setCountry(String v) {
		country = v;

	}

	public String getDocumentNumber() {
		return documentNumber;

	}

	public void setDocumentNumber(String v) {
		documentNumber = v;

	}

	public boolean isVip() {
		return vip;

	}

	public void setVip(boolean v) {
		vip = v;

	}

	public int getStays() {
		return stays;

	}

	public void setStays(int v) {
		stays = v;

	}

	public int getLoyaltyPoints() {
		return loyaltyPoints;

	}

	public void setLoyaltyPoints(int v) {
		loyaltyPoints = v;

	}

	public String getFullName() {
		return firstName + " " + lastName;

	}

}
