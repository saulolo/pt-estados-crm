package co.cordela.estadoscrm.scheduler;

import co.cordela.estadoscrm.service.interfaces.OutboxDispatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "outbox.enabled", havingValue = "true")
public class OutboxScheduler {

  private final OutboxDispatcher outboxDispatcher;

  /** fixedDelay counts from the end of the previous run, so two runs never overlap. */
  @Scheduled(fixedDelayString = "${outbox.poll-interval}")
  public Mono<Integer> dispatch() {
    return outboxDispatcher.dispatchPending()
        .onErrorResume(ex -> {
          log.error("Outbox dispatch failed, it will run again on the next poll", ex);
          return Mono.just(0);
        });
  }

}
