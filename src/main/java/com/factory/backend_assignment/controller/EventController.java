package com.factory.backend_assignment.controller;

import com.factory.backend_assignment.model.Event;
import com.factory.backend_assignment.service.EventIngestionService;
import com.factory.backend_assignment.service.IngestionResult;
import com.factory.backend_assignment.service.StatsResult;
import com.factory.backend_assignment.service.StatsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
@RequestMapping("/events")
public class EventController {

    private final EventIngestionService ingestionService;
    private final StatsService statsService;

    public EventController(EventIngestionService ingestionService,
                           StatsService statsService) {
        this.ingestionService = ingestionService;
        this.statsService = statsService;
    }

    @PostMapping("/batch")
    public IngestionResult ingestBatch(@RequestBody List<Event> events) {
        return ingestionService.ingest(events);
    }

    @GetMapping("/stats")
    public StatsResult getStats(
            @RequestParam String machineId,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime start,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime end
    ) {
        return statsService.getStats(machineId, start, end);
    }

}
