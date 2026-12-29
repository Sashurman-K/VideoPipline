package com.sashurman.splitterservice.service;

import com.sashurman.common.exception.InternalServerException;
import com.sashurman.common.exception.InvalidVideoException;
import com.sashurman.splitterservice.DTO.KafkaMainProcessRequest;
import com.sashurman.splitterservice.DTO.VideoFile;
import com.sashurman.splitterservice.DTO.VideoRequest;
import com.sashurman.splitterservice.utils.FfmpegNativeProducer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.stream.IntStream;
@Slf4j
@Service
public class SplitterService {
    private final Semaphore semaphore = new Semaphore(10);
    private final S3Service s3Service;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final FfmpegNativeProducer nativeProducer;
    @Value("${pipeline.kafka.processing-topic}")
    private String processingTopic;
    @Value("${pipeline.kafka.final-topic}")
    private String finalTopic;

    public SplitterService(FfmpegNativeProducer nativeProducer,
                           KafkaTemplate<String, Object> kafkaTemplate,
                           S3Service s3Service) {
        this.kafkaTemplate = kafkaTemplate;
        this.s3Service = s3Service;
        this.nativeProducer = nativeProducer;
    }

    public void splitProducer(VideoRequest request) {
        boolean isSuccess = false;
        int totalChunks = 0;
        File file = s3Service.downloadToTempFile(request.originalPath());
        try{
            var rawVideo = nativeProducer.getVideoFile(file);
            Path videoTempDir = Files.createDirectories(
                    Path.of(System.getProperty("java.io.tmpdir"),
                            "splitter",
                            request.videoId().toString()));
            List<VideoFile> chunks = nativeProducer.splitVideo(rawVideo, videoTempDir.toFile(),
                    switch (request.mode()) {
                        case BY_COUNT -> request.segmentCount();
                        case BY_DURATION -> request.segmentDuration();
                        case BY_TIMESTAMPS -> request.segments();
                        default -> throw new InvalidVideoException();
                    });
            totalChunks = chunks.size();
            List<Future<?>> futures = new ArrayList<>();
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                IntStream.range(0, chunks.size()).forEach(i -> {
                    var chunk = chunks.get(i);

                    futures.add(executor.submit(() ->
                    {
                        boolean acquired = false;
                        try {
                            semaphore.acquire();
                            acquired = true;
                            ChunkUploadTask task = new ChunkUploadTask(
                                    chunk,
                                    chunks.size(),
                                    i,
                                    request.videoId().toString(),
                                    s3Service,
                                    kafkaTemplate,
                                    processingTopic
                            );

                            task.run();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new InternalServerException("Поток был прерван во время ожидания семафора");
                        } catch (Exception e) {
                            throw new InternalServerException("Ошибка при обработке чанка: " + chunk.file().getName());
                        } finally {
                            if (acquired) {
                                semaphore.release();
                            }
                        }
                    }));
                });
                for (var future : futures){
                    future.get();
                }
                isSuccess = true;
            }
        } catch (Exception ex) {
            throw new InternalServerException(ex.getMessage());
        }
        finally {
            if (file != null && !file.delete()) log.error("Error delete file {}", file.getAbsolutePath());
            kafkaTemplate.send(finalTopic,
                    new KafkaMainProcessRequest(
                            request.videoId(),
                            request.eventId(),
                            isSuccess,
                            totalChunks,
                            Instant.now()
                    ));
        }
    }
}
