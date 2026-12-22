
package co.cordela.estadoscrm.repository;

import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import co.cordela.estadoscrm.domain.model.Shipment;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.r2dbc.test.autoconfigure.DataR2dbcTest;
import org.springframework.test.context.TestConstructor;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DataR2dbcTest
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class ShipmentRepositoryTest {

  private final ShipmentRepository repository;

  @Test
  @DisplayName("A saved shipment can be found by its tracking number")
  void savesAndFindsByTrackingNumber() {
    Shipment shipment = Shipment.builder()
        .trackingNumber("COR-001")
        .status(ShipmentStatus.PICKED_UP)
        .updatedAt(Instant.now())
        .build();

    Mono<Shipment> result = repository.save(shipment)
        .then(repository.findByTrackingNumber("COR-001"));

    StepVerifier.create(result)
        .assertNext(found -> {
          assertNotNull(found.getId());
          assertEquals(ShipmentStatus.PICKED_UP, found.getStatus());
        })
        .verifyComplete();
  }

  @Test
  @DisplayName("An unknown tracking number returns an empty result")
  void returnsEmptyWhenNotFound() {
    StepVerifier.create(repository.findByTrackingNumber("UNKNOWN"))
        .verifyComplete();
  }

}