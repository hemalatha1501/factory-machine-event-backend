package com.factory.backend_assignment.service;

import java.util.List;

public record IngestionResult(
        int accepted,
        int updated,
        int deduped,
        int rejected,
        List<Rejection> rejections
) {

    public record Rejection(
            String eventId,
            String reason
    ) {}
}
