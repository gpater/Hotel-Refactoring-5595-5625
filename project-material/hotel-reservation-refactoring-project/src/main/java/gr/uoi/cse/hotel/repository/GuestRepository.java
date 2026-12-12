package gr.uoi.cse.hotel.repository;
 import gr.uoi.cse.hotel.model.Guest;
 import org.springframework.data.jpa.repository.JpaRepository;
 import java.util.*;

public interface GuestRepository extends JpaRepository<Guest,Long>{
Optional<Guest> findByEmailIgnoreCase(String email);
 List<Guest> findAllByOrderByLastNameAscFirstNameAsc();

}

