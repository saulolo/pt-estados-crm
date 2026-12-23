package co.cordela.estadoscrm.domain.dto.request;

import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/** Datos para registrar un cambio de estado. Los dos campos son obligatorios. */
public record StatusChangeRequest(
    @NotNull(message = "status is required")
    ShipmentStatus status,

    @NotNull(message = "occurredAt is required")
    Instant occurredAt
) {
}