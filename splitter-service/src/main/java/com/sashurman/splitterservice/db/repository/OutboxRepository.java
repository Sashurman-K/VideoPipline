package com.sashurman.splitterservice.db.repository;

import com.sashurman.splitterservice.db.entity.OutboxEvent;
import jdk.jfr.Registered;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {
    List<OutboxEvent>
    findBySentAtIsNullAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
            Instant now,
            Pageable pageable
    );
}
