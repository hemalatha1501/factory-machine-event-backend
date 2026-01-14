package com.factory.backend_assignment.repository;

import com.factory.backend_assignment.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface EventRepository extends JpaRepository<Event, String> {

    /**
     * Used for deduplication & updates
     */
    Optional<Event> findByEventId(String eventId);

    /**
     * Used later for stats queries
     */
    List<Event> findByMachineIdAndEventTimeGreaterThanEqualAndEventTimeLessThan(
            String machineId,
            OffsetDateTime start,
            OffsetDateTime end
    );
    List<Event> findByMachineId(String machineId);

}
