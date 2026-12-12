package gr.uoi.cse.hotel.repository;
 import gr.uoi.cse.hotel.model.*;
 import org.springframework.data.jpa.repository.JpaRepository;
 import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment,Long>{
List<Payment> findByReservationIdOrderByPaidAt(Long id);

}

