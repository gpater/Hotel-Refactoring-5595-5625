package gr.uoi.cse.hotel.repository;
 import gr.uoi.cse.hotel.model.*;
 import org.springframework.data.jpa.repository.JpaRepository;
 import java.util.*;

public interface RoomRepository extends JpaRepository<Room,Long>{
List<Room> findByActiveTrueOrderByNumber();
 Optional<Room> findByNumber(String number);

}

