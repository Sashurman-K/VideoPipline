package com.sashurman.splitterservice.DTO;

import jakarta.annotation.Nullable;

import java.time.Instant;
import java.util.UUID;

public record KafkaMainProcessRequest(
        UUID videoId,
        UUID operationId,
        boolean isSuccess,
        //can be null until unknown total chunks
        @Nullable Integer totalChunks,
        Instant timestamp
) {
}
