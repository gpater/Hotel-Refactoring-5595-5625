package gr.uoi.cse.hotel.config;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.math.BigDecimal;

@Configuration
public class DemoData {
	@Bean
	CommandLineRunner seed(RoomRepository rooms, GuestRepository guests) {
		return args -> {
			if (rooms.count() == 0) {
				rooms.save(new Room("101", RoomType.SINGLE, 1, new BigDecimal("65")));
				rooms.save(new Room("102", RoomType.DOUBLE, 2, new BigDecimal("90")));
				rooms.save(new Room("201", RoomType.FAMILY, 4, new BigDecimal("135")));
				rooms.save(new Room("301", RoomType.SUITE, 3, new BigDecimal("210")));
				Room dirty = new Room("202", RoomType.DOUBLE, 2, new BigDecimal("95"));
				dirty.setClean(false);
				rooms.save(dirty);

			}
			if (guests.count() == 0) {
				Guest a = new Guest("Maria", "Nikolaou", "maria@example.com", "+30 6900000001", "Greece", "AA12345");
				a.setVip(true);
				a.setStays(5);
				a.setLoyaltyPoints(420);
				guests.save(a);
				guests.save(
						new Guest("John", "Smith", "john@example.com", "+44 770000002", "United Kingdom", "P99881"));
				guests.save(new Guest("Elena", "Rossi", "elena@example.com", "+39 330000003", "Italy", "IT76122"));

			}

		};

	}

}
