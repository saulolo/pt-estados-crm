package co.cordela.estadoscrm.service.impl;

import co.cordela.estadoscrm.domain.dto.request.StatusChangeRequest;
import co.cordela.estadoscrm.domain.enums.OutboxStatus;
import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import co.cordela.estadoscrm.domain.mapper.ShipmentMapper;
import co.cordela.estadoscrm.domain.model.OutboxEvent;
import co.cordela.estadoscrm.domain.model.Shipment;
import co.cordela.estadoscrm.exception.InvalidStatusTransitionException;
import co.cordela.estadoscrm.repository.OutboxEventRepository;
import co.cordela.estadoscrm.repository.ShipmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceImplTest {

  private static final String TRACKING_NUMBER = "COR-001";
  private static final Instant NOW = Instant.parse("2026-12-22T15:30:00Z");

  @Mock
  private ShipmentRepository shipmentRepository;

  @Mock
  private OutboxEventRepository outboxEventRepository;

  private ShipmentServiceImpl service;

  @BeforeEach
  void setUp() {
    service = new ShipmentServiceImpl(shipmentRepository, outboxEventRepository, new ShipmentMapper());
  }

  @Test
  @DisplayName("An unknown shipment is created with a pending event")
  void createsShipmentWhenItDoesNotExist() {
    when(shipmentRepository.findByTrackingNumber(TRACKING_NUMBER)).thenReturn(Mono.empty());
    mockSaves();

    StepVerifier.create(service.changeStatus(TRACKING_NUMBER, request(ShipmentStatus.PICKED_UP)))
        .assertNext(response -> assertEquals(ShipmentStatus.PICKED_UP, response.status()))
        .verifyComplete();

    verifyPendingEvent(ShipmentStatus.PICKED_UP);
  }

  @Test
  @DisplayName("A forward status updates the shipment and creates a pending event")
  void updatesShipmentWhenStatusMovesForward() {
    mockExistingShipment(ShipmentStatus.PICKED_UP);
    mockSaves();

    StepVerifier.create(service.changeStatus(TRACKING_NUMBER, request(ShipmentStatus.IN_TRANSIT)))
        .assertNext(response -> assertEquals(ShipmentStatus.IN_TRANSIT, response.status()))
        .verifyComplete();

    verifyPendingEvent(ShipmentStatus.IN_TRANSIT);
  }

  @Test
  @DisplayName("A repeated status succeeds without saving anything")
  void savesNothingWhenStatusIsRepeated() {
    mockExistingShipment(ShipmentStatus.DELIVERED);

    StepVerifier.create(service.changeStatus(TRACKING_NUMBER, request(ShipmentStatus.DELIVERED)))
        .assertNext(response -> assertEquals(ShipmentStatus.DELIVERED, response.status()))
        .verifyComplete();

    verifyNothingSaved();
  }

  @Test
  @DisplayName("A backward status is rejected without saving anything")
  void rejectsBackwardStatus() {
    mockExistingShipment(ShipmentStatus.DELIVERED);

    StepVerifier.create(service.changeStatus(TRACKING_NUMBER, request(ShipmentStatus.IN_TRANSIT)))
        .verifyError(InvalidStatusTransitionException.class);

    verifyNothingSaved();
  }

  private StatusChangeRequest request(ShipmentStatus status) {
    return new StatusChangeRequest(status, NOW);
  }

  private void mockExistingShipment(ShipmentStatus status) {
    Shipment shipment = Shipment.builder()
        .id(1L)
        .trackingNumber(TRACKING_NUMBER)
        .status(status)
        .updatedAt(NOW)
        .version(0L)
        .build();
    when(shipmentRepository.findByTrackingNumber(TRACKING_NUMBER)).thenReturn(Mono.just(shipment));
  }

  private void mockSaves() {
    when(shipmentRepository.save(any(Shipment.class)))
        .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
    when(outboxEventRepository.save(any(OutboxEvent.class)))
        .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
  }

  private void verifyPendingEvent(ShipmentStatus expectedStatus) {
    ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
    verify(outboxEventRepository).save(captor.capture());
    assertEquals(expectedStatus, captor.getValue().getShipmentStatus());
    assertEquals(OutboxStatus.PENDING, captor.getValue().getOutboxStatus());
  }

  private void verifyNothingSaved() {
    verify(shipmentRepository, never()).save(any(Shipment.class));
    verify(outboxEventRepository, never()).save(any(OutboxEvent.class));
  }

}
