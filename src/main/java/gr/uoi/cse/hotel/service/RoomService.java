package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class RoomService {

    private final EventService events;
    private final RoomRepository rooms;

    public RoomService(EventService eventService, RoomRepository roomRepository) {
        this.events = eventService;
        this.rooms = roomRepository;
    }

    public List<Room> getAllRooms(){
        return rooms.findAll();
    }

    public void markRoomClean(Long id, boolean inspected, String employee){
        Room r = rooms.findById(id).orElseThrow(() -> new IllegalArgumentException("Room not found"));
        if (!inspected)
            throw new IllegalArgumentException("Room inspection is required");
        r.setClean(true);
        rooms.save(r);
        events.log("ROOM", id, "CLEANED", employee, "room=" + r.getNumber(), LocalDateTime.now());
    }

    public List<Room> getActiveRooms(){
        return rooms.findByActiveTrueOrderByNumber();
    }
}
