package co.cordela.estadoscrm.service.interfaces;

import co.cordela.estadoscrm.domain.dto.request.StatusChangeRequest;
import co.cordela.estadoscrm.domain.dto.response.StatusChangeResponse;
import reactor.core.publisher.Mono;

public interface ShipmentService {

  Mono<StatusChangeResponse> changeStatus(String trackingNumber, StatusChangeRequest request);

}
