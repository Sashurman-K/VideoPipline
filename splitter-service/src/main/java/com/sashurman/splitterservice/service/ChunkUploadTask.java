package com.sashurman.splitterservice.service;

import com.sashurman.splitterservice.DTO.KafkaProcessingRequest;
import com.sashurman.splitterservice.DTO.VideoFile;
import org.springframework.kafka.core.KafkaTemplate;

import java.io.File;
import java.time.Instant;


public class ChunkUploadTask implements Runnable {

    private static final String CHUNK_KEY_PATTERN = "videos/%s/chunks/chunk_%04d.%s";
    private final VideoFile chunk;
    private final int totalChunks;
    private final int chunkIndex;
    private final String videoId;
    private final S3Service s3Service;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final String kafkaTopicName;


    public ChunkUploadTask(VideoFile chunk,
                           int totalChunks,
                           int chunkIndex,
                           String videoId,
                           S3Service s3Service,
                           KafkaTemplate<String, Object> kafkaTemplate,
                           String kafkaTopicName) {
        this.chunk = chunk;
        this.totalChunks = totalChunks;
        this.chunkIndex = chunkIndex;
        this.videoId = videoId;
        this.s3Service = s3Service;
        this.kafkaTemplate = kafkaTemplate;
        this.kafkaTopicName = kafkaTopicName;
    }

    @Override
    public void run() {
        String s3key = generateChunkKey(videoId, chunkIndex, chunk.extension());
        s3Service.uploadFile(chunk.file(), s3key);

        kafkaTemplate.send(kafkaTopicName, new KafkaProcessingRequest(
                videoId,
                chunkIndex,
                totalChunks,
                s3key,
                Instant.now()
        ));
    }

    private String generateChunkKey(String videoId, int chunkIndex, String extension) {
        String cleanExtension = extension.startsWith(".") ? extension.substring(1) : extension;
        return String.format(CHUNK_KEY_PATTERN, videoId, chunkIndex, cleanExtension);
    }
}
