package co.cordela.estadoscrm.repository;

import co.cordela.estadoscrm.domain.model.OutboxEvent;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Collection;

/** Guarda los eventos y busca cuáles se pueden enviar. */
public interface OutboxEventRepository extends ReactiveCrudRepository<OutboxEvent, Long> {

  /**
   * Devuelve solo el evento pendiente más antiguo de cada envío. El siguiente no aparece hasta que
   * se resuelva el anterior, así los estados de un envío nunca salen en desorden.
   * El ORDER BY coincide con idx_outbox_pending, para no recorrer todo el atraso en cada ronda.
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

  /** Marca los eventos como enviados, para que no vuelvan a salir. */
  @Modifying
  @Query("UPDATE outbox_event SET outbox_status = 'SENT', sent_at = :sentAt, last_error = NULL WHERE id IN (:ids)")
  Mono<Integer> markSent(Collection<Long> ids, Instant sentAt);

  /** Aparta un evento rechazado por el CRM y guarda el motivo, para revisarlo a mano. */
  @Modifying
  @Query("UPDATE outbox_event SET outbox_status = 'FAILED', attempts = attempts + 1, last_error = :error WHERE id = :id")
  Mono<Integer> markFailed(Long id, String error);

  /** Deja los eventos pendientes, suma un intento y define cuándo volver a probar. */
  @Modifying
  @Query("""
      UPDATE outbox_event SET attempts = attempts + 1, next_attempt_at = :nextAttemptAt, last_error = :error
      WHERE id IN (:ids)
      """)
  Mono<Integer> scheduleRetry(Collection<Long> ids, Instant nextAttemptAt, String error);

}
