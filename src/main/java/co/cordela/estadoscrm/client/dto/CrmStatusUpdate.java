package co.cordela.estadoscrm.client.dto;

import co.cordela.estadoscrm.domain.enums.ShipmentStatus;

import java.time.Instant;
import java.util.UUID;

/** Un cambio de estado, tal como lo recibe el CRM. El eventId permite reconocer entregas repetidas. */
public record CrmStatusUpdate(
    UUID eventId,
    String trackingNumber,
    ShipmentStatus status,
    Instant occurredAt
) {
}
