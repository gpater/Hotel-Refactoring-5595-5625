package gr.uoi.cse.hotel.repository;
 import gr.uoi.cse.hotel.model.HotelEvent;
 import org.springframework.data.jpa.repository.JpaRepository;
 import java.util.List;

public interface EventRepository extends JpaRepository<HotelEvent,Long>{
List<HotelEvent> findTop100ByOrderByOccurredAtDesc();

}

