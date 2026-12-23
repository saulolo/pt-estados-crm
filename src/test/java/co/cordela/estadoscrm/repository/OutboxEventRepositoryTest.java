package co.cordela.estadoscrm.repository;

import co.cordela.estadoscrm.domain.enums.OutboxStatus;
import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import co.cordela.estadoscrm.domain.model.OutboxEvent;
import co.cordela.estadoscrm.domain.model.Shipment;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.r2dbc.test.autoconfigure.DataR2dbcTest;
import org.springframework.test.context.TestConstructor;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@DataR2dbcTest
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class OutboxEventRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-22T15:30:00Z");

  private final OutboxEventRepository outboxEventRepository;
  private final ShipmentRepository shipmentRepository;

  @BeforeEach
  void setUp() {
    outboxEventRepository.deleteAll()
        .then(shipmentRepository.deleteAll())
        .then(saveShipment("COR-A"))
        .then(saveShipment("COR-B"))
        .block();
  }

  @Test
  @DisplayName("Only the oldest pending event of each shipment is ready to send")
  void returnsOldestEventOfEachShipment() {
    OutboxEvent firstA = saveEvent("COR-A", ShipmentStatus.PICKED_UP, NOW);
    OutboxEvent secondA = saveEvent("COR-A", ShipmentStatus.IN_TRANSIT, NOW);
    OutboxEvent firstB = saveEvent("COR-B", ShipmentStatus.PICKED_UP, NOW);

    verifyReady(firstA.getId(), firstB.getId());

    outboxEventRepository.markSent(List.of(firstA.getId()), NOW).block();

    verifyReady(secondA.getId(), firstB.getId());
  }

  @Test
  @DisplayName("An event waiting for a retry also holds the next events of its shipment")
  void holdsNextEventsWhileRetryIsWaiting() {
    OutboxEvent first = saveEvent("COR-A", ShipmentStatus.PICKED_UP, NOW);
    saveEvent("COR-A", ShipmentStatus.IN_TRANSIT, NOW);

    outboxEventRepository.scheduleRetry(List.of(first.getId()), NOW.plusSeconds(60), "down").block();

    verifyReady();
  }

  private void verifyReady(Long... expectedIds) {
    StepVerifier.create(outboxEventRepository.findReadyToSend(NOW, 10).map(OutboxEvent::getId).collectList())
        .expectNext(List.of(expectedIds))
        .verifyComplete();
  }

  private Mono<Shipment> saveShipment(String trackingNumber) {
    return shipmentRepository.save(Shipment.builder()
        .trackingNumber(trackingNumber)
        .status(ShipmentStatus.PICKED_UP)
        .updatedAt(NOW)
        .build());
  }

  private OutboxEvent saveEvent(String trackingNumber, ShipmentStatus status, Instant nextAttemptAt) {
    return outboxEventRepository.save(OutboxEvent.builder()
        .eventId(UUID.randomUUID())
        .trackingNumber(trackingNumber)
        .shipmentStatus(status)
        .occurredAt(NOW)
        .outboxStatus(OutboxStatus.PENDING)
        .nextAttemptAt(nextAttemptAt)
        .build()).block();
  }

}
