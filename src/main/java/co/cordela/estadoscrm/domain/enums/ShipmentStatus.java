package co.cordela.estadoscrm.domain.enums;

/** Estados de un envío, en el orden en que ocurren. Un envío solo avanza. */
public enum ShipmentStatus {

  PICKED_UP(1),
  AT_WAREHOUSE(2),
  IN_TRANSIT(3),
  AT_DESTINATION_CITY(4),
  OUT_FOR_DELIVERY(5),
  DELIVERED(6);

  private final int order;

  ShipmentStatus(int order) {
    this.order = order;
  }

  /** Indica si este estado va después del otro. Un estado no va después de sí mismo. */
  public boolean isAfter(ShipmentStatus other) {
    return this.order > other.order;
  }

}
