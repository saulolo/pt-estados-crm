package co.cordela.estadoscrm.repository;

import co.cordela.estadoscrm.domain.model.Shipment;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

import java.util.Collection;

public interface ShipmentRepository extends ReactiveCrudRepository<Shipment, Long> {

  Mono<Shipment> findByTrackingNumber(String trackingNumber);

  @Modifying
  @Query("UPDATE shipment SET crm_seal = :seal WHERE tracking_number IN (:trackingNumbers)")
  Mono<Integer> updateCrmSeal(Collection<String> trackingNumbers, String seal);

}
