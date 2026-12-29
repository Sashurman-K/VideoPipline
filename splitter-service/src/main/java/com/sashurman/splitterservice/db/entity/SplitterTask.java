package com.sashurman.splitterservice.db.entity;

import com.sashurman.splitterservice.enums.ProcessStatus;
import jakarta.persistence.*;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="splitter-task")
@NoArgsConstructor
public class SplitterTask {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "video-id")
    private UUID videoId;

    @Enumerated(EnumType.ORDINAL)
    private ProcessStatus status;

    private Long attempts;

    @Column(name = "next-attempt-at")
    private Instant nextAttemptAt;

    @Column(name = "locked-until")
    private Instant lockedUntil;

    @Column(name = "lock-token")
    private String lockToken;

    @Column(name = "last-error")
    private String lastError;
}
