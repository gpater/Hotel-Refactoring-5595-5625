package gr.uoi.cse.hotel.repository;

import gr.uoi.cse.hotel.model.*;
 import org.springframework.data.jpa.repository.*;
 import org.springframework.data.repository.query.Param;
 import java.time.LocalDate;
 import java.util.*;

public interface ReservationRepository extends JpaRepository<Reservation,Long>{

 Optional<Reservation> findByCode(String code);
 List<Reservation> findAllByOrderByCheckInDateDesc();

 @Query("select r from Reservation r where r.room.id=:room and r.status not in (gr.uoi.cse.hotel.model.ReservationStatus.CANCELLED,gr.uoi.cse.hotel.model.ReservationStatus.NO_SHOW) and r.checkInDate<:out and r.checkOutDate>:in")
	List<Reservation> overlapping(@Param("room")Long room,@Param("in")LocalDate in,@Param("out")LocalDate out);


}

