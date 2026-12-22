package co.cordela.estadoscrm.domain.dto.response;

import co.cordela.estadoscrm.domain.enums.ShipmentStatus;

import java.time.Instant;

public record StatusChangeResponse(
    String trackingNumber,
    ShipmentStatus status,
    Instant updatedAt
) {
}