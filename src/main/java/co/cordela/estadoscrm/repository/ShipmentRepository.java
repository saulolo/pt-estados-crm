package co.cordela.estadoscrm.repository;

import co.cordela.estadoscrm.domain.model.Shipment;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

public interface ShipmentRepository extends ReactiveCrudRepository<Shipment, Long> {

  Mono<Shipment> findByTrackingNumber(String trackingNumber);

}
