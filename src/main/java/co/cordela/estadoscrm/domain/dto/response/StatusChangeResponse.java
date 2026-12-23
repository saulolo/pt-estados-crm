package co.cordela.estadoscrm.domain.dto.response;

import co.cordela.estadoscrm.domain.enums.ShipmentStatus;

import java.time.Instant;

/** Estado del envío después de registrar el cambio. */
public record StatusChangeResponse(
    String trackingNumber,
    ShipmentStatus status,
    Instant updatedAt
) {
}