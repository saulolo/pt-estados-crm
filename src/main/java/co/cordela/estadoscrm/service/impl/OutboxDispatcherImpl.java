package co.cordela.estadoscrm.service.impl;

import co.cordela.estadoscrm.client.CrmClient;
import co.cordela.estadoscrm.client.dto.CrmReceipt;
import co.cordela.estadoscrm.config.OutboxProperties;
import co.cordela.estadoscrm.domain.mapper.ShipmentMapper;
import co.cordela.estadoscrm.domain.model.OutboxEvent;
import co.cordela.estadoscrm.exception.CrmRejectedException;
import co.cordela.estadoscrm.exception.CrmUnavailableException;
import co.cordela.estadoscrm.repository.OutboxEventRepository;
import co.cordela.estadoscrm.repository.ShipmentRepository;
import co.cordela.estadoscrm.service.interfaces.OutboxDispatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Sends pending events in rounds. A round takes at most one event per shipment and the next round
 * starts only when the previous one ends, so a shipment never has two events in flight.
 * This requires a single active dispatcher (see README).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxDispatcherImpl implements OutboxDispatcher {

  private final OutboxEventRepository outboxEventRepository;
  private final ShipmentRepository shipmentRepository;
  private final CrmClient crmClient;
  private final ShipmentMapper shipmentMapper;
  private final OutboxProperties properties;
  private final TransactionalOperator transactionalOperator;

  private volatile int failedRounds = 0;
  private volatile Instant pausedUntil = Instant.EPOCH;

  @Override
  public Mono<Integer> dispatchPending() {
    return Mono.defer(() -> {
      if (Instant.now().isBefore(pausedUntil)) {
        return Mono.just(0);
      }
      return dispatchRound()
          .expand(round -> shouldContinue(round) ? dispatchRound() : Mono.empty())
          .map(RoundResult::sent)
          .reduce(0, Integer::sum);
    });
  }

  private Mono<RoundResult> dispatchRound() {
    int limit = properties.batchSize() * properties.maxConcurrency();
    return Mono.defer(() -> outboxEventRepository.findReadyToSend(Instant.now(), limit).collectList())
        .flatMap(events -> Flux.fromIterable(events)
            .buffer(properties.batchSize())
            .flatMap(this::sendBatch, properties.maxConcurrency())
            .reduce(BatchResult.EMPTY, BatchResult::plus)
            .map(result -> new RoundResult(events.size(), result.sent(), result.crmUnavailable())))
        .doOnNext(this::updatePause);
  }

  private Mono<BatchResult> sendBatch(List<OutboxEvent> batch) {
    return crmClient.sendBatch(batch.stream().map(shipmentMapper::toCrmUpdate).toList())
        .flatMap(receipt -> confirm(batch, receipt))
        .onErrorResume(CrmRejectedException.class, ex -> isolateInvalid(batch, ex))
        .onErrorResume(CrmUnavailableException.class, ex -> retryLater(batch, ex));
  }

  private Mono<BatchResult> confirm(List<OutboxEvent> batch, CrmReceipt receipt) {
    Mono<Integer> saveSeal = Mono.defer(() -> {
      if (receipt.seal() == null) {
        log.warn("CRM accepted {} events but did not return a seal", batch.size());
        return Mono.just(0);
      }
      List<String> trackingNumbers = batch.stream().map(OutboxEvent::getTrackingNumber).toList();
      return shipmentRepository.updateCrmSeal(trackingNumbers, receipt.seal());
    });
    return outboxEventRepository.markSent(ids(batch), Instant.now())
        .then(saveSeal)
        .as(transactionalOperator::transactional)
        .doOnSuccess(ignored -> log.info("Sent {} events to the CRM", batch.size()))
        .thenReturn(new BatchResult(batch.size(), false));
  }

  /** One invalid record makes the CRM reject the whole batch, so it is split until that record is alone. */
  private Mono<BatchResult> isolateInvalid(List<OutboxEvent> batch, CrmRejectedException ex) {
    if (batch.size() == 1) {
      OutboxEvent event = batch.getFirst();
      log.error("Event {} of shipment {} needs review: {}",
          event.getEventId(), event.getTrackingNumber(), ex.getMessage());
      return outboxEventRepository.markFailed(event.getId(), ex.getMessage())
          .thenReturn(BatchResult.EMPTY);
    }
    int middle = batch.size() / 2;
    return sendBatch(batch.subList(0, middle))
        .flatMap(first -> sendBatch(batch.subList(middle, batch.size())).map(first::plus));
  }

  private Mono<BatchResult> retryLater(List<OutboxEvent> batch, CrmUnavailableException ex) {
    int attempts = batch.stream().mapToInt(OutboxEvent::getAttempts).max().orElse(0) + 1;
    Duration delay = properties.retryDelay(attempts);
    log.warn("{} events will be retried in {}: {}", batch.size(), delay, ex.getMessage());
    return outboxEventRepository.scheduleRetry(ids(batch), Instant.now().plus(delay), ex.getMessage())
        .thenReturn(new BatchResult(0, true));
  }

  /** If nothing could be delivered, stop calling the CRM for a while so it can recover. */
  private void updatePause(RoundResult round) {
    if (round.sent() > 0) {
      failedRounds = 0;
    } else if (round.crmUnavailable()) {
      failedRounds++;
      pausedUntil = Instant.now().plus(properties.retryDelay(failedRounds));
    }
  }

  /** A full batch means there is a backlog. Otherwise wait for the next poll, to fill better batches. */
  private boolean shouldContinue(RoundResult round) {
    return round.found() >= properties.batchSize() && !round.crmUnavailable();
  }

  private List<Long> ids(List<OutboxEvent> batch) {
    return batch.stream().map(OutboxEvent::getId).toList();
  }

  private record RoundResult(int found, int sent, boolean crmUnavailable) {
  }

  private record BatchResult(int sent, boolean crmUnavailable) {

    private static final BatchResult EMPTY = new BatchResult(0, false);

    private BatchResult plus(BatchResult other) {
      return new BatchResult(sent + other.sent, crmUnavailable || other.crmUnavailable);
    }

  }

}
