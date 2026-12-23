package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;

public record SearchRequest(
        String query,
        String status,
        LocalDate from,
        LocalDate to,
        String source,
        boolean unpaidOnly
) {

}
