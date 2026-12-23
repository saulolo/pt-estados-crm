package co.cordela.estadoscrm.client.dto;

import co.cordela.estadoscrm.domain.enums.ShipmentStatus;

import java.time.Instant;
import java.util.UUID;

public record CrmStatusUpdate(
    UUID eventId,
    String trackingNumber,
    ShipmentStatus status,
    Instant occurredAt
) {
}
