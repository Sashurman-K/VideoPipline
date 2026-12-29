package com.sashurman.uploadservice.entity.json;

public record Chunk (
        String path,
        double startSec,
        double endSec,
        Long sizeBytes
)
{
}
