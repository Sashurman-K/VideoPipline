package com.sashurman.uploadservice.config;

import org.springframework.beans.factory.annotation.Value;

public record KafkaProperties(
        @Value("${spring.kafka.bootstrap-servers}")
        String bootstrapServers,
        @Value("${pipeline.kafka.upload-topic}")
        String topic,
        @Value("${pipeline.kafka.partitions}")
        int partitions,
        @Value("${pipeline.kafka.replicas}")
        int replicas,
        @Value("${pipeline.kafka.min-isr}")
        String minIsr
) {
}
