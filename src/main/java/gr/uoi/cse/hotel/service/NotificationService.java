package gr.uoi.cse.hotel.service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class NotificationService {
    private final List<String> outbox = new CopyOnWriteArrayList<>();

    public void addToOutbox(String message) {
        outbox.add(message);
    }

    public void clearOutbox() {
        outbox.clear();
    }

    public List<String> getOutbox() {
        return List.copyOf(outbox);
    }
}
