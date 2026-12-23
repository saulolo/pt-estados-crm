package co.cordela.estadoscrm.service.impl;

import co.cordela.estadoscrm.domain.dto.request.StatusChangeRequest;
import co.cordela.estadoscrm.domain.dto.response.StatusChangeResponse;
import co.cordela.estadoscrm.domain.mapper.ShipmentMapper;
import co.cordela.estadoscrm.domain.model.Shipment;
import co.cordela.estadoscrm.exception.InvalidStatusTransitionException;
import co.cordela.estadoscrm.repository.OutboxEventRepository;
import co.cordela.estadoscrm.repository.ShipmentRepository;
import co.cordela.estadoscrm.service.interfaces.ShipmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/** Aplica las reglas de los estados y guarda cada cambio junto con su evento pendiente. */
@Service
@RequiredArgsConstructor
public class ShipmentServiceImpl implements ShipmentService {

  private final ShipmentRepository shipmentRepository;
  private final OutboxEventRepository outboxEventRepository;
  private final ShipmentMapper shipmentMapper;

  /**
   * {@inheritDoc}
   *
   * <p>Todo ocurre en una transacción: se guardan el estado y su evento, o no se guarda ninguno.
   */
  @Override
  @Transactional
  public Mono<StatusChangeResponse> changeStatus(String trackingNumber, StatusChangeRequest request) {
    return shipmentRepository.findByTrackingNumber(trackingNumber)
        .flatMap(shipment -> updateExisting(shipment, request))
        .switchIfEmpty(Mono.defer(() -> createNew(trackingNumber, request)));
  }

  /** Ignora un estado repetido, rechaza uno que retrocede y guarda uno que avanza. */
  private Mono<StatusChangeResponse> updateExisting(Shipment shipment, StatusChangeRequest request) {
    if (shipment.getStatus() == request.status()) {
      return Mono.just(shipmentMapper.toResponse(shipment));
    }
    if (!request.status().isAfter(shipment.getStatus())) {
      return Mono.error(new InvalidStatusTransitionException(
          shipment.getTrackingNumber(), shipment.getStatus(), request.status()));
    }
    shipment.setStatus(request.status());
    shipment.setUpdatedAt(request.occurredAt());
    return saveWithEvent(shipment);
  }

  /** Crea el envío cuando llega su primer estado. */
  private Mono<StatusChangeResponse> createNew(String trackingNumber, StatusChangeRequest request) {
    Shipment shipment = Shipment.builder()
        .trackingNumber(trackingNumber)
        .status(request.status())
        .updatedAt(request.occurredAt())
        .build();
    return saveWithEvent(shipment);
  }

  /** Guarda el envío y el evento que avisará el cambio al CRM. */
  private Mono<StatusChangeResponse> saveWithEvent(Shipment shipment) {
    return shipmentRepository.save(shipment)
        .flatMap(saved -> outboxEventRepository.save(shipmentMapper.toPendingEvent(saved))
            .thenReturn(shipmentMapper.toResponse(saved)));
  }

}
