package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.repository.EventRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EventServiceTest {

    @Test
    void logSavesEventWithGivenValues() {
        EventRepository events = mock(EventRepository.class);
        EventService service = new EventService(events);
        LocalDateTime occurredAt = LocalDateTime.of(2027, 1, 2, 10, 30);

        service.log("RESERVATION", 7L, "CREATED", "reception", "room=101", occurredAt);

        ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
        verify(events).save(captor.capture());
        HotelEvent saved = captor.getValue();

        assertEquals("RESERVATION", saved.getEntityType());
        assertEquals(7L, saved.getEntityId());
        assertEquals("CREATED", saved.getAction());
        assertEquals("reception", saved.getActor());
        assertEquals("room=101", saved.getDetails());
        assertEquals(occurredAt, saved.getOccurredAt());
    }
}