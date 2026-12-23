package co.cordela.estadoscrm.service.interfaces;

import co.cordela.estadoscrm.domain.dto.request.StatusChangeRequest;
import co.cordela.estadoscrm.domain.dto.response.StatusChangeResponse;
import reactor.core.publisher.Mono;

/** Registra los cambios de estado de los envíos. */
public interface ShipmentService {

  /**
   * Registra un cambio de estado y lo deja pendiente para el CRM. Crea el envío si no existe.
   *
   * @param trackingNumber número de guía del envío
   * @param request nuevo estado y cuándo ocurrió
   * @return el estado actual del envío, o un error si el estado retrocede
   */
  Mono<StatusChangeResponse> changeStatus(String trackingNumber, StatusChangeRequest request);

}
