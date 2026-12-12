package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "hotel_events")
public class HotelEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private String entityType;
	private Long entityId;
	private String action;
	private String actor;
	@Column(length = 2000)
	private String details;
	private LocalDateTime occurredAt;

	public HotelEvent() {

	}

	public HotelEvent(String t, Long i, String a, String by, String d, LocalDateTime at) {
		entityType = t;
		entityId = i;
		action = a;
		actor = by;
		details = d;
		occurredAt = at;

	}

	public Long getId() {
		return id;

	}

	public String getEntityType() {
		return entityType;

	}

	public Long getEntityId() {
		return entityId;

	}

	public String getAction() {
		return action;

	}

	public String getActor() {
		return actor;

	}

	public String getDetails() {
		return details;

	}

	public LocalDateTime getOccurredAt() {
		return occurredAt;

	}

}
