package co.cordela.estadoscrm.client;

import co.cordela.estadoscrm.client.dto.CrmStatusUpdate;
import co.cordela.estadoscrm.config.CrmProperties;
import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import co.cordela.estadoscrm.exception.CrmRejectedException;
import co.cordela.estadoscrm.exception.CrmUnavailableException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Usa un servidor HTTP real en lugar de mocks, para comprobar encabezados, códigos y tiempos de espera. */
class CrmClientTest {

  private static final Duration TIMEOUT = Duration.ofMillis(500);
  private static final List<CrmStatusUpdate> BATCH = List.of(new CrmStatusUpdate(
      UUID.randomUUID(), "COR-001", ShipmentStatus.IN_TRANSIT, Instant.parse("2026-12-22T15:30:00Z")));

  private final AtomicReference<String> receivedBody = new AtomicReference<>();
  private DisposableServer server;

  @AfterEach
  void stopServer() {
    server.disposeNow();
  }

  @Test
  @DisplayName("A successful delivery returns the CRM seal")
  void returnsSealWhenCrmAccepts() {
    CrmClient client = clientFor(200, Duration.ZERO);

    StepVerifier.create(client.sendBatch(BATCH))
        .assertNext(receipt -> assertEquals("SELLO-1", receipt.seal()))
        .verifyComplete();

    assertTrue(receivedBody.get().contains("\"trackingNumber\":\"COR-001\""));
    assertTrue(receivedBody.get().contains("\"occurredAt\":\"2026-12-22T15:30:00Z\""));
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 422})
  @DisplayName("Invalid data is reported as rejected")
  void reportsRejectedWhenDataIsInvalid(int status) {
    StepVerifier.create(clientFor(status, Duration.ZERO).sendBatch(BATCH))
        .verifyError(CrmRejectedException.class);
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 429, 500, 503})
  @DisplayName("Other error codes are reported as unavailable, so they are retried")
  void reportsUnavailableForOtherErrors(int status) {
    StepVerifier.create(clientFor(status, Duration.ZERO).sendBatch(BATCH))
        .verifyError(CrmUnavailableException.class);
  }

  @Test
  @DisplayName("A CRM slower than the timeout is reported as unavailable")
  void reportsUnavailableOnTimeout() {
    StepVerifier.create(clientFor(200, TIMEOUT.multipliedBy(4)).sendBatch(BATCH))
        .verifyError(CrmUnavailableException.class);
  }

  @Test
  @DisplayName("A refused connection is reported as unavailable")
  void reportsUnavailableWhenConnectionFails() {
    CrmClient client = clientFor(200, Duration.ZERO);
    server.disposeNow();

    StepVerifier.create(client.sendBatch(BATCH)).verifyError(CrmUnavailableException.class);
  }

  private CrmClient clientFor(int status, Duration delay) {
    server = HttpServer.create()
        .host("localhost")
        .port(0)
        .route(routes -> routes.post("/status-updates", (request, response) ->
            request.receive().aggregate().asString()
                .doOnNext(receivedBody::set)
                .then(Mono.delay(delay))
                .then(response.status(status).header("x-sello-guayacan", "SELLO-1").send())))
        .bindNow();
    String baseUrl = "http://localhost:" + server.port();
    return new CrmClient(WebClient.create(baseUrl), new CrmProperties(baseUrl, TIMEOUT));
  }

}
