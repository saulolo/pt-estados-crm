package co.cordela.estadoscrm.domain.mapper;

import co.cordela.estadoscrm.client.dto.CrmStatusUpdate;
import co.cordela.estadoscrm.domain.dto.response.StatusChangeResponse;
import co.cordela.estadoscrm.domain.enums.OutboxStatus;
import co.cordela.estadoscrm.domain.model.OutboxEvent;
import co.cordela.estadoscrm.domain.model.Shipment;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/** Convierte entre los modelos, las respuestas de la API y el formato del CRM. */
@Component
public class ShipmentMapper {

  /** Arma la respuesta de la API a partir del envío. */
  public StatusChangeResponse toResponse(Shipment shipment) {
    return new StatusChangeResponse(
        shipment.getTrackingNumber(),
        shipment.getStatus(),
        shipment.getUpdatedAt()
    );
  }

  /** Crea el evento que avisa el estado actual, con un eventId nuevo y listo para enviarse. */
  public OutboxEvent toPendingEvent(Shipment shipment) {
    return OutboxEvent.builder()
        .eventId(UUID.randomUUID())
        .trackingNumber(shipment.getTrackingNumber())
        .shipmentStatus(shipment.getStatus())
        .occurredAt(shipment.getUpdatedAt())
        .outboxStatus(OutboxStatus.PENDING)
        .attempts(0)
        .nextAttemptAt(Instant.now())
        .build();
  }

  /** Convierte un evento guardado al formato que recibe el CRM. */
  public CrmStatusUpdate toCrmUpdate(OutboxEvent event) {
    return new CrmStatusUpdate(
        event.getEventId(),
        event.getTrackingNumber(),
        event.getShipmentStatus(),
        event.getOccurredAt()
    );
  }

}
