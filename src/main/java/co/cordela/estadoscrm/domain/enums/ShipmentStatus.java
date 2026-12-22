package co.cordela.estadoscrm.domain.enums;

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

  public boolean isAfter(ShipmentStatus other) {
    return this.order > other.order;
  }

}
