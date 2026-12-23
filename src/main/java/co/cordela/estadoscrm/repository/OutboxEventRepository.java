package co.cordela.estadoscrm.repository;

import co.cordela.estadoscrm.domain.model.OutboxEvent;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Collection;

public interface OutboxEventRepository extends ReactiveCrudRepository<OutboxEvent, Long> {

  /**
   * Returns only the oldest pending event of each shipment. The next one is not visible until the
   * previous one is resolved, so the statuses of a shipment can never be sent out of order.
   * The ORDER BY matches idx_outbox_pending, so a large backlog is not scanned on every round.
   */
  @Query("""
      SELECT e.* FROM outbox_event e
      WHERE e.outbox_status = 'PENDING'
        AND e.next_attempt_at <= :now
        AND NOT EXISTS (
          SELECT 1 FROM outbox_event previous
          WHERE previous.tracking_number = e.tracking_number
            AND previous.outbox_status = 'PENDING'
            AND previous.id < e.id)
      ORDER BY e.outbox_status, e.id
      LIMIT :limit
      """)
  Flux<OutboxEvent> findReadyToSend(Instant now, int limit);

  @Modifying
  @Query("UPDATE outbox_event SET outbox_status = 'SENT', sent_at = :sentAt, last_error = NULL WHERE id IN (:ids)")
  Mono<Integer> markSent(Collection<Long> ids, Instant sentAt);

  @Modifying
  @Query("UPDATE outbox_event SET outbox_status = 'FAILED', attempts = attempts + 1, last_error = :error WHERE id = :id")
  Mono<Integer> markFailed(Long id, String error);

  @Modifying
  @Query("""
      UPDATE outbox_event SET attempts = attempts + 1, next_attempt_at = :nextAttemptAt, last_error = :error
      WHERE id IN (:ids)
      """)
  Mono<Integer> scheduleRetry(Collection<Long> ids, Instant nextAttemptAt, String error);

}
