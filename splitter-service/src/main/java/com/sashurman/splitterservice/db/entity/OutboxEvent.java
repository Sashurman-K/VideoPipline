package com.sashurman.splitterservice.db.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outboxEvent",
        indexes = {@Index(
                name = "idx_outbox_pending",
                columnList = "next_attempt_at, id",
                options = "WHERE sent_at IS NULL"
        )})
@Data
@NoArgsConstructor
public class OutboxEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "sent_at")
    private Instant sentAt;
}
