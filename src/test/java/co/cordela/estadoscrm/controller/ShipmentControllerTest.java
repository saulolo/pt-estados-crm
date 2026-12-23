package co.cordela.estadoscrm.controller;

import co.cordela.estadoscrm.domain.dto.request.StatusChangeRequest;
import co.cordela.estadoscrm.domain.dto.response.StatusChangeResponse;
import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import co.cordela.estadoscrm.exception.InvalidStatusTransitionException;
import co.cordela.estadoscrm.service.interfaces.ShipmentService;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@WebFluxTest(ShipmentController.class)
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class ShipmentControllerTest {

  private static final String TRACKING_NUMBER = "COR-001";
  private static final Instant NOW = Instant.parse("2026-12-22T15:30:00Z");

  private final WebTestClient webTestClient;

  @MockitoBean
  private ShipmentService shipmentService;

  @Test
  @DisplayName("A valid status change returns 202")
  void returnsAcceptedWhenRequestIsValid() {
    when(shipmentService.changeStatus(eq(TRACKING_NUMBER), any(StatusChangeRequest.class)))
        .thenReturn(Mono.just(new StatusChangeResponse(TRACKING_NUMBER, ShipmentStatus.IN_TRANSIT, NOW)));

    postStatus("""
        {"status": "IN_TRANSIT", "occurredAt": "2026-12-22T15:30:00Z"}
        """)
        .expectStatus().isAccepted()
        .expectBody()
        .jsonPath("$.trackingNumber").isEqualTo(TRACKING_NUMBER)
        .jsonPath("$.status").isEqualTo("IN_TRANSIT");
  }

  @Test
  @DisplayName("A request without required fields returns 400")
  void returnsBadRequestWhenFieldsAreMissing() {
    postStatus("{}").expectStatus().isBadRequest();

    verifyNoInteractions(shipmentService);
  }

  @Test
  @DisplayName("A backward status returns 409")
  void returnsConflictWhenStatusMovesBackward() {
    when(shipmentService.changeStatus(eq(TRACKING_NUMBER), any(StatusChangeRequest.class)))
        .thenReturn(Mono.error(new InvalidStatusTransitionException(
            TRACKING_NUMBER, ShipmentStatus.DELIVERED, ShipmentStatus.IN_TRANSIT)));

    postStatus("""
        {"status": "IN_TRANSIT", "occurredAt": "2026-12-22T15:30:00Z"}
        """)
        .expectStatus().isEqualTo(409)
        .expectBody()
        .jsonPath("$.detail").isEqualTo("Shipment COR-001 cannot go from DELIVERED to IN_TRANSIT");
  }

  private WebTestClient.ResponseSpec postStatus(String body) {
    return webTestClient.post()
        .uri("/api/v1/shipments/{trackingNumber}/status", TRACKING_NUMBER)
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(body)
        .exchange();
  }

}
