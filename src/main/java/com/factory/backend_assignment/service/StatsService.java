package com.factory.backend_assignment.service;

import com.factory.backend_assignment.model.Event;
import com.factory.backend_assignment.repository.EventRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class StatsService {

    private final EventRepository repository;

    public StatsService(EventRepository repository) {
        this.repository = repository;
    }

    public StatsResult getStats(String machineId,
                                OffsetDateTime start,
                                OffsetDateTime end) {
        System.out.println("START = " + start + ", END = " + end);


        // ✅ Correct window filtering (start inclusive, end exclusive)
        List<Event> events =
                repository.findByMachineIdAndEventTimeGreaterThanEqualAndEventTimeLessThan(
                        machineId, start, end
                );

        long eventsCount = events.size();

        long defectsCount = events.stream()
                .filter(e -> e.getDefectCount() >= 0) // ignore -1
                .mapToLong(Event::getDefectCount)
                .sum();

        double windowHours =
                Duration.between(start, end).toSeconds() / 3600.0;

        double avgDefectRate =
                windowHours == 0 ? 0.0 : defectsCount / windowHours;

        String status =
                avgDefectRate < 2.0 ? "Healthy" : "Warning";

        return new StatsResult(
                machineId,
                start,
                end,
                eventsCount,
                defectsCount,
                avgDefectRate,
                status
        );
    }
}
