package com.factory.backend_assignment.service;

import com.factory.backend_assignment.model.Event;
import com.factory.backend_assignment.repository.EventRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@Transactional
public class EventIngestionService {

    private final EventRepository repository;

    public EventIngestionService(EventRepository repository) {
        this.repository = repository;
    }

    public IngestionResult ingest(List<Event> events) {

        OffsetDateTime now = OffsetDateTime.now();

        int accepted = 0;
        int updated = 0;
        int deduped = 0;
        int rejected = 0;

        List<IngestionResult.Rejection> rejections = new ArrayList<>();

        for (Event event : events) {

            // 1️⃣ Validation
            if (event.getDurationMs() < 0 || event.getDurationMs() > 21_600_000) {
                rejected++;
                rejections.add(new IngestionResult.Rejection(
                        event.getEventId(), "INVALID_DURATION"
                ));
                continue;
            }

            if (event.getEventTime().isAfter(now.plusMinutes(15))) {
                rejected++;
                rejections.add(new IngestionResult.Rejection(
                        event.getEventId(), "EVENT_TIME_IN_FUTURE"
                ));
                continue;
            }

            Optional<Event> existingOpt = repository.findById(event.getEventId());

            // 2️⃣ Brand new event
            if (existingOpt.isEmpty()) {
                repository.save(event);
                accepted++;
                continue;
            }

            Event existing = existingOpt.get();

            // 3️⃣ IDENTICAL payload → always dedupe
            if (isIdentical(existing, event)) {
                deduped++;
                continue;
            }

            // 4️⃣ Older OR equal receivedTime → ignore
            if (!event.getReceivedTime().isAfter(existing.getReceivedTime())) {
                continue;
            }

            // 5️⃣ Newer receivedTime + different payload → update
            existing.setMachineId(event.getMachineId());
            existing.setEventTime(event.getEventTime());
            existing.setReceivedTime(event.getReceivedTime());
            existing.setDurationMs(event.getDurationMs());
            existing.setDefectCount(event.getDefectCount());

            repository.save(existing);
            updated++;
        }

        return new IngestionResult(
                accepted,
                updated,
                deduped,
                rejected,
                rejections
        );
    }

    private boolean isIdentical(Event a, Event b) {
        return Objects.equals(a.getMachineId(), b.getMachineId())
                && a.getEventTime().toInstant().toEpochMilli()
                == b.getEventTime().toInstant().toEpochMilli()
                && a.getDurationMs() == b.getDurationMs()
                && a.getDefectCount() == b.getDefectCount();
    }
}
