package co.cordela.estadoscrm.domain.model;

import co.cordela.estadoscrm.domain.enums.OutboxStatus;
import co.cordela.estadoscrm.domain.enums.ShipmentStatus;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

/** Cambio de estado que se debe entregar al CRM, con sus intentos y su último error. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table
public class OutboxEvent {

  @Id
  Long id;
  UUID eventId;
  String trackingNumber;
  ShipmentStatus shipmentStatus;
  Instant occurredAt;
  OutboxStatus outboxStatus;
  int attempts;
  Instant nextAttemptAt;
  Instant sentAt;
  String lastError;
}
