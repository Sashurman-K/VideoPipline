package com.sashurman.splitterservice.DTO;

import java.time.Instant;

public record KafkaProcessingRequest(
        String eventId,
        int chunkIndex,
        String s3Key,
        Instant timestamp
) {
}

