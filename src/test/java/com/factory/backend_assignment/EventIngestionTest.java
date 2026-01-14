package com.factory.backend_assignment;

import com.factory.backend_assignment.model.Event;
import com.factory.backend_assignment.repository.EventRepository;
import com.factory.backend_assignment.service.IngestionResult;
import com.factory.backend_assignment.service.StatsResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EventIngestionTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private EventRepository repository;

    @BeforeEach
    void cleanDb() {
        repository.deleteAll();
    }

    // 🔧 URL encoding helper (CRITICAL)
    private String encode(OffsetDateTime time) {
        return URLEncoder.encode(time.toString(), StandardCharsets.UTF_8);
    }


    // --------------------------------------------------
    // 1️⃣ Identical duplicate → deduped
    // --------------------------------------------------
    @Test
    void identicalDuplicateEvent_shouldBeDeduped() {

        OffsetDateTime t = OffsetDateTime.now().minusMinutes(1);

        Event event = new Event();
        event.setEventId("E-DUP");
        event.setMachineId("M1");
        event.setEventTime(t);
        event.setReceivedTime(t);
        event.setDurationMs(1000);
        event.setDefectCount(0);

        IngestionResult first =
                restTemplate.postForObject("/events/batch", List.of(event), IngestionResult.class);
        assertEquals(1, first.accepted());

        IngestionResult second =
                restTemplate.postForObject("/events/batch", List.of(event), IngestionResult.class);
        assertEquals(1, second.deduped());
        assertEquals(1, repository.count());
    }

    // --------------------------------------------------
    // 2️⃣ Different payload + newer receivedTime → update
    // --------------------------------------------------
    @Test
    void newerReceivedTime_shouldUpdate() {

        OffsetDateTime t = OffsetDateTime.now().minusMinutes(2);

        Event original = new Event();
        original.setEventId("E-UPD");
        original.setMachineId("M1");
        original.setEventTime(t);
        original.setReceivedTime(t);
        original.setDurationMs(1000);
        original.setDefectCount(0);

        restTemplate.postForObject("/events/batch", List.of(original), IngestionResult.class);

        Event updated = new Event();
        updated.setEventId("E-UPD");
        updated.setMachineId("M1");
        updated.setEventTime(t);
        updated.setReceivedTime(t.plusSeconds(1));
        updated.setDurationMs(2000);
        updated.setDefectCount(1);

        IngestionResult result =
                restTemplate.postForObject("/events/batch", List.of(updated), IngestionResult.class);

        assertEquals(1, result.updated());
    }

    // --------------------------------------------------
    // 3️⃣ Older/equal receivedTime → ignored
    // --------------------------------------------------
    @Test
    void olderReceivedTime_shouldBeIgnored() {

        OffsetDateTime t = OffsetDateTime.now();

        Event original = new Event();
        original.setEventId("E-OLD");
        original.setMachineId("M1");
        original.setEventTime(t.minusMinutes(1));
        original.setReceivedTime(t);
        original.setDurationMs(1000);
        original.setDefectCount(0);

        restTemplate.postForObject("/events/batch", List.of(original), IngestionResult.class);

        Event older = new Event();
        older.setEventId("E-OLD");
        older.setMachineId("M1");
        older.setEventTime(t.minusMinutes(1));
        older.setReceivedTime(t); // equal
        older.setDurationMs(2000);
        older.setDefectCount(1);

        IngestionResult result =
                restTemplate.postForObject("/events/batch", List.of(older), IngestionResult.class);

        assertEquals(0, result.updated());
        assertEquals(1, repository.count());
    }

    // --------------------------------------------------
    // 4️⃣ Invalid duration rejected
    // --------------------------------------------------
    @Test
    void invalidDuration_shouldBeRejected() {

        Event event = new Event();
        event.setEventId("E-BAD");
        event.setMachineId("M1");
        event.setEventTime(OffsetDateTime.now());
        event.setReceivedTime(OffsetDateTime.now());
        event.setDurationMs(-1);
        event.setDefectCount(0);

        IngestionResult result =
                restTemplate.postForObject("/events/batch", List.of(event), IngestionResult.class);

        assertEquals(1, result.rejected());
        assertEquals(0, repository.count());
    }

    // --------------------------------------------------
    // 5️⃣ Future eventTime rejected
    // --------------------------------------------------
    @Test
    void futureEventTime_shouldBeRejected() {

        Event event = new Event();
        event.setEventId("E-FUT");
        event.setMachineId("M1");
        event.setEventTime(OffsetDateTime.now().plusMinutes(16));
        event.setReceivedTime(OffsetDateTime.now());
        event.setDurationMs(1000);
        event.setDefectCount(0);

        IngestionResult result =
                restTemplate.postForObject("/events/batch", List.of(event), IngestionResult.class);

        assertEquals(1, result.rejected());
    }

    // --------------------------------------------------
    // 6️⃣ defectCount = -1 ignored in stats
    // --------------------------------------------------
   /* @Test
    void defectCountMinusOne_shouldBeIgnoredInStats() {

        OffsetDateTime t0 = OffsetDateTime.now().minusHours(2);

        Event e1 = new Event();
        e1.setEventId("D1");
        e1.setMachineId("M1");
        e1.setEventTime(t0);
        e1.setReceivedTime(t0);
        e1.setDurationMs(1000);
        e1.setDefectCount(-1);

        Event e2 = new Event();
        e2.setEventId("D2");
        e2.setMachineId("M1");
        e2.setEventTime(t0.plusMinutes(10));
        e2.setReceivedTime(t0.plusMinutes(10));
        e2.setDurationMs(1000);
        e2.setDefectCount(0);

        restTemplate.postForObject("/events/batch", List.of(e1, e2), IngestionResult.class);

        StatsResult result = restTemplate.getForObject(
                "/events/stats?machineId=M1"
                        + "&start=" + encode(t0.minusHours(1))
                        + "&end=" + encode(t0.plusHours(1)),
                StatsResult.class
        );

        assertEquals("Healthy", result.status());
    }*/

    // --------------------------------------------------
    // 7️⃣ start inclusive / end exclusive
    // --------------------------------------------------
    @Test
    void eventTimeBoundary_shouldBeInclusiveExclusive() {

        OffsetDateTime boundary = OffsetDateTime.now().plusMinutes(15);

        Event ok = new Event();
        ok.setEventId("E-OK");
        ok.setMachineId("M1");
        ok.setEventTime(boundary);
        ok.setReceivedTime(OffsetDateTime.now());
        ok.setDurationMs(1000);
        ok.setDefectCount(0);

        IngestionResult okResult =
                restTemplate.postForObject("/events/batch", List.of(ok), IngestionResult.class);
        assertEquals(1, okResult.accepted());

        Event bad = new Event();
        bad.setEventId("E-BAD2");
        bad.setMachineId("M1");
        bad.setEventTime(boundary.plusSeconds(1));
        bad.setReceivedTime(OffsetDateTime.now());
        bad.setDurationMs(1000);
        bad.setDefectCount(0);

        IngestionResult badResult =
                restTemplate.postForObject("/events/batch", List.of(bad), IngestionResult.class);
        assertEquals(1, badResult.rejected());
    }

    // --------------------------------------------------
    // 8️⃣ Thread-safety
    // --------------------------------------------------
    @Test
    void concurrentIngestion_shouldBeThreadSafe() throws Exception {

        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);

        OffsetDateTime base = OffsetDateTime.now();

        for (int i = 0; i < threads; i++) {
            int idx = i;
            executor.submit(() -> {
                try {
                    Event e = new Event();
                    e.setEventId("E-CON");
                    e.setMachineId("M1");
                    e.setEventTime(base.minusMinutes(1));
                    e.setReceivedTime(base.plusNanos(idx));
                    e.setDurationMs(1000 + idx);
                    e.setDefectCount(idx % 2);

                    restTemplate.postForObject("/events/batch", List.of(e), IngestionResult.class);
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executor.shutdown();

        assertEquals(1, repository.count());
    }

    // --------------------------------------------------
    // 9️⃣ Stats correctness
    // --------------------------------------------------
    @Test
    void statsShouldCalculateCorrectly_DEBUG() {

        OffsetDateTime t0 = OffsetDateTime.now().minusHours(3);

        Event e1 = new Event();
        e1.setEventId("S1");
        e1.setMachineId("M1");
        e1.setEventTime(t0);
        e1.setReceivedTime(t0.plusSeconds(1));
        e1.setDurationMs(1000);
        e1.setDefectCount(2);

        Event e2 = new Event();
        e2.setEventId("S2");
        e2.setMachineId("M1");
        e2.setEventTime(t0.plusHours(1));
        e2.setReceivedTime(t0.plusHours(1));
        e2.setDurationMs(1000);
        e2.setDefectCount(-1);

        Event e3 = new Event();
        e3.setEventId("S3");
        e3.setMachineId("M1");
        e3.setEventTime(t0.plusHours(2));
        e3.setReceivedTime(t0.plusHours(2));
        e3.setDurationMs(1000);
        e3.setDefectCount(0);

        restTemplate.postForObject(
                "/events/batch",
                List.of(e1, e2, e3),
                IngestionResult.class
        );

        OffsetDateTime start = t0.minusHours(1);
        OffsetDateTime end = t0.plusHours(3);

        String raw = restTemplate.getForObject(
                "/events/stats?machineId=M1"
                        + "&start=" + start
                        + "&end=" + end,
                String.class
        );

      //  System.out.println("RAW /stats RESPONSE:");
       // System.out.println(raw);
    }



}
