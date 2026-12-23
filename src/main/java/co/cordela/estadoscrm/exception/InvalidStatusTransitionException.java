package co.cordela.estadoscrm.exception;

import co.cordela.estadoscrm.domain.enums.ShipmentStatus;

/** El estado solicitado es anterior al actual, así que el cambio no se acepta. */
public class InvalidStatusTransitionException extends RuntimeException {

  public InvalidStatusTransitionException(String trackingNumber, ShipmentStatus current, ShipmentStatus requested) {
    super("Shipment %s cannot go from %s to %s".formatted(trackingNumber, current, requested));
  }

}
