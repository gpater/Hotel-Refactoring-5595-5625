package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.GuestRepository;
import org.junit.jupiter.api.*;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GuestServiceTest {

    GuestRepository guests = mock(GuestRepository.class);
    EventRepository events = mock(EventRepository.class);
    GuestService service;

    @BeforeEach
    void setup() {
        service = new GuestService(guests, new EventService(events), new NotificationService());
        when(guests.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(guests.save(any())).thenAnswer(x -> x.getArgument(0));
    }

    private Guest create(String first, String last, String email, String phone, String country) {
        GuestRequest request = new GuestRequest(first, last, email, phone, country, null, false);
        return service.createGuest(request, "test", false);
    }

    @Test
    void validGuestIsSaved() {
        Guest g = create("Maria", "Doe", "maria@example.com", "6900000000", "Greece");

        assertEquals("Maria", g.getFirstName());
        assertEquals("maria@example.com", g.getEmail());
        verify(guests).save(any(Guest.class));
    }

    @Test
    void rejectsShortFirstName() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create("A", "Doe", "maria@example.com", null, "Greece"));
        assertTrue(e.getMessage().contains("First name must contain at least 2 characters"));
    }

    @Test
    void rejectsShortLastName() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create("Maria", "D", "maria@example.com", null, "Greece"));
        assertTrue(e.getMessage().contains("Last name must contain at least 2 characters"));
    }

    @Test
    void rejectsNullFirstName() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create(null, "Doe", "maria@example.com", null, "Greece"));
        assertTrue(e.getMessage().contains("First name must contain at least 2 characters"));
    }

    @Test
    void rejectsBlankFirstName() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create("   ", "Doe", "maria@example.com", null, "Greece"));
        assertTrue(e.getMessage().contains("First name must contain at least 2 characters"));
    }

    @Test
    void rejectsInvalidEmail() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create("Maria", "Doe", "maria.example.com", null, "Greece"));
        assertTrue(e.getMessage().contains("Valid email is required"));
    }

    @Test
    void rejectsNullEmail() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create("Maria", "Doe", null, null, "Greece"));
        assertTrue(e.getMessage().contains("Valid email is required"));
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() {
        Guest existing = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");
        when(guests.findByEmailIgnoreCase("maria@example.com")).thenReturn(Optional.of(existing));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create("Anna", "Papa", "Maria@Example.com", null, "Greece"));
        assertTrue(e.getMessage().contains("Email already registered"));
    }

    @Test
    void rejectsInvalidPhone() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create("Maria", "Doe", "maria@example.com", "abc", "Greece"));
        assertTrue(e.getMessage().contains("Invalid phone"));
    }

    @Test
    void acceptsBlankPhone() {
        assertDoesNotThrow(() -> create("Maria", "Doe", "maria@example.com", "   ", "Greece"));
    }

    @Test
    void rejectsBlankCountry() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> create("Maria", "Doe", "maria@example.com", null, "   "));
        assertTrue(e.getMessage().contains("Country is required"));
    }

    // Note: the original HotelManager.createGuest rejected an email with surrounding spaces.
    // This test documents the GuestService behaviour, which trims before validating.
    @Test
    void normalizesEmailWithSurroundingSpaces() {
        Guest g = create("Anna", "Papa", "  Anna@Example.com  ", null, "Greece");

        assertEquals("anna@example.com", g.getEmail());
    }
}