package co.cordela.estadoscrm.service.impl;

import co.cordela.estadoscrm.client.CrmClient;
import co.cordela.estadoscrm.client.dto.CrmReceipt;
import co.cordela.estadoscrm.client.dto.CrmStatusUpdate;
import co.cordela.estadoscrm.config.OutboxProperties;
import co.cordela.estadoscrm.domain.enums.OutboxStatus;
import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import co.cordela.estadoscrm.domain.mapper.ShipmentMapper;
import co.cordela.estadoscrm.domain.model.OutboxEvent;
import co.cordela.estadoscrm.exception.CrmRejectedException;
import co.cordela.estadoscrm.exception.CrmUnavailableException;
import co.cordela.estadoscrm.repository.OutboxEventRepository;
import co.cordela.estadoscrm.repository.ShipmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.LongStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxDispatcherImplTest {

  private static final int BATCH_SIZE = 4;

  @Mock
  private OutboxEventRepository outboxEventRepository;

  @Mock
  private ShipmentRepository shipmentRepository;

  @Mock
  private CrmClient crmClient;

  @Mock
  private TransactionalOperator transactionalOperator;

  private OutboxDispatcherImpl dispatcher;

  @BeforeEach
  void setUp() {
    OutboxProperties properties =
        new OutboxProperties(BATCH_SIZE, 2, Duration.ofMinutes(1), Duration.ofMinutes(5));
    dispatcher = new OutboxDispatcherImpl(outboxEventRepository, shipmentRepository, crmClient,
        new ShipmentMapper(), properties, transactionalOperator);

    lenient().when(transactionalOperator.transactional(any(Mono.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    lenient().when(outboxEventRepository.markSent(any(), any())).thenReturn(Mono.just(1));
    lenient().when(outboxEventRepository.markFailed(any(), anyString())).thenReturn(Mono.just(1));
    lenient().when(outboxEventRepository.scheduleRetry(any(), any(), anyString())).thenReturn(Mono.just(1));
    lenient().when(shipmentRepository.updateCrmSeal(any(), anyString())).thenReturn(Mono.just(1));
  }

  @Test
  @DisplayName("Delivered events are marked as sent and the seal is saved")
  void marksEventsAsSentAndSavesSeal() {
    mockPending(events(1, 2));
    when(crmClient.sendBatch(anyList())).thenReturn(Mono.just(new CrmReceipt("SELLO-1")));

    StepVerifier.create(dispatcher.dispatchPending()).expectNext(2).verifyComplete();

    verify(crmClient, times(1)).sendBatch(anyList());
    verify(outboxEventRepository).markSent(eq(List.of(1L, 2L)), any(Instant.class));
    verify(shipmentRepository).updateCrmSeal(List.of("COR-1", "COR-2"), "SELLO-1");
  }

  @Test
  @DisplayName("Events are still marked as sent when the CRM omits the seal")
  void marksEventsAsSentWithoutSeal() {
    mockPending(events(1, 1));
    when(crmClient.sendBatch(anyList())).thenReturn(Mono.just(new CrmReceipt(null)));

    StepVerifier.create(dispatcher.dispatchPending()).expectNext(1).verifyComplete();

    verify(outboxEventRepository).markSent(eq(List.of(1L)), any(Instant.class));
    verify(shipmentRepository, never()).updateCrmSeal(any(), any());
  }

  @Test
  @DisplayName("When the CRM is down events stay pending and the CRM is not called during the pause")
  void schedulesRetryAndPausesWhenCrmIsUnavailable() {
    mockPending(events(1, 2));
    when(crmClient.sendBatch(anyList())).thenReturn(Mono.error(new CrmUnavailableException("down")));

    StepVerifier.create(dispatcher.dispatchPending()).expectNext(0).verifyComplete();
    StepVerifier.create(dispatcher.dispatchPending()).expectNext(0).verifyComplete();

    verify(crmClient, times(1)).sendBatch(anyList());
    verify(outboxEventRepository).scheduleRetry(eq(List.of(1L, 2L)), any(Instant.class), eq("down"));
    verify(outboxEventRepository, never()).markSent(any(), any());
    verify(outboxEventRepository, never()).markFailed(any(), any());
  }

  @Test
  @DisplayName("One invalid event does not stop the rest of its batch")
  void isolatesInvalidEvent() {
    mockPending(events(1, 3));
    when(crmClient.sendBatch(anyList())).thenAnswer(invocation -> {
      List<CrmStatusUpdate> updates = invocation.getArgument(0);
      boolean invalid = updates.stream().anyMatch(update -> update.trackingNumber().equals("COR-2"));
      return invalid
          ? Mono.error(new CrmRejectedException("invalid"))
          : Mono.just(new CrmReceipt("SELLO-1"));
    });

    StepVerifier.create(dispatcher.dispatchPending()).expectNext(2).verifyComplete();

    verify(outboxEventRepository).markFailed(2L, "invalid");
    verify(outboxEventRepository).markSent(eq(List.of(1L)), any(Instant.class));
    verify(outboxEventRepository).markSent(eq(List.of(3L)), any(Instant.class));
  }

  @Test
  @DisplayName("A backlog is sent in several rounds without waiting for the next poll")
  void keepsSendingWhileThereIsBacklog() {
    mockPending(events(1, 8), events(9, 10));
    when(crmClient.sendBatch(anyList())).thenReturn(Mono.just(new CrmReceipt("SELLO-1")));

    StepVerifier.create(dispatcher.dispatchPending()).expectNext(10).verifyComplete();

    verify(crmClient, times(3)).sendBatch(anyList());
  }

  @SafeVarargs
  private void mockPending(List<OutboxEvent> firstRound, List<OutboxEvent>... nextRounds) {
    var stubbing = when(outboxEventRepository.findReadyToSend(any(Instant.class), anyInt()))
        .thenReturn(Flux.fromIterable(firstRound));
    for (List<OutboxEvent> round : nextRounds) {
      stubbing = stubbing.thenReturn(Flux.fromIterable(round));
    }
  }

  private List<OutboxEvent> events(long from, long to) {
    return LongStream.rangeClosed(from, to)
        .mapToObj(id -> OutboxEvent.builder()
            .id(id)
            .eventId(UUID.randomUUID())
            .trackingNumber("COR-" + id)
            .shipmentStatus(ShipmentStatus.PICKED_UP)
            .occurredAt(Instant.now())
            .outboxStatus(OutboxStatus.PENDING)
            .nextAttemptAt(Instant.now())
            .build())
        .toList();
  }

}
