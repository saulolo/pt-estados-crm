package co.cordela.estadoscrm.integration;

import co.cordela.estadoscrm.client.dto.CrmStatusUpdate;
import co.cordela.estadoscrm.domain.enums.OutboxStatus;
import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import co.cordela.estadoscrm.domain.model.OutboxEvent;
import co.cordela.estadoscrm.repository.OutboxEventRepository;
import co.cordela.estadoscrm.repository.ShipmentRepository;
import co.cordela.estadoscrm.service.interfaces.OutboxDispatcher;
import co.cordela.estadoscrm.simulator.CrmSimulatorController;
import co.cordela.estadoscrm.simulator.SimulatorMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.TestSocketUtils;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

/**
 * Ejecuta la aplicación real: HTTP, H2, transacciones, WebClient y el CRM simulado.
 * La tarea programada está apagada, así cada prueba decide cuándo enviar.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
    properties = {
        "outbox.enabled=false",
        "outbox.retry-base-delay=1ms",
        "outbox.retry-max-delay=1ms",
        "crm.timeout=500ms",
        "crm.simulator.latency=10ms",
        "crm.simulator.slow-latency=2s"
    })
class StatusDeliveryIntegrationTest {

  private static final int PORT = TestSocketUtils.findAvailableTcpPort();

  @Autowired
  private OutboxDispatcher outboxDispatcher;

  @Autowired
  private ShipmentRepository shipmentRepository;

  @Autowired
  private CrmSimulatorController crmSimulator;

  @MockitoSpyBean
  private OutboxEventRepository outboxEventRepository;

  private final WebTestClient webTestClient =
      WebTestClient.bindToServer().baseUrl("http://localhost:" + PORT).build();

  @DynamicPropertySource
  static void serverPort(DynamicPropertyRegistry registry) {
    registry.add("server.port", () -> PORT);
  }

  @BeforeEach
  void setUp() {
    crmSimulator.changeMode(SimulatorMode.NORMAL);
    crmSimulator.clear();
    outboxEventRepository.deleteAll().then(shipmentRepository.deleteAll()).block();
  }

  @Test
  @DisplayName("A status change reaches the CRM once and its seal is saved")
  void deliversStatusAndSavesSeal() {
    postStatus("COR-001", ShipmentStatus.PICKED_UP, 202);
    postStatus("COR-001", ShipmentStatus.PICKED_UP, 202);

    assertEquals(1, dispatch());
    assertEquals(0, dispatch());

    assertEquals(List.of(ShipmentStatus.PICKED_UP), receivedStatuses("COR-001"));
    assertEquals(List.of(OutboxStatus.SENT), outboxStatuses("COR-001"));
    String seal = shipmentRepository.findByTrackingNumber("COR-001").block().getCrmSeal();
    assertNotNull(seal);
    assertTrue(seal.startsWith("SELLO-"));

    postStatus("COR-001", ShipmentStatus.IN_TRANSIT, 202);
    assertEquals(seal, shipmentRepository.findByTrackingNumber("COR-001").block().getCrmSeal());
  }

  @Test
  @DisplayName("Statuses registered while the CRM is down arrive complete and in order when it recovers")
  void recoversInOrderAfterOutage() throws InterruptedException {
    crmSimulator.changeMode(SimulatorMode.DOWN);
    postStatus("COR-002", ShipmentStatus.PICKED_UP, 202);
    postStatus("COR-002", ShipmentStatus.IN_TRANSIT, 202);
    postStatus("COR-002", ShipmentStatus.DELIVERED, 202);
    assertEquals(0, dispatch());

    crmSimulator.changeMode(SimulatorMode.SLOW);
    Thread.sleep(20);
    assertEquals(0, dispatch());
    assertTrue(outboxStatuses("COR-002").stream().allMatch(OutboxStatus.PENDING::equals));

    // La respuesta lenta termina después de que el cliente se rindió. Es el origen documentado de los duplicados.
    Thread.sleep(2_000);
    crmSimulator.clear();
    crmSimulator.changeMode(SimulatorMode.NORMAL);
    assertEquals(1, dispatch());
    assertEquals(1, dispatch());
    assertEquals(1, dispatch());

    assertEquals(
        List.of(ShipmentStatus.PICKED_UP, ShipmentStatus.IN_TRANSIT, ShipmentStatus.DELIVERED),
        receivedStatuses("COR-002"));
  }

  @Test
  @DisplayName("A delivered shipment cannot go back to in transit, not even in the CRM")
  void neverSendsBackwardStatus() {
    postStatus("COR-003", ShipmentStatus.DELIVERED, 202);
    postStatus("COR-003", ShipmentStatus.IN_TRANSIT, 409);

    assertEquals(1, dispatch());
    assertEquals(List.of(ShipmentStatus.DELIVERED), receivedStatuses("COR-003"));
  }

  @Test
  @DisplayName("An event rejected by the CRM is set apart and the others are delivered")
  void isolatesRejectedEvent() {
    postStatus("COR-004", ShipmentStatus.PICKED_UP, 202);
    postStatus("INVALID-1", ShipmentStatus.PICKED_UP, 202);
    postStatus("COR-005", ShipmentStatus.PICKED_UP, 202);

    assertEquals(2, dispatch());

    assertEquals(List.of(OutboxStatus.FAILED), outboxStatuses("INVALID-1"));
    assertEquals(List.of(OutboxStatus.SENT), outboxStatuses("COR-004"));
    assertEquals(List.of(OutboxStatus.SENT), outboxStatuses("COR-005"));
  }

  @Test
  @DisplayName("If the event cannot be saved, the shipment is not saved either")
  void rollsBackShipmentWhenEventFails() {
    doReturn(Mono.error(new IllegalStateException("database failure")))
        .when(outboxEventRepository).save(any(OutboxEvent.class));

    postStatus("COR-006", ShipmentStatus.PICKED_UP, 500);

    assertNull(shipmentRepository.findByTrackingNumber("COR-006").block());
  }

  private void postStatus(String trackingNumber, ShipmentStatus status, int expectedCode) {
    webTestClient.post()
        .uri("/api/v1/shipments/{trackingNumber}/status", trackingNumber)
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(Map.of("status", status, "occurredAt", "2026-12-22T15:30:00Z"))
        .exchange()
        .expectStatus().isEqualTo(expectedCode);
  }

  private int dispatch() {
    return outboxDispatcher.dispatchPending().block();
  }

  private List<ShipmentStatus> receivedStatuses(String trackingNumber) {
    return crmSimulator.received().stream()
        .filter(update -> update.trackingNumber().equals(trackingNumber))
        .map(CrmStatusUpdate::status)
        .toList();
  }

  private List<OutboxStatus> outboxStatuses(String trackingNumber) {
    return outboxEventRepository.findAll()
        .filter(event -> event.getTrackingNumber().equals(trackingNumber))
        .map(OutboxEvent::getOutboxStatus)
        .collectList()
        .block();
  }

}
