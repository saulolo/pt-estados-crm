package co.cordela.estadoscrm.domain.model;

import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.ReadOnlyProperty;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;

/**
 * Un envío y su estado actual.
 * El campo version detecta si dos solicitudes cambian el mismo envío al mismo tiempo.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table
public class Shipment {

  @Id
  Long id;
  String trackingNumber;
  ShipmentStatus status;

  // Solo lo escribe ShipmentRepository.updateCrmSeal, para que guardar un estado nuevo nunca lo borre.
  @ReadOnlyProperty
  String crmSeal;

  Instant updatedAt;

  @Version
  Long version;

}
