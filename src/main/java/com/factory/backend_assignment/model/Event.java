package com.factory.backend_assignment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import java.util.Objects;

import java.time.OffsetDateTime;

@Entity
@Table(name = "events")
@Getter
@Setter
public class Event {

    @Id
    @Column(nullable = false, unique = true)
    private String eventId;

    @Column(nullable = false)
    private String machineId;

    @Column(nullable = false)
    private OffsetDateTime eventTime;

    @Column(nullable = false)
    private OffsetDateTime receivedTime;

    @Column(nullable = false)
    private long durationMs;

    /**
     * defectCount = -1 means "unknown"
     */
    @Column(nullable = false)
    private int defectCount;
    public boolean hasSamePayload(Event other) {
        return Objects.equals(machineId, other.machineId)
                && Objects.equals(eventTime, other.eventTime)
                && durationMs == other.durationMs
                && defectCount == other.defectCount;
    }

}
