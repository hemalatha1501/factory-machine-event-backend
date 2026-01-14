package com.factory.backend_assignment.service;

import java.time.OffsetDateTime;

public class StatsResult {

    private String machineId;
    private OffsetDateTime start;
    private OffsetDateTime end;
    private long eventsCount;
    private long defectsCount;
    private double avgDefectRate;
    private String status;

    public StatsResult() {
        // REQUIRED by Jackson
    }

    public StatsResult(String machineId,
                       OffsetDateTime start,
                       OffsetDateTime end,
                       long eventsCount,
                       long defectsCount,
                       double avgDefectRate,
                       String status) {
        this.machineId = machineId;
        this.start = start;
        this.end = end;
        this.eventsCount = eventsCount;
        this.defectsCount = defectsCount;
        this.avgDefectRate = avgDefectRate;
        this.status = status;
    }

    public String getMachineId() { return machineId; }
    public OffsetDateTime getStart() { return start; }
    public OffsetDateTime getEnd() { return end; }
    public long getEventsCount() { return eventsCount; }
    public long getDefectsCount() { return defectsCount; }
    public double getAvgDefectRate() { return avgDefectRate; }
    public String getStatus() { return status; }
}
