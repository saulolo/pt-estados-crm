package co.cordela.estadoscrm.repository;

import co.cordela.estadoscrm.domain.model.Shipment;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

import java.util.Collection;

/** Guarda los envíos y su estado actual. */
public interface ShipmentRepository extends ReactiveCrudRepository<Shipment, Long> {

  /** Busca un envío por su número de guía. Queda vacío si no existe. */
  Mono<Shipment> findByTrackingNumber(String trackingNumber);

  /** Guarda el sello que devolvió el CRM en todos los envíos de un lote. */
  @Modifying
  @Query("UPDATE shipment SET crm_seal = :seal WHERE tracking_number IN (:trackingNumbers)")
  Mono<Integer> updateCrmSeal(Collection<String> trackingNumbers, String seal);

}
