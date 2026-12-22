package co.cordela.estadoscrm.domain.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipmentStatusTest {

  @Test
  @DisplayName("A delivered shipment is ahead of one in transit")
  void deliveredIsAfterInTransit() {
    assertTrue(ShipmentStatus.DELIVERED.isAfter(ShipmentStatus.IN_TRANSIT));
  }

  @Test
  @DisplayName("A shipment in transit is not ahead of a delivered one")
  void inTransitIsNotAfterDelivered() {
    assertFalse(ShipmentStatus.IN_TRANSIT.isAfter(ShipmentStatus.DELIVERED));
  }

  @Test
  @DisplayName("A repeated status does not count as progress")
  void statusIsNotAfterItself() {
    assertFalse(ShipmentStatus.PICKED_UP.isAfter(ShipmentStatus.PICKED_UP));
  }

}
