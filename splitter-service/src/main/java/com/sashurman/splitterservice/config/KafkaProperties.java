package com.sashurman.splitterservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "pipeline.kafka")
public record KafkaProperties(
        @Value("${spring.kafka.bootstrap-servers}")
        String bootstrapServers,
        @Value("${pipeline.kafka.processing-topic}")
        String processingTopic,
        @Value("${pipeline.kafka.final-topic}")
        String finalTopic,
        @Value("${pipeline.kafka.partitions}")
        int partitions,
        @Value("${pipeline.kafka.replicas}")
        int replicas,
        @Value("${pipeline.kafka.min-isr}")
        String minIsr,
        @Value("${spring.kafka.consumer.group-id}")
        String groupId
) {
}
