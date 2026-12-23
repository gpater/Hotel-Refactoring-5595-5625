package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.repository.GuestRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class GuestService {

    private final GuestRepository guests;
    private final EventService events;
    private final NotificationService notifications;

    public GuestService(GuestRepository guests, EventService events, NotificationService notifications) {
        this.guests = guests;
        this.events = events;
        this.notifications = notifications;
    }

    public Guest createGuest(GuestRequest request, String actor, boolean sendWelcome) {

        Guest guest = new Guest(clean(request.firstName()), clean(request.lastName()), lower(request.email()),
                clean(request.phone()), clean(request.country()), clean(request.documentNumber()));

        List<String> errors = validate(guest, null);
        if (!errors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", errors));

        guest.setVip(request.vip());
        guest = guests.save(guest);
        events.log("GUEST", guest.getId(), "CREATED", actor, "email=" + guest.getEmail() + ", vip=" + request.vip(),
                LocalDateTime.now());
        if (sendWelcome)
            notifications.addToOutbox("TO=" + guest.getEmail() + "|SUBJECT=Welcome|BODY=Welcome " + guest.getFirstName());
        return guest;
    }

    public Guest updateGuest(Long id, GuestRequest request, String actor, boolean sendNotice) {

        Guest guest = guests.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));
        String oldEmail = guest.getEmail();

        Guest changed = new Guest(clean(request.firstName()), clean(request.lastName()), lower(request.email()), clean(request.phone()), clean(request.country()),
                clean(request.documentNumber()));

        List<String> errors = validate(changed, id);
        if (!errors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", errors));

        guest.setFirstName(changed.getFirstName());
        guest.setLastName(changed.getLastName());
        guest.setEmail(changed.getEmail());
        guest.setPhone(changed.getPhone());
        guest.setCountry(changed.getCountry());
        guest.setDocumentNumber(changed.getDocumentNumber());
        guest.setVip(request.vip());
        guests.save(guest);

        events.log("GUEST", id, "UPDATED", actor, oldEmail + "->" + guest.getEmail(), LocalDateTime.now());
        if (sendNotice)
            notifications.addToOutbox("TO=" + guest.getEmail() + "|SUBJECT=Profile updated|BODY=Your guest profile was updated");
        return guest;
    }

    public List<String> validate(Guest guest, Long excludeId) {
        List<String> errors = new ArrayList<>();
        if (guest.getFirstName() == null || guest.getFirstName().length() < 2)
            errors.add("First name must contain at least 2 characters");
        if (guest.getLastName() == null || guest.getLastName().length() < 2)
            errors.add("Last name must contain at least 2 characters");
        if (guest.getEmail() == null || !guest.getEmail().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
            errors.add("Valid email is required");
        if (guest.getEmail() != null) {
            Optional<Guest> existing = guests.findByEmailIgnoreCase(guest.getEmail());
            if (existing.isPresent() && (excludeId == null || !Objects.equals(existing.get().getId(), excludeId)))
                errors.add("Email already registered");
        }
        if (guest.getPhone() != null && !guest.getPhone().matches("[+0-9 ()-]{7,25}"))
            errors.add("Invalid phone");
        if (guest.getCountry() == null)
            errors.add("Country is required");
        return errors;
    }

    private String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private String lower(String s) {
        String c = clean(s);
        return c == null ? null : c.toLowerCase();
    }

    public Guest getGuest(Long id) {
        return guests.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));
    }

    public List<Guest> allGuests() {
        return guests.findAllByOrderByLastNameAscFirstNameAsc();
    }
}