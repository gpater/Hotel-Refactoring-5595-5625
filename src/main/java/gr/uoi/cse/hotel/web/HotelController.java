package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.service.HotelManager;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
public class HotelController {

	private final HotelManager manager;

	public HotelController(HotelManager m) {
		manager = m;

	}

	@GetMapping("/")
	public String dashboard(Model m) {
		m.addAttribute("reservations", manager.allReservations());
		m.addAttribute("rooms", manager.allRooms());
		m.addAttribute("guests", manager.allGuests());
		return "dashboard";

	}

	@GetMapping("/reservations")
	public String reservations(@RequestParam(required = false) String query,
			@RequestParam(defaultValue = "ALL") String status,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "ALL") String source, @RequestParam(defaultValue = "false") boolean unpaidOnly,
			Model m) {
        SearchRequest request = new SearchRequest(query, status, from, to, source, unpaidOnly);
		m.addAttribute("reservations", manager.searchReservations(request));
		m.addAttribute("statuses", ReservationStatus.values());
		return "reservations";

	}

	@GetMapping("/reservations/new")
	public String newReservation(Model m) {
		addReservationChoices(m);
		return "reservation-form";

	}

	@PostMapping("/reservations")
	public String create(@RequestParam Long guestId, @RequestParam Long roomId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut, @RequestParam int adults,
			@RequestParam(defaultValue = "0") int children, @RequestParam(defaultValue = "false") boolean breakfast,
			@RequestParam(defaultValue = "false") boolean parking,
			@RequestParam(defaultValue = "false") boolean airportTransfer,
			@RequestParam(required = false) String specialRequests, @RequestParam String source,
			@RequestParam(required = false) String promoCode, @RequestParam(defaultValue = "0") BigDecimal deposit,
			@RequestParam(defaultValue = "CARD") String paymentMethod,
			@RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean sendConfirmation, RedirectAttributes f) {
		try {
			ReservationRequest request = new ReservationRequest(roomId, checkIn, checkOut, adults,
                    children, breakfast, parking, airportTransfer, specialRequests, source, promoCode);
            Reservation r = manager.createReservation(guestId, request, deposit, paymentMethod, actor,
					sendConfirmation);
			f.addFlashAttribute("message", "Reservation " + r.getCode() + " created");
			return "redirect:/reservations/" + r.getId();

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());
			return "redirect:/reservations/new";

		}

	}

	@GetMapping("/reservations/{id}")
	public String reservation(@PathVariable Long id, Model m) {
		m.addAttribute("reservation", manager.getReservation(id));
		m.addAttribute("payments", manager.payments(id));
		return "reservation-detail";

	}

	@GetMapping("/reservations/{id}/edit")
	public String edit(@PathVariable Long id, Model m) {
		m.addAttribute("reservation", manager.getReservation(id));
		addReservationChoices(m);
		return "reservation-form";

	}

	@PostMapping("/reservations/{id}")
	public String update(@PathVariable Long id, @RequestParam Long roomId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut, @RequestParam int adults,
			@RequestParam(defaultValue = "0") int children, @RequestParam(defaultValue = "false") boolean breakfast,
			@RequestParam(defaultValue = "false") boolean parking,
			@RequestParam(defaultValue = "false") boolean airportTransfer,
			@RequestParam(required = false) String specialRequests, @RequestParam String source,
			@RequestParam(required = false) String promoCode, @RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean notifyGuest, RedirectAttributes f) {
		try {
			ReservationRequest request = new ReservationRequest(roomId,  checkIn, checkOut, adults,
                    children, breakfast, parking, airportTransfer, specialRequests, source, promoCode);
            manager.updateReservation(id, request, actor, notifyGuest);
			f.addFlashAttribute("message", "Reservation updated");
			return "redirect:/reservations/" + id;

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());
			return "redirect:/reservations/" + id + "/edit";

		}

	}

	@PostMapping("/reservations/{id}/cancel")
	public String cancel(@PathVariable Long id, @RequestParam String reason,
			@RequestParam(defaultValue = "false") boolean waiveFee, @RequestParam(defaultValue = "true") boolean refund,
			@RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean notifyGuest, RedirectAttributes f) {
		try {
            CancellationRequest request = new CancellationRequest(reason, waiveFee, refund, notifyGuest);
			manager.cancelReservation(id, request, actor);
			f.addFlashAttribute("message", "Reservation cancelled");

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());
		}
		return "redirect:/reservations/" + id;

	}

	@PostMapping("/reservations/{id}/check-in")
	public String checkIn(@PathVariable Long id, @RequestParam int actualAdults,
			@RequestParam(defaultValue = "0") int actualChildren, @RequestParam String documentNumber,
			@RequestParam(defaultValue = "false") boolean roomInspected, @RequestParam(required = false) String notes,
			@RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean sendWelcome, RedirectAttributes f) {
		try {
			manager.checkIn(id, new CheckInRequest(actualAdults, actualChildren, documentNumber, roomInspected,
                    notes, sendWelcome), actor);
			f.addFlashAttribute("message", "Guest checked in");

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());

		}
		return "redirect:/reservations/" + id;

	}

	@PostMapping("/reservations/{id}/check-out")
	public String checkOut(@PathVariable Long id, @RequestParam(defaultValue = "0") BigDecimal minibar,
			@RequestParam(defaultValue = "0") BigDecimal damages, @RequestParam(defaultValue = "0") BigDecimal lateFee,
			@RequestParam(defaultValue = "CARD") String paymentMethod, @RequestParam String paymentReference,
			@RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean emailInvoice, RedirectAttributes f) {
		try {
            manager.checkOut(id, new CheckOutRequest(minibar, damages, lateFee, paymentMethod, paymentReference,
                    emailInvoice), actor);
		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());

		}
		return "redirect:/reservations/" + id;

	}

	@PostMapping("/reservations/{id}/payments")
	public String payment(@PathVariable Long id, @RequestParam BigDecimal amount, @RequestParam String method,
			@RequestParam String reference, @RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean sendReceipt, RedirectAttributes f) {
		try {
            manager.recordPayment(id, new PaymentRequest(amount, method, reference, sendReceipt), actor);
			f.addFlashAttribute("message", "Payment recorded");

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());

		}
		return "redirect:/reservations/" + id;

	}

	@GetMapping("/quote")
	public String quote(@RequestParam(required = false) Long roomId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
			@RequestParam(defaultValue = "1") int adults, @RequestParam(defaultValue = "0") int children,
			@RequestParam(defaultValue = "false") boolean breakfast,
			@RequestParam(defaultValue = "false") boolean parking,
			@RequestParam(defaultValue = "false") boolean transfer, @RequestParam(required = false) String promoCode,
			@RequestParam(defaultValue = "false") boolean vip, Model m) {
		m.addAttribute("rooms", manager.activeRooms());
		if (roomId != null)
			try {
				m.addAttribute("quote", manager.quoteReservation(roomId, new QuoteRequest(checkIn, checkOut, adults, children,
                        breakfast, parking, transfer, promoCode, vip)));

			} catch (RuntimeException e) {
				m.addAttribute("error", e.getMessage());

			}
		return "quote";

	}

	@GetMapping("/guests")
	public String guests(Model m) {
		m.addAttribute("guests", manager.allGuests());
		return "guests";

	}

	@GetMapping("/guests/new")
	public String newGuest() {
		return "guest-form";

	}

	@GetMapping("/guests/{id}/edit")
	public String editGuest(@PathVariable Long id, Model m) {
		m.addAttribute("guest", manager.getGuest(id));
		return "guest-form";

	}

	@PostMapping("/guests")
	public String createGuest(@RequestParam String firstName, @RequestParam String lastName, @RequestParam String email,
			@RequestParam(required = false) String phone, @RequestParam String country,
			@RequestParam(required = false) String documentNumber, @RequestParam(defaultValue = "false") boolean vip,
			@RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean sendWelcome, RedirectAttributes f) {
		try {
            GuestRequest request = new GuestRequest(firstName, lastName, email, phone, country, documentNumber, vip);
			manager.createGuest(request, actor, sendWelcome);
			f.addFlashAttribute("message", "Guest created");
			return "redirect:/guests";

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());
			return "redirect:/guests/new";

		}

	}

	@PostMapping("/guests/{id}")
	public String updateGuest(@PathVariable Long id, @RequestParam String firstName, @RequestParam String lastName,
			@RequestParam String email, @RequestParam(required = false) String phone, @RequestParam String country,
			@RequestParam(required = false) String documentNumber, @RequestParam(defaultValue = "false") boolean vip,
			@RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean sendNotice, RedirectAttributes f) {
		try {
            GuestRequest request = new GuestRequest(firstName, lastName, email, phone, country, documentNumber,vip);
			manager.updateGuest(id, request , actor, sendNotice);
			f.addFlashAttribute("message", "Guest updated");
			return "redirect:/guests";

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());
			return "redirect:/guests/" + id + "/edit";

		}

	}

	@PostMapping("/rooms/{id}/clean")
	public String clean(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean inspected,
			@RequestParam(defaultValue = "housekeeping") String employee, RedirectAttributes f) {
		try {
			manager.markRoomClean(id, inspected, employee);
			f.addFlashAttribute("message", "Room marked clean");

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());

		}
		return "redirect:/";

	}

	@GetMapping("/reports")
	public String reports() {
		return "reports";

	}

	@GetMapping("/reports/export")
	public ResponseEntity<String> report(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "false") boolean includeCancelled,
			@RequestParam(defaultValue = "true") boolean details, @RequestParam(defaultValue = "TEXT") String format) {
		String data = manager.managementReport(from, to, includeCancelled, details, format);

		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION,
						"attachment;filename=hotel-report." + ("CSV".equalsIgnoreCase(format) ? "csv" : "txt"))
				.contentType(MediaType.TEXT_PLAIN).body(data);

	}

	@GetMapping("/events")
	public String events(Model m) {
		m.addAttribute("events", manager.events());
		return "events";

	}

	@GetMapping("/outbox")
	public String outbox(Model m) {
		m.addAttribute("messages", manager.outbox());
		return "outbox";

	}

	@PostMapping("/outbox/clear")
	public String clear() {
		manager.clearOutbox();
		return "redirect:/outbox";

	}

	private void addReservationChoices(Model m) {
		m.addAttribute("rooms", manager.activeRooms());
		m.addAttribute("guests", manager.allGuests());

	}

}
