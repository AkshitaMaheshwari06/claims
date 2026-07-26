package com.chubb.claims.adapter.out.messaging;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data access for the outbox. */
interface OutboxEventJpaRepository extends JpaRepository<OutboxEventEntity, Long> {

    /**
     * Oldest unpublished events first — ordering is the point of the outbox. Batched at 100 so a
     * backlog drains steadily instead of one poll trying to load the whole table into memory.
     */
    List<OutboxEventEntity> findTop100ByPublishedAtIsNullOrderByIdAsc();
}
